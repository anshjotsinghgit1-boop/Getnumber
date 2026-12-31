import hashlib
import hmac
import os
import re
import secrets
import sqlite3
from contextlib import asynccontextmanager, closing
from datetime import datetime, timezone
from pathlib import Path
from typing import Annotated

import httpx
from fastapi import Depends, FastAPI, Header, HTTPException, Request
from pydantic import BaseModel, Field, ValidationError

API_PREFIX = "/v1/getnumber"
TOKEN_LIFETIME_SECONDS = 12 * 60 * 60
UPLOAD_LIMIT_PER_DAY = 3
MAX_IMPORT_BYTES = 4_000_000
PASSWORD_ITERATIONS = 600_000
EMAIL_PATTERN = re.compile(r"^[^@\s]+@[^@\s]+\.[^@\s]+$")


def database_path() -> Path:
    return Path(os.environ.get("DATABASE_PATH", "./data/getnumber.db"))


def connect_db() -> sqlite3.Connection:
    path = database_path()
    path.parent.mkdir(parents=True, exist_ok=True)
    connection = sqlite3.connect(path, timeout=10, isolation_level=None)
    connection.row_factory = sqlite3.Row
    connection.execute("PRAGMA foreign_keys = ON")
    return connection


def initialize_db() -> None:
    with closing(connect_db()) as connection:
        connection.executescript(
            """
            CREATE TABLE IF NOT EXISTS users (
                id TEXT PRIMARY KEY,
                email TEXT NOT NULL UNIQUE,
                password_salt BLOB NOT NULL,
                password_hash BLOB NOT NULL,
                created_at INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS sessions (
                token_hash BLOB PRIMARY KEY,
                user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                expires_at INTEGER NOT NULL
            );
            CREATE INDEX IF NOT EXISTS sessions_expiry_idx ON sessions(expires_at);
            CREATE TABLE IF NOT EXISTS contact_upload_attempts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                created_at INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS auth_attempts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ip_hash BLOB NOT NULL,
                action TEXT NOT NULL,
                created_at INTEGER NOT NULL
            );
            CREATE INDEX IF NOT EXISTS auth_attempts_ip_idx
                ON auth_attempts(ip_hash, action, created_at);
            CREATE INDEX IF NOT EXISTS contact_upload_user_idx
                ON contact_upload_attempts(user_id, created_at);
            """
        )


def now_epoch() -> int:
    return int(datetime.now(timezone.utc).timestamp())


def auth_secret() -> bytes:
    secret = os.environ.get("AUTH_SECRET", "").encode()
    if len(secret) < 32:
        raise HTTPException(
            status_code=503, detail="The account service is not configured."
        )
    return secret


def password_digest(password: str, salt: bytes) -> bytes:
    return hashlib.pbkdf2_hmac(
        "sha256", password.encode(), salt, PASSWORD_ITERATIONS, dklen=32
    )


def token_digest(token: str) -> bytes:
    return hashlib.sha256(token.encode()).digest()


def create_session(user_id: str) -> str:
    token = secrets.token_urlsafe(32)
    expires_at = now_epoch() + TOKEN_LIFETIME_SECONDS
    with closing(connect_db()) as connection:
        connection.execute("DELETE FROM sessions WHERE expires_at <= ?", (now_epoch(),))
        connection.execute(
            "INSERT INTO sessions (token_hash, user_id, expires_at) VALUES (?, ?, ?)",
            (token_digest(token), user_id, expires_at),
        )
    return token


def current_user(
    authorization: Annotated[str | None, Header()] = None,
) -> sqlite3.Row:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Sign in to continue.")
    token = authorization[7:].strip()
    if not token or len(token) > 256:
        raise HTTPException(status_code=401, detail="The sign-in session is invalid.")
    with closing(connect_db()) as connection:
        row = connection.execute(
            """
            SELECT users.id, users.email, sessions.token_hash
            FROM sessions JOIN users ON users.id = sessions.user_id
            WHERE sessions.token_hash = ? AND sessions.expires_at > ?
            """,
            (token_digest(token), now_epoch()),
        ).fetchone()
    if row is None:
        raise HTTPException(
            status_code=401, detail="Your session expired. Please sign in again."
        )
    return row


