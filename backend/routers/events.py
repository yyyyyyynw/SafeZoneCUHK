"""地圖事件 API。"""

from datetime import UTC, datetime, timedelta

from fastapi import APIRouter, Depends, Query, status

import config
from database import events, fcm_tokens
from fcm import notify
from schemas import EventCreate, EventResponse
from security import display_name, get_current_user

router = APIRouter(prefix="/events", tags=["events"])


def _iso(value) -> str:
    if isinstance(value, datetime):
        if value.tzinfo is None:
            value = value.replace(tzinfo=UTC)
        return value.isoformat()
    return str(value or "")


def serialize_event(event: dict) -> dict:
    return {
        "id": str(event["_id"]),
        "title": event.get("title", ""),
        "description": event.get("description", ""),
        "type": event.get("type", "Other"),
        "latitude": event.get("latitude", 0.0),
        "longitude": event.get("longitude", 0.0),
        "created_by": event.get("created_by", "Anonymous"),
        "created_at": _iso(event.get("created_at")),
    }


@router.get("", response_model=list[EventResponse])
async def list_events(
    current_user: dict = Depends(get_current_user),
    limit: int = Query(200, ge=1, le=500),
    days: int = Query(config.EVENT_DEFAULT_DAYS, ge=1, le=90),
    min_lat: float | None = Query(None, ge=-90, le=90),
    max_lat: float | None = Query(None, ge=-90, le=90),
    min_lng: float | None = Query(None, ge=-180, le=180),
    max_lng: float | None = Query(None, ge=-180, le=180),
) -> list[dict]:
    query: dict = {
        "created_at": {
            "$gte": datetime.now(UTC) - timedelta(days=days),
        }
    }

    if min_lat is not None and max_lat is not None:
        query["latitude"] = {"$gte": min_lat, "$lte": max_lat}
    if min_lng is not None and max_lng is not None:
        query["longitude"] = {"$gte": min_lng, "$lte": max_lng}

    cursor = events.find(query).sort("created_at", -1).limit(limit)
    return [serialize_event(event) async for event in cursor]


@router.post("", response_model=EventResponse, status_code=status.HTTP_201_CREATED)
async def create_event(
    payload: EventCreate,
    current_user: dict = Depends(get_current_user),
) -> dict:
    event = payload.model_dump()
    event.update(
        {
            "created_by": display_name(current_user),
            "created_by_email": current_user["email"],
            "created_at": datetime.now(UTC),
        }
    )

    result = await events.insert_one(event)
    event["_id"] = result.inserted_id
    serialized = serialize_event(event)

    tokens = [
        doc["token"]
        async for doc in fcm_tokens.find(
            {"email": {"$ne": current_user["email"]}},
            {"token": 1},
        )
    ]
    await notify(tokens, "new_event", serialized)

    return serialized
