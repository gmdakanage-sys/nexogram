import nodemailer from 'nodemailer';

const { SMTP_HOST, SMTP_PORT, SMTP_USER, SMTP_PASS, MAIL_FROM } = process.env;
const port = Number(SMTP_PORT || 465);
const enabled = Boolean(SMTP_HOST && SMTP_USER && SMTP_PASS);

const transporter = enabled
  ? nodemailer.createTransport({
      host: SMTP_HOST,
      port,
      secure: port === 465,
      auth: { user: SMTP_USER, pass: SMTP_PASS },
    })
  : null;

if (!enabled) {
  console.log('[mail] SMTP не настроен — коды входа будут печататься в консоль.');
}

export async function sendCodeEmail(to, code) {
  if (!enabled) {
    console.log(`[DEV] Код для ${to}: ${code}`);
    return;
  }

  await transporter.sendMail({
    from: MAIL_FROM || `NexoGram <${SMTP_USER}>`,
    to,
    subject: `${code} — код для входа в NexoGram`,
    text: `Ваш код для входа в NexoGram: ${code}\n\nКод действует 5 минут. Никому его не сообщайте.\nЕсли вы не запрашивали код, просто проигнорируйте это письмо.`,
    html: `
      <div style="font-family:Arial,sans-serif;max-width:420px;margin:0 auto;padding:24px">
        <h2 style="margin:0 0 8px">NexoGram</h2>
        <p style="color:#555;margin:0 0 20px">Ваш код для входа:</p>
        <div style="font-size:36px;font-weight:bold;letter-spacing:8px;padding:16px 0">${code}</div>
        <p style="color:#777;font-size:13px">Код действует 5 минут. Никому его не сообщайте.<br>
        Если вы не запрашивали код, просто проигнорируйте это письмо.</p>
      </div>`,
  });
}
