"""密碼雜湊與 JWT 認證。"""

from datetime import UTC, datetime, timedelta

import bcrypt
from fastapi import Depends, HTTPException, status
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from jose import JWTError, jwt

import config
from database import users

# HTTPBearer 直接接受 `Authorization: Bearer <token>`，
# 比 OAuth2PasswordBearer 更符合我們用 JSON body 登入的實際情況。
bearer_scheme = HTTPBearer(auto_error=False)

_BCRYPT_MAX_BYTES = 72


def hash_password(password: str) -> str:
    return bcrypt.hashpw(_encode(password), bcrypt.gensalt()).decode("utf-8")


def verify_password(plain_password: str, hashed_password: str | None) -> bool:
    if not hashed_password:
        return False
    try:
        return bcrypt.checkpw(_encode(plain_password), hashed_password.encode("utf-8"))
    except ValueError:
        # 舊資料或損壞的雜湊值
        return False


def _encode(password: str) -> bytes:
    # bcrypt 只處理前 72 bytes，明確截斷避免版本差異造成的行為不一致
    return password.encode("utf-8")[:_BCRYPT_MAX_BYTES]


def create_access_token(email: str) -> str:
    now = datetime.now(UTC)
    payload = {
        "sub": email,
        "iat": now,
        "exp": now + timedelta(minutes=config.ACCESS_TOKEN_EXPIRE_MINUTES),
    }
    return jwt.encode(payload, config.SECRET_KEY, algorithm=config.ALGORITHM)


def _unauthorized(detail: str = "Could not validate credentials") -> HTTPException:
    return HTTPException(
        status_code=status.HTTP_401_UNAUTHORIZED,
        detail=detail,
        headers={"WWW-Authenticate": "Bearer"},
    )


async def get_current_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
) -> dict:
    if credentials is None or credentials.scheme.lower() != "bearer":
        raise _unauthorized("Not authenticated")

    try:
        payload = jwt.decode(
            credentials.credentials,
            config.SECRET_KEY,
            algorithms=[config.ALGORITHM],
        )
    except JWTError:
        raise _unauthorized() from None

    email = payload.get("sub")
    if not email:
        raise _unauthorized()

    user = await users.find_one({"email": email})
    if user is None:
        raise _unauthorized()
    return user


def display_name(user: dict) -> str:
    """對外顯示名稱：優先用使用者設定的名字，退回 Email。"""
    return (user.get("name") or "").strip() or user.get("email", "Anonymous")
