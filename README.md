# GetNumber

Android starter app for a virtual-number request flow.

## Current status
- Native Android app (Kotlin).
- Local prototype signup/login (not production authentication).
- Virtual-number request landing page.
- Android system contact picker for individually selected phone contacts.
- Review screen and local pending state.
- GitHub Actions builds a debug APK on every push, pull request, and manual run.

## Important integration work before public release
- Replace local prototype authentication with a secure backend.
- Add a backend endpoint and Telegram bot webhook/polling service for request delivery and administrator approval.
- Store bot credentials only as server-side GitHub/VPS secrets; never in the APK.
- Implement data retention, deletion, privacy policy, and user-request audit trail.
- This starter intentionally does not transmit contact information. The current UI lets a user select one contact and review it locally.

## Build
GitHub Actions -> Build Android APK -> Artifacts -> GetNumber-debug-apk.
