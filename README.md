# GetNumber

GetNumber is a Flutter Android app with a FastAPI backend hosted on Railway. The app creates a guest session or signs into an account. After the user reviews and accepts the contact-sharing disclosure and grants Android permission, it can save contacts locally and submit their names and phone numbers to the API. The API forwards the submitted list to the configured Telegram owner chat.

The Android app does not contain the Telegram bot token. The backend stores account details, password hashes, session-token hashes, and upload timestamps; it does not persist contact entries. The Telegram recipient receives a copy that the app cannot revoke or delete. Only import contacts belonging to people who have agreed to this sharing.

## Railway deployment

The API is namespaced under `/v1/getnumber` and provides account registration, login/logout, contact import, and a health check.

1. Deploy the `server/` directory on Railway using its `Dockerfile`.
2. Attach a persistent volume mounted at `/data`.
3. Configure these Railway variables:
   - `AUTH_SECRET`: a random secret of at least 32 bytes.
   - `DATABASE_PATH=/data/getnumber.db`.
   - `TELEGRAM_BOT_TOKEN`: the private bot token.
   - `TELEGRAM_OWNER_CHAT_ID`: the receiving Telegram chat ID.
4. Keep the bot token and auth secret private. Never put them in the Flutter app or commit them to Git.
5. Verify the health endpoint: `https://getnumber-api-production.up.railway.app/v1/getnumber/health`.

## Android APK

GitHub Actions runs the API tests, analyzes the Flutter source, and builds a release APK on pushes and manual workflow dispatches. The workflow supplies the Railway API base URL through `GETNUMBER_API_BASE_URL`.

For a local release build, run:

```sh
flutter pub get
flutter build apk --release --dart-define=GETNUMBER_API_BASE_URL=https://getnumber-api-production.up.railway.app/v1
```

The service rate-limits account attempts and contact uploads. Uploads require an authenticated session and are limited to three per account per 24 hours.

This is a minimal account service: it does not yet verify email ownership or provide password reset. Before public release, add appropriate account-recovery protections and ensure the privacy notice, consent flow, and handling of other people's contact information meet the requirements for your users.

Run API tests with `cd server && python -m unittest -v test_app.py` after installing `server/requirements.txt`.
