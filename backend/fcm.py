"""Firebase Cloud Messaging 推送。

沒設定 FIREBASE_CREDENTIALS 時會自動停用（只記一筆 log），
其餘 API 仍可正常運作。
"""

import json
import logging
import os

from starlette.concurrency import run_in_threadpool

import config
from database import fcm_tokens

logger = logging.getLogger(__name__)

_messaging = None
# 這些錯誤代表 token 已失效，應該從資料庫刪除
_INVALID_MARKERS = (
    "not-registered",
    "invalid-registration-token",
    "invalid-argument",
)


def init_fcm() -> bool:
    """初始化 Firebase Admin SDK，回傳是否啟用。"""
    global _messaging

    if _messaging is not None:
        return True

    credentials_value = config.FIREBASE_CREDENTIALS.strip()
    if not credentials_value:
        logger.info("FCM 停用：未設定 FIREBASE_CREDENTIALS")
        return False

    try:
        import firebase_admin
        from firebase_admin import credentials, messaging

        if os.path.exists(credentials_value):
            cred = credentials.Certificate(credentials_value)
        elif credentials_value.startswith("{"):
            cred = credentials.Certificate(json.loads(credentials_value))
        else:
            cred = credentials.ApplicationDefault()

        if not firebase_admin._apps:  # noqa: SLF001 - 官方沒有公開的查詢方式
            firebase_admin.initialize_app(cred)

        _messaging = messaging
        logger.info("FCM 已啟用")
        return True
    except Exception:  # pragma: no cover - 取決於外部憑證
        logger.exception("FCM 初始化失敗，推送功能停用")
        return False


def is_enabled() -> bool:
    return _messaging is not None


async def push_payload(tokens: list[str], message_type: str, payload: dict) -> list[str]:
    """推播 data message，回傳應刪除的失效 token。"""
    if _messaging is None or not tokens:
        return []

    unique_tokens = list(dict.fromkeys(token for token in tokens if token))
    if not unique_tokens:
        return []

    data = {
        "type": message_type,
        "payload": json.dumps(payload, ensure_ascii=False, default=str),
    }

    invalid: list[str] = []
    for start in range(0, len(unique_tokens), 500):
        chunk = unique_tokens[start : start + 500]
        invalid.extend(await run_in_threadpool(_send_sync, chunk, data))
    return invalid


async def notify(tokens: list[str], message_type: str, payload: dict) -> None:
    """推播並自動清除失效的 token。"""
    invalid = await push_payload(tokens, message_type, payload)
    if invalid:
        await fcm_tokens.delete_many({"token": {"$in": invalid}})
        logger.info("已清除 %d 個失效的 FCM token", len(invalid))


def _send_sync(tokens: list[str], data: dict[str, str]) -> list[str]:
    message = _messaging.MulticastMessage(data=data, tokens=tokens)
    try:
        response = _messaging.send_each_for_multicast(message)
    except Exception:  # pragma: no cover - 網路或憑證問題
        logger.exception("FCM 推播失敗")
        return []

    invalid: list[str] = []
    for token, result in zip(tokens, response.responses, strict=False):
        if result.success:
            continue
        reason = str(result.exception or "").lower()
        if any(marker in reason for marker in _INVALID_MARKERS):
            invalid.append(token)
        else:
            logger.warning("FCM 推送失敗（保留 token）：%s", result.exception)
    return invalid
