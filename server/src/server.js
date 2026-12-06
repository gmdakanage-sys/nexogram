import 'dotenv/config'; // должен быть первым: загружает .env до остальных модулей
import crypto from 'node:crypto';
import express from 'express';
import jwt from 'jsonwebtoken';
import db from './db.js';
import { sendCodeEmail } from './mailer.js';

const PORT = Number(process.env.PORT || 3000);
const JWT_SECRET = process.env.JWT_SECRET;
if (!JWT_SECRET || JWT_SECRET.length < 16) {
  console.error('Задайте JWT_SECRET в файле .env (минимум 16 символов).');
  process.exit(1);
}

const CODE_TTL_MS = 5 * 60 * 1000; // код живёт 5 минут
const RESEND_COOLDOWN_S = 60;      // повторная отправка не чаще раза в минуту
const MAX_ATTEMPTS = 5;            // попыток ввода на один код

const app = express();
app.use(express.json({ limit: '10kb' }));

// ---------- helpers ----------

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
const normEmail = (v) => String(v ?? '').trim().toLowerCase();

// В базе хранится не сам код, а HMAC от него
const hashCode = (email, code) =>
  crypto.createHmac('sha256', JWT_SECRET).update(`${email}:${code}`).digest('hex');

const safeEqual = (a, b) => {
  const ba = Buffer.from(a);
  const bb = Buffer.from(b);
  return ba.length === bb.length && crypto.timingSafeEqual(ba, bb);
};

const fail = (res, status, error, message, extra = {}) =>
  res.status(status).json({ error, message, ...extra });

const publicUser = (u) => ({ id: u.id, email: u.email, name: u.name ?? null });
const signToken = (u) => jwt.sign({ sub: String(u.id) }, JWT_SECRET, { expiresIn: '30d' });

// Простой лимит запросов по IP (в памяти)
const hits = new Map();
setInterval(() => hits.clear(), 60 * 60 * 1000).unref();
function limit(max, windowMs) {
  return (req, res, next) => {
    const key = `${req.path}:${req.ip}`;
    const now = Date.now();
    const recent = (hits.get(key) || []).filter((t) => now - t < windowMs);
    if (recent.length >= max) {
      const retryAfter = Math.ceil((windowMs - (now - recent[0])) / 1000);
      return fail(res, 429, 'rate_limited', 'Слишком много запросов. Подождите немного.', { retryAfter });
    }
    recent.push(now);
    hits.set(key, recent);
    next();
  };
}

function auth(req, res, next) {
  const header = req.get('authorization') || '';
  const token = header.startsWith('Bearer ') ? header.slice(7) : null;
  if (!token) return fail(res, 401, 'unauthorized', 'Требуется вход');
  try {
    const payload = jwt.verify(token, JWT_SECRET);
    const user = db.prepare('SELECT * FROM users WHERE id = ?').get(Number(payload.sub));
    if (!user) return fail(res, 401, 'unauthorized', 'Пользователь не найден');
    req.user = user;
    next();
  } catch {
    return fail(res, 401, 'unauthorized', 'Сессия истекла. Войдите снова');
  }
}

// ---------- routes ----------

app.get('/health', (_req, res) => res.json({ ok: true }));

// 1) Запросить код на почту
app.post('/auth/request-code', limit(10, 10 * 60 * 1000), async (req, res) => {
  const email = normEmail(req.body?.email);
  if (!EMAIL_RE.test(email) || email.length > 254) {
    return fail(res, 400, 'bad_email', 'Некорректный адрес почты');
  }

  const now = Date.now();
  const prev = db.prepare('SELECT sent_at FROM login_codes WHERE email = ?').get(email);
  if (prev) {
    const wait = Math.ceil((prev.sent_at + RESEND_COOLDOWN_S * 1000 - now) / 1000);
    if (wait > 0) {
      return fail(res, 429, 'too_soon', `Повторно отправить можно через ${wait} с`, { retryAfter: wait });
    }
  }

  const code = String(crypto.randomInt(0, 1_000_000)).padStart(6, '0');
  db.prepare(
    `INSERT INTO login_codes (email, code_hash, expires_at, attempts, sent_at)
     VALUES (?, ?, ?, 0, ?)
     ON CONFLICT(email) DO UPDATE SET
       code_hash = excluded.code_hash,
       expires_at = excluded.expires_at,
       attempts = 0,
       sent_at = excluded.sent_at`
  ).run(email, hashCode(email, code), now + CODE_TTL_MS, now);

  try {
    await sendCodeEmail(email, code);
  } catch (e) {
    console.error('[mail] ошибка отправки:', e.message);
    db.prepare('DELETE FROM login_codes WHERE email = ?').run(email);
    return fail(res, 502, 'mail_failed', 'Не удалось отправить письмо. Попробуйте позже.');
  }

  res.json({ ok: true, retryAfter: RESEND_COOLDOWN_S });
});

// 2) Проверить код: вход, а если почты ещё нет в базе — регистрация
app.post('/auth/verify', limit(30, 10 * 60 * 1000), (req, res) => {
  const email = normEmail(req.body?.email);
  const code = String(req.body?.code ?? '').trim();
  if (!EMAIL_RE.test(email) || !/^\d{6}$/.test(code)) {
    return fail(res, 400, 'bad_request', 'Введите 6-значный код');
  }

  const row = db.prepare('SELECT * FROM login_codes WHERE email = ?').get(email);
  if (!row || row.expires_at < Date.now()) {
    return fail(res, 400, 'code_expired', 'Код истёк. Запросите новый');
  }
  if (row.attempts >= MAX_ATTEMPTS) {
    return fail(res, 429, 'too_many_attempts', 'Слишком много попыток. Запросите новый код');
  }

  if (!safeEqual(hashCode(email, code), row.code_hash)) {
    db.prepare('UPDATE login_codes SET attempts = attempts + 1 WHERE email = ?').run(email);
    return fail(res, 400, 'wrong_code', 'Неверный код');
  }

  db.prepare('DELETE FROM login_codes WHERE email = ?').run(email);

  let user = db.prepare('SELECT * FROM users WHERE email = ?').get(email);
  let isNew = false;
  if (!user) {
    const info = db.prepare('INSERT INTO users (email, created_at) VALUES (?, ?)').run(email, Date.now());
    user = { id: Number(info.lastInsertRowid), email, name: null };
    isNew = true;
  }

  res.json({ token: signToken(user), isNew, user: publicUser(user) });
});

// 3) Профиль
app.get('/me', auth, (req, res) => res.json({ user: publicUser(req.user) }));

app.post('/me', auth, (req, res) => {
  const name = String(req.body?.name ?? '').trim().replace(/\s+/g, ' ');
  if (name.length < 2 || name.length > 40) {
    return fail(res, 400, 'bad_name', 'Имя должно быть от 2 до 40 символов');
  }
  db.prepare('UPDATE users SET name = ? WHERE id = ?').run(name, req.user.id);
  res.json({ user: publicUser({ ...req.user, name }) });
});

// ---------- errors ----------

app.use((_req, res) => fail(res, 404, 'not_found', 'Не найдено'));
// eslint-disable-next-line no-unused-vars
app.use((err, _req, res, _next) => {
  if (err?.type === 'entity.parse.failed') return fail(res, 400, 'bad_json', 'Некорректный запрос');
  console.error(err);
  fail(res, 500, 'server_error', 'Ошибка сервера');
});

app.listen(PORT, '0.0.0.0', () => console.log(`NexoGram server: http://localhost:${PORT}`));
