"""個人資料與頭像上傳。"""

import io
import logging
import os
import uuid

from fastapi import APIRouter, Depends, File, HTTPException, Request, UploadFile
from PIL import Image, ImageOps, UnidentifiedImageError

import config
from database import users
from schemas import UploadResponse, UserProfileResponse, UserUpdate
from security import get_current_user

logger = logging.getLogger(__name__)

router = APIRouter(prefix="/profile", tags=["profile"])

_ALLOWED_CONTENT_TYPES = {"image/jpeg", "image/png", "image/webp"}
_AVATAR_URL_MARKER = "/static/avatars/"

os.makedirs(config.UPLOAD_DIR, exist_ok=True)


def _public_base_url(request: Request) -> str:
    if config.PUBLIC_BASE_URL:
        return config.PUBLIC_BASE_URL
    return str(request.base_url).rstrip("/")


def _profile(user: dict) -> dict:
    return {
        "name": (user.get("name") or "").strip() or user["email"],
        "email": user["email"],
        "avatar_url": user.get("avatar_url"),
    }


def _remove_old_avatar(avatar_url: str | None) -> None:
    """刪除使用者先前上傳的本機頭像（只處理 /static/avatars/ 底下的檔案）。"""
    if not avatar_url or _AVATAR_URL_MARKER not in avatar_url:
        return
    filename = os.path.basename(avatar_url.split(_AVATAR_URL_MARKER, 1)[1])
    if not filename:
        return
    path = os.path.join(config.UPLOAD_DIR, filename)
    try:
        if os.path.isfile(path):
            os.remove(path)
    except OSError:
        logger.warning("無法刪除舊頭像：%s", path)


@router.get("", response_model=UserProfileResponse)
async def read_profile(current_user: dict = Depends(get_current_user)) -> dict:
    return _profile(current_user)


@router.put("", response_model=UserProfileResponse)
async def update_profile(
    payload: UserUpdate,
    current_user: dict = Depends(get_current_user),
) -> dict:
    updates = {"name": payload.name}
    if payload.avatar_url is not None:
        updates["avatar_url"] = payload.avatar_url

    await users.update_one({"email": current_user["email"]}, {"$set": updates})
    current_user.update(updates)
    return _profile(current_user)


@router.post("/avatar", response_model=UploadResponse, status_code=201)
async def upload_avatar(
    request: Request,
    avatar: UploadFile = File(...),
    current_user: dict = Depends(get_current_user),
) -> dict:
    content_type = (avatar.content_type or "").split(";")[0].strip().lower()
    if content_type not in _ALLOWED_CONTENT_TYPES:
        raise HTTPException(
            status_code=415,
            detail="Only JPEG, PNG or WebP images are allowed.",
        )

    # 先讀取（上限 + 1 byte）再判斷大小，避免超大檔案塞爆記憶體 / 磁碟
    raw = await avatar.read(config.MAX_AVATAR_BYTES + 1)
    if len(raw) > config.MAX_AVATAR_BYTES:
        raise HTTPException(
            status_code=413,
            detail=f"Image is larger than {config.MAX_AVATAR_BYTES // (1024 * 1024)} MB.",
        )
    if not raw:
        raise HTTPException(status_code=400, detail="Empty file.")

    try:
        with Image.open(io.BytesIO(raw)) as image:
            image.load()
            image = ImageOps.exif_transpose(image)
            if image.mode != "RGB":
                image = image.convert("RGB")
            image.thumbnail((config.AVATAR_MAX_SIDE, config.AVATAR_MAX_SIDE))
            filename = f"{uuid.uuid4().hex}.jpg"
            destination = os.path.join(config.UPLOAD_DIR, filename)
            image.save(destination, "JPEG", quality=85, optimize=True)
    except (UnidentifiedImageError, OSError, ValueError):
        raise HTTPException(status_code=400, detail="File is not a valid image.") from None

    avatar_url = f"{_public_base_url(request)}{_AVATAR_URL_MARKER}{filename}"
    _remove_old_avatar(current_user.get("avatar_url"))

    await users.update_one(
        {"email": current_user["email"]},
        {"$set": {"avatar_url": avatar_url}},
    )
    return {"avatar_url": avatar_url}
