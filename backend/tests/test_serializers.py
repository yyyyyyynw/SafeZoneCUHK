from datetime import UTC, datetime

from bson import ObjectId

from routers.chat import serialize_message
from routers.events import serialize_event


def _event(**overrides):
    payload = {
        "_id": ObjectId(),
        "title": "Slippery floor",
        "description": "Near the library",
        "type": "Danger",
        "latitude": 22.4136,
        "longitude": 114.2102,
        "created_by": "Student",
        "created_at": datetime(2026, 1, 2, 3, 4, 5, tzinfo=UTC),
    }
    payload.update(overrides)
    return payload


def test_serialize_event_uses_string_id() -> None:
    serialized = serialize_event(_event())
    assert isinstance(serialized["id"], str)
    assert serialized["id"] != ""
    assert serialized["created_at"] == "2026-01-02T03:04:05+00:00"


def test_serialize_event_accepts_legacy_string_timestamp() -> None:
    # 舊版資料庫存的是無時區 ISO 字串
    serialized = serialize_event(_event(created_at="2025-12-31T23:59:00"))
    assert serialized["created_at"] == "2025-12-31T23:59:00"


def test_serialize_event_fills_missing_fields() -> None:
    serialized = serialize_event({"_id": ObjectId(), "title": "Only a title"})
    assert serialized["description"] == ""
    assert serialized["type"] == "Other"
    assert serialized["created_by"] == "Anonymous"
    assert serialized["created_at"] == ""


def test_serialize_message_normalizes_naive_datetime() -> None:
    serialized = serialize_message(
        {
            "event_id": "abc",
            "sender_email": "a@b.com",
            "sender_name": "A",
            "content": "hello",
            "timestamp": datetime(2026, 1, 2, 3, 4, 5),
        }
    )
    # 由 Mongo 讀出的 naive datetime 代表 UTC
    assert serialized["timestamp"] == "2026-01-02T03:04:05+00:00"


def test_serialize_message_accepts_legacy_string_timestamp() -> None:
    serialized = serialize_message(
        {
            "event_id": "abc",
            "sender_email": "a@b.com",
            "sender_name": "A",
            "content": "hello",
            "timestamp": "2025-12-31T23:59:00",
        }
    )
    assert serialized["timestamp"] == "2025-12-31T23:59:00"
