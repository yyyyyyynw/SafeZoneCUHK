"""FCM token 註冊（給推播用）。"""

from datetime import UTC, datetime

from fastapi import APIRouter, Depends

from database import fcm_tokens
from schemas import FcmTokenRequest
from security import get_current_user

router = APIRouter(tags=["notifications"])


@router.post("/fcm/register")
async def register_fcm_token(
    payload: FcmTokenRequest,
    current_user: dict = Depends(get_current_user),
) -> dict:
    await fcm_tokens.update_one(
        {"token": payload.fcm_token},
        {
            "$set": {
                "email": current_user["email"],
                "updated_at": datetime.now(UTC),
            }
        },
        upsert=True,
    )
    return {"message": "FCM token registered"}
