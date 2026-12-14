"""MongoDB（Motor 非同步驅動）連線與集合。

只保留一份資料庫入口；舊的 database.py（同步 pymongo）已由本檔案取代。
"""

from datetime import UTC, datetime

from motor.motor_asyncio import AsyncIOMotorClient

import config

client = AsyncIOMotorClient(config.MONGO_URI, tz_aware=True)
db = client.safezone_db

users = db.users
events = db.events
chats = db.chats
participants = db.event_participants
fcm_tokens = db.fcm_tokens


async def ensure_indexes() -> None:
    """建立索引，避免資料量變大後全表掃描。"""
    await users.create_index("email", unique=True)
    await events.create_index("created_at")
    await events.create_index([("latitude", 1), ("longitude", 1)])
    await chats.create_index([("event_id", 1), ("timestamp", 1)])
    await participants.create_index([("event_id", 1), ("email", 1)], unique=True)
    await fcm_tokens.create_index("token", unique=True)
    await fcm_tokens.create_index("email")


async def migrate_legacy_documents() -> None:
    """把舊版以「字串」儲存的時間欄位轉成 datetime。

    舊版 main.py 用 datetime.utcnow().isoformat() 寫入 created_at / timestamp，
    這裡一次性轉換，讓新版的時間排序與過濾可以正常運作。
    """
    cutoff = datetime.now(UTC)

    async for event in events.find({"created_at": {"$type": "string"}}):
        parsed = _parse_iso(event.get("created_at"))
        if parsed is not None:
            await events.update_one(
                {"_id": event["_id"]},
                {"$set": {"created_at": parsed, "_migrated_at": cutoff}},
            )

    async for chat in chats.find({"timestamp": {"$type": "string"}}):
        parsed = _parse_iso(chat.get("timestamp"))
        if parsed is not None:
            await chats.update_one(
                {"_id": chat["_id"]},
                {"$set": {"timestamp": parsed, "_migrated_at": cutoff}},
            )


def _parse_iso(value: str) -> datetime | None:
    if not value:
        return None
    try:
        parsed = datetime.fromisoformat(value)
    except ValueError:
        return None
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=UTC)
    return parsed
