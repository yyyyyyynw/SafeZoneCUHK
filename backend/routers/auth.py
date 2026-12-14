"""註冊、登入、Google 登入。"""

import logging
from datetime import UTC, datetime

from fastapi import APIRouter, HTTPException, status
from google.auth.transport import requests as google_requests
from google.oauth2 import id_token
from pymongo.errors import DuplicateKeyError

import config
from database import users
from schemas import GoogleLoginRequest, Token, UserLogin, UserRegister
from security import create_access_token, hash_password, verify_password

logger = logging.getLogger(__name__)

router = APIRouter(tags=["auth"])


def _token_response(user: dict, message: str) -> dict:
    return {
        "token": create_access_token(user["email"]),
        "message": message,
        "name": (user.get("name") or "").strip() or user["email"],
        "email": user["email"],
        "avatar_url": user.get("avatar_url"),
    }


@router.post("/register", response_model=Token, status_code=status.HTTP_201_CREATED)
async def register(payload: UserRegister) -> dict:
    if await users.find_one({"email": payload.email}):
        raise HTTPException(status_code=400, detail="Email already registered")

    new_user = {
        "email": payload.email,
        "password": hash_password(payload.password),
        "name": payload.name,
        "avatar_url": None,
        "auth_provider": "local",
        "created_at": datetime.now(UTC),
    }

    try:
        await users.insert_one(new_user)
    except DuplicateKeyError:
        # 同時有兩個請求註冊同一個 Email
        raise HTTPException(status_code=400, detail="Email already registered") from None

    return _token_response(new_user, "Registration successful")


@router.post("/login", response_model=Token)
async def login(payload: UserLogin) -> dict:
    db_user = await users.find_one({"email": payload.email})
    if not db_user:
        raise HTTPException(status_code=401, detail="Invalid email or password")

    # Google 建立的帳號沒有密碼
    if not db_user.get("password"):
        raise HTTPException(
            status_code=400,
            detail="This account was created with Google. Please sign in with Google.",
        )

    if not verify_password(payload.password, db_user.get("password")):
        raise HTTPException(status_code=401, detail="Invalid email or password")

    return _token_response(db_user, "Login successful")


@router.post("/google-login", response_model=Token)
async def google_login(payload: GoogleLoginRequest) -> dict:
    if not config.GOOGLE_CLIENT_ID:
        raise HTTPException(
            status_code=503,
            detail="Google login is not configured on the server.",
        )

    try:
        id_info = id_token.verify_oauth2_token(
            payload.idToken,
            google_requests.Request(),
            config.GOOGLE_CLIENT_ID,
        )
    except ValueError:
        # 過期、audience 不符、簽章錯誤等
        raise HTTPException(status_code=401, detail="Invalid Google token") from None
    except Exception as exc:  # pragma: no cover - Google 憑證服務無法連線
        logger.exception("Google token 驗證時發生非預期錯誤")
        raise HTTPException(
            status_code=401,
            detail="Could not verify Google token",
        ) from exc

    if not id_info.get("email_verified"):
        raise HTTPException(status_code=401, detail="Google email is not verified")

    email = id_info.get("email", "").strip().lower()
    if not email:
        raise HTTPException(status_code=401, detail="Google token has no email")

    name = (id_info.get("name") or "").strip() or email
    picture = id_info.get("picture")

    db_user = await users.find_one({"email": email})
    if db_user is None:
        db_user = {
            "email": email,
            "password": "",
            "name": name,
            "avatar_url": picture,
            "auth_provider": "google",
            "created_at": datetime.now(UTC),
        }
        try:
            await users.insert_one(db_user)
        except DuplicateKeyError:
            db_user = await users.find_one({"email": email})
            if db_user is None:
                raise HTTPException(
                    status_code=400,
                    detail="Could not create account",
                ) from None
    else:
        # 補齊缺少的資料，但不覆寫使用者自己改過的名字 / 頭像
        updates = {}
        if not db_user.get("name"):
            updates["name"] = name
        if not db_user.get("avatar_url") and picture:
            updates["avatar_url"] = picture
        if updates:
            await users.update_one({"email": email}, {"$set": updates})
            db_user.update(updates)

    return _token_response(db_user, "Google login successful")
