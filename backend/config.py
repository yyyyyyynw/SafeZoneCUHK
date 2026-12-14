"""集中管理環境變數設定。

所有機密與可調參數都從 backend/.env（或真正的環境變數）讀取，
不要在程式碼裡硬編碼。參考 backend/.env.example。
"""

import os

from dotenv import load_dotenv

BASE_DIR = os.path.dirname(os.path.abspath(__file__))

# 不論從哪個目錄啟動 uvicorn，都讀 backend/.env
load_dotenv(os.path.join(BASE_DIR, ".env"))


def _int_env(name: str, default: int) -> int:
    try:
        return int(os.getenv(name, ""))
    except ValueError:
        return default


def _list_env(name: str, default: str = "") -> list[str]:
    raw = os.getenv(name, default)
    return [item.strip() for item in raw.split(",") if item.strip()]


SECRET_KEY = os.getenv("SECRET_KEY")
MONGO_URI = os.getenv("MONGO_URI")

if not SECRET_KEY or not MONGO_URI:
    raise RuntimeError(
        "SECRET_KEY 與 MONGO_URI 必須透過環境變數設定，"
        "請複製 backend/.env.example 為 backend/.env 並填入內容。"
    )

ALGORITHM = "HS256"

# 預設 7 天；可用 ACCESS_TOKEN_EXPIRE_MINUTES 覆寫
ACCESS_TOKEN_EXPIRE_MINUTES = _int_env("ACCESS_TOKEN_EXPIRE_MINUTES", 60 * 24 * 7)

GOOGLE_CLIENT_ID = os.getenv("GOOGLE_CLIENT_ID", "")

# 逗號分隔；生產環境請填實際前端網域，例如 https://app.example.com
CORS_ORIGINS = _list_env("CORS_ORIGINS", "*")

# 對外網址（例如 https://api.example.com）。留空時用請求本身的 base URL，
# 在模擬器上就會自動變成 http://10.0.2.2:8000，不再是硬編碼。
PUBLIC_BASE_URL = os.getenv("PUBLIC_BASE_URL", "").rstrip("/")

UPLOAD_DIR = os.path.join(BASE_DIR, "static", "avatars")
STATIC_DIR = os.path.join(BASE_DIR, "static")
MAX_AVATAR_BYTES = _int_env("MAX_AVATAR_BYTES", 5 * 1024 * 1024)
AVATAR_MAX_SIDE = _int_env("AVATAR_MAX_SIDE", 512)

# Firebase Admin SDK 的 service account JSON 路徑。
# 留空則停用推送（後端仍可正常運作，只是不會發通知）。
FIREBASE_CREDENTIALS = os.getenv("FIREBASE_CREDENTIALS", "")

EVENT_TYPES = ("Danger", "Maintenance", "Info", "Other")

# 地圖預設只顯示最近 N 天的事件
EVENT_DEFAULT_DAYS = _int_env("EVENT_DEFAULT_DAYS", 7)