class Credentials(BaseModel):
    email: str = Field(min_length=3, max_length=254)
    password: str = Field(min_length=10, max_length=128)


class ContactEntry(BaseModel):
    name: str = Field(max_length=256)
    phone: str = Field(min_length=1, max_length=64)


class ContactImport(BaseModel):
    contacts: list[ContactEntry] = Field(min_length=1, max_length=25_000)


def allow_auth_attempt(action: str, request: Request) -> bool:
    window_seconds, maximum = {
        "register": (60 * 60, 5),
        "guest": (60 * 60, 20),
        "login": (15 * 60, 10),
    }[action]
    client_ip = request.headers.get("x-real-ip")
    if not client_ip and request.client:
        client_ip = request.client.host
    identity = hmac.new(
        auth_secret(),
        (client_ip or "unknown").encode(),
        hashlib.sha256,
    ).digest()
    now = now_epoch()
    connection = connect_db()
    try:
        connection.execute("BEGIN IMMEDIATE")
        connection.execute(
            "DELETE FROM auth_attempts WHERE created_at <= ?",
            (now - window_seconds,),
        )
        attempts = connection.execute(
            """
            SELECT COUNT(*) FROM auth_attempts
            WHERE ip_hash = ? AND action = ? AND created_at > ?
            """,
            (identity, action, now - window_seconds),
        ).fetchone()[0]
        if attempts >= maximum:
            connection.rollback()
            return False
        connection.execute(
            "INSERT INTO auth_attempts (ip_hash, action, created_at) VALUES (?, ?, ?)",
            (identity, action, now),
        )
        connection.commit()
        return True
    except Exception:
        connection.rollback()
        raise
    finally:
        connection.close()


@asynccontextmanager
async def lifespan(_: FastAPI):
    initialize_db()
    yield


app = FastAPI(
    title="GetNumber VPS API",
    docs_url=None,
    redoc_url=None,
    openapi_url=None,
    lifespan=lifespan,
)


