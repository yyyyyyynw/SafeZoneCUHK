"""FastAPI 進入點。

啟動方式（在 backend/ 目錄下）：
    uvicorn main:app --reload --host 0.0.0.0 --port 8000
"""

import logging
import os
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from fastapi.staticfiles import StaticFiles

import config
from database import client, ensure_indexes, migrate_legacy_documents
from fcm import init_fcm
from routers import auth, chat, events, notifications, profile

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s %(levelname)s %(name)s: %(message)s",
)
logger = logging.getLogger(__name__)


@asynccontextmanager
async def lifespan(app: FastAPI):
    await ensure_indexes()
    try:
        await migrate_legacy_documents()
    except Exception:  # pragma: no cover - 舊資料格式不影響新功能
        logger.exception("舊資料遷移失敗，已略過")
    init_fcm()
    yield
    client.close()


app = FastAPI(
    title="SafeZone CUHK API",
    version="1.1.0",
    lifespan=lifespan,
)

# allow_origins=["*"] 與 allow_credentials=True 是無效組合（瀏覽器會拒絕），
# 因此只有在設定明確來源時才開啟 credentials。
_allow_any_origin = "*" in config.CORS_ORIGINS
app.add_middleware(
    CORSMiddleware,
    allow_origins=config.CORS_ORIGINS,
    allow_credentials=not _allow_any_origin,
    allow_methods=["*"],
    allow_headers=["*"],
)

app.include_router(auth.router)
app.include_router(profile.router)
app.include_router(events.router)
app.include_router(chat.router)
app.include_router(notifications.router)

os.makedirs(config.UPLOAD_DIR, exist_ok=True)
app.mount("/static", StaticFiles(directory=config.STATIC_DIR), name="static")


@app.get("/health", tags=["meta"])
async def health() -> dict:
    return {"status": "ok"}


if __name__ == "__main__":
    import uvicorn

    uvicorn.run("main:app", host="0.0.0.0", port=8000)
