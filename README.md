# GetNumber

GetNumber is a Flutter Android app with a small FastAPI service intended to run on your VPS. The app creates or signs into an account on the VPS. After the user reads and accepts the contact-sharing disclosure and grants Android permission, it saves contacts locally and posts their names and phone numbers to the VPS. The VPS creates `contacts.txt` in memory and sends it to the configured Telegram owner chat.

The Android app never contains the Telegram bot token. The VPS stores account email addresses, password hashes, session-token hashes, and upload timestamps; it does not persist contact entries. The Telegram bot owner receives a copy that the app cannot revoke or delete.

## VPS setup

The API is namespaced under `/v1/getnumber` so it can sit beside an existing API. It provides account registration, login/logout, contact upload, and a health check.

1. Revoke the bot token that was previously exposed in the public repository and screenshot using BotFather, then generate a replacement. Start the bot conversation from the receiving owner account and obtain that private chat ID.
2. On the VPS, make sure Docker Compose and an HTTPS reverse proxy for `api.aicredits.in` are available. For Nginx, route the new path without stripping its prefix:
   ```nginx
   location /v1/getnumber/ {
       client_max_body_size 5m;
       proxy_pass http://127.0.0.1:8000;
       proxy_set_header Host $host;
       proxy_set_header X-Real-IP $remote_addr;
       proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
       proxy_set_header X-Forwarded-Proto $scheme;
   }
   ```
   Keep the existing TLS configuration for the domain; do not expose port 8000 publicly.
3. Copy `server/.env.example` to `server/.env` and set its values. Generate `AUTH_SECRET` with `python3 -c 'import secrets; print(secrets.token_urlsafe(48))'`. Set `TELEGRAM_BOT_TOKEN` to the replacement token and `TELEGRAM_OWNER_CHAT_ID` to the owner's private chat ID. Set `.env` permissions to `600`; never commit it. The API binds to localhost and the SQLite database is kept in a persistent Docker volume.
4. From `server/`, start the service with `docker compose up -d --build`.
5. Verify the HTTPS route responds: `curl -fsS https://api.aicredits.in/v1/getnumber/health`.
6. Push this repository's app changes and run the GitHub Actions APK workflow. The workflow builds with `AI_BASE_URL=https://api.aicredits.in/v1`; local builds can pass the same value with `--dart-define=AI_BASE_URL=https://api.aicredits.in/v1`.

The service limits account creation to five attempts per source IP per hour, sign-in to ten per source IP per 15 minutes, and uploads to three per account per 24 hours. Uploads require a signed-in account. The app keeps the access token in memory, so a user signs in again after restarting the app.

This is a minimal account service: it does not yet verify email ownership or provide password reset. Add those before public release, and make sure your consent, privacy notice, and handling of other people's contact details meet the requirements for your users.

Run the API tests with `cd server && python -m unittest -v test_app.py` after installing `server/requirements.txt`.