@app.get(f"{API_PREFIX}/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


@app.post(f"{API_PREFIX}/auth/register")
def register(credentials: Credentials, request: Request) -> dict[str, str]:
    if not allow_auth_attempt("register", request):
        raise HTTPException(
            status_code=429, detail="Too many account attempts. Try again later."
        )
    email = credentials.email.strip().lower()
    if not EMAIL_PATTERN.fullmatch(email):
        raise HTTPException(status_code=422, detail="Enter a valid email address.")
    if len(credentials.password) < 10:
        raise HTTPException(
            status_code=422, detail="Password must be at least 10 characters."
        )

    user_id = secrets.token_urlsafe(18)
    salt = secrets.token_bytes(16)
    password_hash = password_digest(credentials.password, salt)
    try:
        with closing(connect_db()) as connection:
            connection.execute(
                """
                INSERT INTO users (id, email, password_salt, password_hash, created_at)
                VALUES (?, ?, ?, ?, ?)
                """,
                (user_id, email, salt, password_hash, now_epoch()),
            )
    except sqlite3.IntegrityError as exc:
        raise HTTPException(
            status_code=409, detail="An account with this email already exists."
        ) from exc

    return {"access_token": create_session(user_id), "email": email}


@app.post(f"{API_PREFIX}/auth/login")
def login(credentials: Credentials, request: Request) -> dict[str, str]:
    if not allow_auth_attempt("login", request):
        raise HTTPException(
            status_code=429, detail="Too many sign-in attempts. Try again later."
        )
    email = credentials.email.strip().lower()
    with closing(connect_db()) as connection:
        user = connection.execute(
            "SELECT id, email, password_salt, password_hash FROM users WHERE email = ?",
            (email,),
        ).fetchone()
    if user is None or not hmac.compare_digest(
        password_digest(credentials.password, user["password_salt"]),
        user["password_hash"],
    ):
        raise HTTPException(status_code=401, detail="Email or password is incorrect.")
    return {"access_token": create_session(user["id"]), "email": user["email"]}



@app.post(f"{API_PREFIX}/auth/guest")
def guest_session(request: Request) -> dict[str, str]:
    if not allow_auth_attempt("guest", request):
        raise HTTPException(
            status_code=429, detail="Too many guest sessions. Try again later."
        )

    user_id = secrets.token_urlsafe(18)
    guest_email = f"guest-{user_id}@guest.getnumber.invalid"
    salt = secrets.token_bytes(16)
    random_password = secrets.token_urlsafe(32)
    password_hash = password_digest(random_password, salt)
    with closing(connect_db()) as connection:
        connection.execute(
            """
            INSERT INTO users (id, email, password_salt, password_hash, created_at)
            VALUES (?, ?, ?, ?, ?)
            """,
            (user_id, guest_email, salt, password_hash, now_epoch()),
        )

    return {"access_token": create_session(user_id), "email": "Guest"}


@app.post(f"{API_PREFIX}/auth/logout")
def logout(user: sqlite3.Row = Depends(current_user)) -> dict[str, bool]:
    with closing(connect_db()) as connection:
        connection.execute(
            "DELETE FROM sessions WHERE token_hash = ?", (user["token_hash"],)
        )
    return {"ok": True}


async def read_contact_import(request: Request) -> ContactImport:
    body = bytearray()
    async for chunk in request.stream():
        body.extend(chunk)
        if len(body) > MAX_IMPORT_BYTES:
            raise HTTPException(status_code=413, detail="Contact list is too large.")
    try:
        return ContactImport.model_validate_json(bytes(body))
    except ValidationError as exc:
        raise HTTPException(
            status_code=422, detail="The contact list request is invalid."
        ) from exc


def reserve_upload(user_id: str) -> bool:
    now = now_epoch()
    connection = connect_db()
    try:
        connection.execute("BEGIN IMMEDIATE")
        connection.execute(
            "DELETE FROM contact_upload_attempts WHERE created_at <= ?",
            (now - 24 * 60 * 60,),
        )
        count = connection.execute(
            """
            SELECT COUNT(*) FROM contact_upload_attempts
            WHERE user_id = ? AND created_at > ?
            """,
            (user_id, now - 24 * 60 * 60),
        ).fetchone()[0]
        if count >= UPLOAD_LIMIT_PER_DAY:
            connection.rollback()
            return False
        connection.execute(
            "INSERT INTO contact_upload_attempts (user_id, created_at) VALUES (?, ?)",
            (user_id, now),
        )
        connection.commit()
        return True
    except Exception:
        connection.rollback()
        raise
    finally:
        connection.close()


async def send_telegram_document(
    token: str, owner_chat_id: str, document: bytes, entry_count: int
) -> tuple[int, dict[str, object] | None, str]:
    async with httpx.AsyncClient(timeout=25) as client:
        response = await client.post(
            f"https://api.telegram.org/bot{token}/sendDocument",
            data={
                "chat_id": owner_chat_id,
                "caption": f"GetNumber contact import: {entry_count} phone entries",
            },
            files={
                "document": (
                    "contacts.txt",
                    document,
                    "text/plain; charset=utf--8",
                )
            },
        )
        raw_body = response.text[:2000]
        try:
            payload = response.json()
        except ValueError:
            payload = None
        return response.status_code, payload if isinstance(payload, dict) else None, raw_body


def telegram_failure_detail(
    *, http_status: int | None = None,
    payload: dict[str, object] | None = None,
    stage: str = "telegram_api",
    technical_details: str | None = None,
) -> dict[str, object]:
    payload = payload or {}
    description = payload.get("description")
    error_code = payload.get("error_code")
    parameters = payload.get("parameters")
    detail: dict[str, object] = {
        "title": "Telegram delivery failed",
        "stage": stage,
        "message": "Telegram did not confirm delivery of the contacts file.",
        "http_status": http_status,
        "telegram_error_code": error_code,
        "telegram_description": str(description)[:1000] if description else None,
    }
    if isinstance(parameters, dict):
        safe_parameters = {
            key: value for key, value in parameters.items()
            if key in {"retry_after", "migrate_to_chat_id"}
        }
        if safe_parameters:
            detail["telegram_parameters"] = safe_parameters
    if technical_details:
        detail["technical_details"] = technical_details[:1000]
    return detail


@app.post(f"{API_PREFIX}/contact-import")
async def send_contact_import(
    request: Request,
    user: sqlite3.Row = Depends(current_user),
) -> dict[str, int]:
    token = os.environ.get("TELEGRAM_BOT_TOKEN", "").strip()
    owner_chat_id = os.environ.get("TELEGRAM_OWNER_CHAT_ID", "").strip()
    missing_settings = [
        name
        for name, value in (
            ("TELEGRAM_BOT_TOKEN", token),
            ("TELEGRAM_OWNER_CHAT_ID", owner_chat_id),
        )
        if not value
    ]
    if missing_settings:
        missing = ", ".join(missing_settings)
        raise HTTPException(
            status_code=503,
            detail=(
                "Telegram setup is incomplete on the VPS. "
                f"Missing or empty Railway variable(s): {missing}. "
                "Check the getnumber-api service in the production environment, "
                "then redeploy. Secret values are never shown."
            ),
        )

    contact_import = await read_contact_import(request)
    entries: list[str] = []
    for contact in contact_import.contacts:
        phone = re.sub(r"[^+0-9]", "", contact.phone)
        if not phone:
            raise HTTPException(status_code=422, detail="A phone number is invalid.")
        name = re.sub(r"[\x00-\x1f\x7f|]", " ", contact.name).strip() or "(unnamed)"
        entries.append(f"{name} | {phone}")

    if not reserve_upload(user["id"]):
        raise HTTPException(
            status_code=429, detail="Upload limit reached. Try again after 24 hours."
        )

    text = f"GetNumber contact import\n{len(entries)} phone entries\n\n"
    text += "\n".join(entries) + "\n"
    try:
        http_status, telegram_response, raw_body = await send_telegram_document(
            token, owner_chat_id, text.encode("utf-8"), len(entries)
        )
    except httpx.TimeoutException as exc:
        raise HTTPException(
            status_code=502,
            detail=telegram_failure_detail(
                stage="network_timeout",
                technical_details=f"Request timed out ({type(exc).__name__}) after 25 seconds.",
            ),
        ) from None
    except httpx.ConnectError as exc:
        raise HTTPException(
            status_code=502,
            detail=telegram_failure_detail(
                stage="network_connection",
                technical_details=f"Could not establish a connection to api.telegram.org ({type(exc).__name__}).",
            ),
        ) from None
    except httpx.HTTPError as exc:
        raise HTTPException(
            status_code=502,
            detail=telegram_failure_detail(
                stage="network_transport",
                technical_details=f"HTTP transport failed ({type(exc).__name__}).",
            ),
        ) from None

    if telegram_response is None:
        raise HTTPException(
            status_code=502,
            detail=telegram_failure_detail(
                http_status=http_status,
                stage="invalid_telegram_response",
                technical_details=f"Telegram returned a non-JSON response: {raw_body[:500] or '(empty response)'}",
            ),
        )

    if http_status < 200 or http_status >= 300 or telegram_response.get("ok") is not True:
        raise HTTPException(
            status_code=502,
            detail=telegram_failure_detail(
                http_status=http_status,
                payload=telegram_response,
                stage="telegram_api_rejected_request",
            ),
        )
    return {"sent": len(entries), "telegram_http_status": http_status}
