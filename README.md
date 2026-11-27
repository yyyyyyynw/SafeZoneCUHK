# SafeZoneCUHK

A campus safety & lost-and-found app for CUHK: report incidents on a live map, chat with the people involved, and get push notifications when something happens nearby.

## Repository layout

```
backend/          FastAPI + MongoDB Atlas API (auth, events, chat)
SafeZoneCUHK/     Android app (Kotlin, Jetpack Compose, Google Maps)
```

## Features

- Email/password and Google Sign-In
- Map with incident markers by category (danger, maintenance, info, other)
- Create and browse nearby events
- Real-time chat per event (WebSocket)
- Firebase Cloud Messaging push notifications

## Backend setup

```bash
cd backend
python -m venv .venv && .venv\Scripts\activate    # Windows
pip install -r requirements.txt
```

Copy `.env.example` to `.env` and fill in your own values:

```
SECRET_KEY=<long random string>
MONGO_URI=mongodb+srv://<user>:<password>@<cluster>.mongodb.net/?appName=SafeZone
GOOGLE_CLIENT_ID=<google oauth client id>.apps.googleusercontent.com
```

Run the API:

```bash
uvicorn main:app --reload --host 0.0.0.0 --port 8000
```

> `backend/.env` is git-ignored and never committed.

## Android setup

1. Open `SafeZoneCUHK/` in Android Studio.
2. Copy `local.properties.example` to `local.properties` and fill in your keys
   (`sdk.dir`, `MAPS_API_KEY`, `FIREBASE_*`). Keys can also be provided as
   environment variables with the same names — nothing is committed to git.
   Restrict the Maps key in Google Cloud Console to your package name + signing SHA-1.
3. Point the app at your backend by editing `BASE_URL` / `WS_URL` in
   `app/src/main/java/com/example/safezonecuhk/api/ApiService.kt` and `WebSocketManager.kt`.
4. Build & run on a device with API 26+.

Firebase options (`google_app_id`, `google_api_key`, sender id, ...) are generated
from the `FIREBASE_*` properties at build time, so no `google-services.json` is needed.

## Tech stack

| Layer    | Stack |
| -------- | ----- |
| Android  | Kotlin, Jetpack Compose, Navigation, Retrofit, OkHttp WebSocket, Google Maps Compose, Firebase Messaging, Coil |
| Backend  | FastAPI, Motor (async MongoDB), JWT + bcrypt, Google ID token verification |
| Data     | MongoDB Atlas |

## License

For coursework / educational use.
