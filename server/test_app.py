import os
import sqlite3
import tempfile
import unittest
from pathlib import Path
from unittest.mock import AsyncMock, patch

os.environ["AUTH_SECRET"] = "test-secret-value-that-is-at-least-32-bytes"
os.environ["TELEGRAM_BOT_TOKEN"] = "test-bot-token"
os.environ["TELEGRAM_OWNER_CHAT_ID"] = "123456"
_temporary_db = tempfile.TemporaryDirectory()
os.environ["DATABASE_PATH"] = str(Path(_temporary_db.name) / "test.db")

import httpx

import app


class GetNumberApiTests(unittest.IsolatedAsyncioTestCase):
    async def asyncSetUp(self) -> None:
        self.lifespan = app.app.router.lifespan_context(app.app)
        await self.lifespan.__aenter__()
        self.client = httpx.AsyncClient(
            transport=httpx.ASGITransport(app=app.app),
            base_url="http://testserver",
        )

    async def asyncTearDown(self) -> None:
        await self.client.aclose()
        await self.lifespan.__aexit__(None, None, None)

    async def register(self, email: str) -> str:
        response = await self.client.post(
            "/v1/getnumber/auth/register",
            json={"email": email, "password": "a-strong-password"},
        )
        self.assertEqual(response.status_code, 200, response.text)
        return response.json()["access_token"]

    async def test_account_signup_login_and_logout(self) -> None:
        token = await self.register("person@example.com")
        duplicate = await self.client.post(
            "/v1/getnumber/auth/register",
            json={"email": "person@example.com", "password": "a-strong-password"},
        )
        self.assertEqual(duplicate.status_code, 409)

        login = await self.client.post(
            "/v1/getnumber/auth/login",
            json={"email": "person@example.com", "password": "a-strong-password"},
        )
        self.assertEqual(login.status_code, 200, login.text)
        logout = await self.client.post(
            "/v1/getnumber/auth/logout",
            headers={"Authorization": f"Bearer {token}"},
        )
        self.assertEqual(logout.status_code, 200)
        expired = await self.client.post(
            "/v1/getnumber/auth/logout",
            headers={"Authorization": f"Bearer {token}"},
        )
        self.assertEqual(expired.status_code, 401)

    async def test_guest_session_allows_app_access_without_registered_account(self) -> None:
        response = await self.client.post("/v1/getnumber/auth/guest", json={})
        self.assertEqual(response.status_code, 200, response.text)
        self.assertTrue(response.json()["access_token"])
        self.assertEqual(response.json()["email"], "Guest")

    async def test_contacts_require_login_and_are_forwarded_as_file(self) -> None:
        payload = {"contacts": [{"name": "Jane Doe", "phone": "+1 (555) 010-1234"}]}
        anonymous = await self.client.post(
            "/v1/getnumber/contact-import", json=payload
        )
        self.assertEqual(anonymous.status_code, 401)

        token = await self.register("contacts@example.com")
        telegram = AsyncMock(return_value=(200, {"ok": True}, '{"ok":true}'))
        with patch.object(app, "send_telegram_document", telegram):
            response = await self.client.post(
                "/v1/getnumber/contact-import",
                json=payload,
                headers={"Authorization": f"Bearer {token}"},
            )
        self.assertEqual(response.status_code, 200, response.text)
        self.assertEqual(response.json(), {"sent": 1})
        telegram.assert_awaited_once()
        self.assertEqual(telegram.await_args.args[:2], ("test-bot-token", "123456"))
        self.assertIn(b"Jane Doe | +15550101234", telegram.await_args.args[2])

        with sqlite3.connect(os.environ["DATABASE_PATH"]) as connection:
            tables = {
                row[0]
                for row in connection.execute(
                    "SELECT name FROM sqlite_master WHERE type = 'table'"
                )
            }
        self.assertNotIn("contacts", tables)

    async def test_upload_limit_is_enforced_per_account(self) -> None:
        token = await self.register("rate@example.com")
        headers = {"Authorization": f"Bearer {token}"}
        payload = {"contacts": [{"name": "Test", "phone": "5550100"}]}
        telegram = AsyncMock(return_value=(200, {"ok": True}, '{"ok":true}'))
        with patch.object(app, "send_telegram_document", telegram):
            for _ in range(3):
                response = await self.client.post(
                    "/v1/getnumber/contact-import", json=payload, headers=headers
                )
                self.assertEqual(response.status_code, 200, response.text)
            limited = await self.client.post(
                "/v1/getnumber/contact-import", json=payload, headers=headers
            )
        self.assertEqual(limited.status_code, 429)
        self.assertEqual(telegram.await_count, 3)


if __name__ == "__main__":
    unittest.main()
