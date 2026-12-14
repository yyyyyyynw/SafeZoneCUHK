# SafeZoneCUHK

A campus safety & lost-and-found app for CUHK: report incidents on a live map, chat with the people involved, and get push notifications when something happens nearby.

## Repository layout

```
backend/          FastAPI + MongoDB Atlas API (auth, events, chat, FCM push)
  routers/        auth / profile / events / chat / notifications
  tests/          pytest unit tests (no database required)
SafeZoneCUHK/     Android app (Kotlin, Jetpack Compose, Google Maps)
.github/          CI: backend lint + tests, Android debug build + unit tests
```

## Features

- Email/password and Google Sign-In (JWT, password hashing with bcrypt)
- Map with incident markers by category (danger, maintenance, info, other)
- Create and browse recent nearby events (7-day window, paginated)
- Per-event chat rooms with real-time FCM push to room participants
- Push notification when a new incident is reported
- Profile editing with image upload (server-side validation + resize)
- Session persists across app restarts (token stored with EncryptedSharedPreferences)

## Backend setup

```bash
cd backend
python -m venv .venv
.venv\Scripts\activate          # Windows
# source .venv/bin/activate     # macOS / Linux
pip install -r requirements.txt
```

Copy `.env.example` to `.env` and fill in your own values:

| Variable | Required | Description |
| --- | --- | --- |
| `SECRET_KEY` | yes | Long random string used to sign JWTs |
| `MONGO_URI` | yes | MongoDB Atlas connection string |
| `GOOGLE_CLIENT_ID` | for Google login | Web Client ID (same value as the app) |
| `ACCESS_TOKEN_EXPIRE_MINUTES` | no | Token lifetime, default 7 days |
| `CORS_ORIGINS` | no | Comma-separated allowlist; defaults to `*` |
| `PUBLIC_BASE_URL` | no | Public URL used for avatar links |
| `MAX_AVATAR_BYTES` | no | Upload limit, default 5 MB |
| `EVENT_DEFAULT_DAYS` | no | Default map window, default 7 days |
| `FIREBASE_CREDENTIALS` | for push | Path to a Firebase service-account JSON |

Run the API:

```bash
uvicorn main:app --reload --host 0.0.0.0 --port 8000
```

Open http://localhost:8000/docs for the interactive API docs.

### Push notifications (optional)

1. Firebase Console → Project settings → Service accounts → *Generate new private key*.
2. Save the JSON outside the repository (never commit it).
3. Set `FIREBASE_CREDENTIALS=/absolute/path/to/service-account.json` in `backend/.env`.

If `FIREBASE_CREDENTIALS` is empty the server still works; it just skips sending
notifications (and logs that FCM is disabled).

## Android setup

1. Open `SafeZoneCUHK/` in Android Studio.
2. Copy `local.properties.example` to `local.properties` and fill in your keys
   (`sdk.dir`, `MAPS_API_KEY`, `GOOGLE_WEB_CLIENT_ID`, `FIREBASE_*`, `BACKEND_BASE_URL`).
   Keys can also be provided as environment variables with the same names — nothing is
   committed to git. Restrict the Maps key in Google Cloud Console to your package name
   plus signing SHA-1.
3. Build & run on a device with API 26+.

`BACKEND_BASE_URL` defaults to `http://10.0.2.2:8000/` (the emulator's alias for your
machine). For a physical device, use your computer's LAN IP or an HTTPS domain, for example:

```properties
BACKEND_BASE_URL=http://192.168.1.20:8000/
```

Cleartext HTTP is only allowed for `10.0.2.2`, `localhost` and `127.0.0.1`
(see `res/xml/network_security_config.xml`). To test against a LAN IP, add that host to
the same file — production deployments should use HTTPS.

Firebase options (`google_app_id`, `google_api_key`, sender id, ...) are generated from the
`FIREBASE_*` properties at build time, so no `google-services.json` is needed.

## API overview

| Method | Path | Auth | Description |
| --- | --- | --- | --- |
| POST | `/register` | – | Create account, returns JWT |
| POST | `/login` | – | Password login |
| POST | `/google-login` | – | Verify Google ID token |
| GET | `/profile` | ✅ | Current profile |
| PUT | `/profile` | ✅ | Update name / avatar |
| POST | `/profile/avatar` | ✅ | Upload avatar (JPEG/PNG/WebP, ≤5 MB) |
| GET | `/events` | ✅ | Recent events (`limit`, `days`, optional bbox) |
| POST | `/events` | ✅ | Report an event (author taken from JWT) |
| GET | `/chat/{event_id}` | ✅ | Chat history, joins the room |
| POST | `/chat` | ✅ | Send a message (pushes to room participants) |
| POST | `/fcm/register` | ✅ | Register a device token |
| GET | `/health` | – | Health check |

## Tests

```bash
# Backend (no MongoDB needed)
cd backend
pip install -r requirements-dev.txt
ruff check .
pytest

# Android unit tests
cd SafeZoneCUHK
./gradlew testDebugUnitTest
```

CI (`.github/workflows/ci.yml`) runs ruff + pytest and builds the debug APK.

## Tech stack

| Layer    | Stack |
| -------- | ----- |
| Android  | Kotlin, Jetpack Compose, Navigation, Retrofit, Google Maps Compose, Firebase Messaging, EncryptedSharedPreferences, Coil |
| Backend  | FastAPI, Motor (async MongoDB), JWT + bcrypt, Google ID token verification, Pillow, Firebase Admin SDK |
| Data     | MongoDB Atlas |

## License

For coursework / educational use.
