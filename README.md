# NexoGram — шаг 1: вход и регистрация по коду из почты

```
nexogram/
├── server/    Node.js-сервер: шлёт 6-значный код на почту, проверяет его, выдаёт токен
└── android/   Android-приложение (Kotlin + Jetpack Compose)
```

Как это работает: пользователь вводит почту → сервер отправляет письмо с кодом →
пользователь вводит 6 цифр в приложении → если почта уже есть в базе, это вход,
если нет — создаётся аккаунт и приложение просит ввести имя.

## 1. Запустить сервер

Нужен Node.js 22.13 или новее (в нём уже есть встроенная SQLite, компилировать ничего не нужно).

```
cd server
npm install
cp .env.example .env      # Windows: copy .env.example .env
```

Откройте `.env` и впишите `JWT_SECRET` (длинная случайная строка):

```
node -e "console.log(require('crypto').randomBytes(32).toString('hex'))"
```

Запуск: `npm start`

Пока SMTP в `.env` не настроен, код печатается прямо в консоль сервера — так удобно тестировать.

### Настоящая отправка писем через Gmail

1. В аккаунте Google включите двухэтапную аутентификацию.
2. Создайте «пароль приложения»: https://myaccount.google.com/apppasswords
3. В `.env` раскомментируйте строки `SMTP_*` и `MAIL_FROM`, в `SMTP_PASS` вставьте этот пароль.
4. Перезапустите сервер.

## 2. Собрать APK

1. Откройте папку `android` в Android Studio и дождитесь синхронизации Gradle.
2. В `android/gradle.properties` укажите `API_BASE_URL`:
   - сервер на этом же телефоне (Termux): `http://127.0.0.1:3000`
   - эмулятор: `http://10.0.2.2:3000`
   - телефон в той же Wi-Fi сети: `http://IP-компьютера:3000` (порт 3000 должен быть открыт в брандмауэре)
   - сервер в интернете: `https://ваш-домен`
3. Меню **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. Готовый файл: `android/app/build/outputs/apk/debug/app-debug.apk`. Перекиньте его на телефон и установите.

Из командной строки: `./gradlew assembleDebug` (Windows: `gradlew.bat assembleDebug`).

`http://` разрешён только в debug-сборке. Для release-сборки нужен HTTPS.


## Без компьютера: всё с телефона

**APK собирает GitHub** (бесплатно): в проекте уже есть `.github/workflows/build-apk.yml`.
Залейте проект в свой репозиторий на github.com — во вкладке **Actions** появится сборка
**Build APK**, а готовый файл будет в разделе **Artifacts** (`NexoGram-apk`).

**Сервер запускается в Termux** (ставьте с F-Droid, версия из Google Play устарела):

```
pkg install -y nodejs git
cd ~/nexogram/server
npm install
echo "JWT_SECRET=$(head -c 32 /dev/urandom | base64 | tr -dc A-Za-z0-9)" > .env
termux-wake-lock
npm start
```

Пока почта не настроена, код входа появляется в окне Termux.

## API

| Метод | Путь | Что делает |
|---|---|---|
| POST | `/auth/request-code` | `{email}` — отправляет код на почту |
| POST | `/auth/verify` | `{email, code}` — проверяет код, возвращает `{token, isNew, user}` |
| GET | `/me` | профиль (заголовок `Authorization: Bearer <token>`) |
| POST | `/me` | `{name}` — сохраняет имя |

## Защита

- В базе хранится не код, а его HMAC; код живёт 5 минут и одноразовый.
- 5 попыток ввода на один код.
- Повторная отправка — не чаще раза в 60 секунд, плюс лимит запросов по IP.
- Токен (JWT) действует 30 дней.

## Что дальше

Чаты и сообщения (WebSocket), список контактов, фото профиля, push-уведомления.
Вход через кнопку «Войти с Google» можно добавить рядом с кодом из почты.
