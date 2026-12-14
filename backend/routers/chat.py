"""每個事件的聊天室。

訊息只會推送給「曾進入該聊天室」的參加者，避免把聊天內容
推給全校所有使用者。
"""

from datetime import UTC, datetime

from bson import ObjectId
from bson.errors import InvalidId
from fastapi import APIRouter, Depends, HTTPException, Query, status

from database import chats, events, fcm_tokens, participants
from fcm import notify
from schemas import ChatMessageCreate, ChatMessageResponse
from security import display_name, get_current_user

router = APIRouter(prefix="/chat", tags=["chat"])


def _event_object_id(event_id: str) -> ObjectId:
    try:
        return ObjectId(event_id)
    except (InvalidId, TypeError):
        raise HTTPException(status_code=404, detail="Event not found") from None


def _iso(value) -> str:
    if isinstance(value, datetime):
        if value.tzinfo is None:
            value = value.replace(tzinfo=UTC)
        return value.isoformat()
    return str(value or "")


def serialize_message(message: dict) -> dict:
    return {
        "event_id": message.get("event_id", ""),
        "sender_email": message.get("sender_email", ""),
        "sender_name": message.get("sender_name", ""),
        "content": message.get("content", ""),
        "timestamp": _iso(message.get("timestamp")),
    }


async def _ensure_event(event_id: str) -> dict:
    event = await events.find_one({"_id": _event_object_id(event_id)})
    if event is None:
        raise HTTPException(status_code=404, detail="Event not found")
    return event


async def _add_participant(event_id: str, user: dict) -> None:
    await participants.update_one(
        {"event_id": event_id, "email": user["email"]},
        {
            "$set": {"name": display_name(user)},
            "$setOnInsert": {"joined_at": datetime.now(UTC)},
        },
        upsert=True,
    )


async def _participant_tokens(event_id: str, exclude_email: str) -> list[str]:
    emails = [doc["email"] async for doc in participants.find({"event_id": event_id}, {"email": 1})]
    emails = [email for email in emails if email != exclude_email]
    if not emails:
        return []
    return [doc["token"] async for doc in fcm_tokens.find({"email": {"$in": emails}}, {"token": 1})]


@router.get("/{event_id}", response_model=list[ChatMessageResponse])
async def get_chats(
    event_id: str,
    current_user: dict = Depends(get_current_user),
    limit: int = Query(200, ge=1, le=500),
) -> list[dict]:
    await _ensure_event(event_id)
    # 讀取歷史記錄即視為加入聊天室
    await _add_participant(event_id, current_user)

    cursor = chats.find({"event_id": event_id}).sort("timestamp", -1).limit(limit)
    latest_first = [message async for message in cursor]
    latest_first.reverse()
    return [serialize_message(message) for message in latest_first]


@router.post("", response_model=ChatMessageResponse, status_code=status.HTTP_201_CREATED)
async def send_message(
    payload: ChatMessageCreate,
    current_user: dict = Depends(get_current_user),
) -> dict:
    await _ensure_event(payload.event_id)
    await _add_participant(payload.event_id, current_user)

    message = {
        "event_id": payload.event_id,
        "sender_email": current_user["email"],
        "sender_name": display_name(current_user),
        "content": payload.content,
        "timestamp": datetime.now(UTC),
    }
    await chats.insert_one(message)

    serialized = serialize_message(message)
    tokens = await _participant_tokens(payload.event_id, current_user["email"])
    await notify(tokens, "chat_message", serialized)

    return serialized
