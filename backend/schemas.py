"""API 的 Pydantic 模型（請求與回應）。"""

from pydantic import BaseModel, EmailStr, Field, field_validator

from config import EVENT_TYPES

_MAX_PASSWORD_BYTES = 72
_TYPE_BY_LOWER = {event_type.lower(): event_type for event_type in EVENT_TYPES}


def _clean_text(value: str) -> str:
    return value.strip()


class UserRegister(BaseModel):
    email: EmailStr
    password: str = Field(min_length=8, max_length=72)
    name: str = Field(min_length=1, max_length=80)

    @field_validator("email")
    @classmethod
    def normalize_email(cls, value: str) -> str:
        return value.strip().lower()

    @field_validator("password")
    @classmethod
    def check_password_bytes(cls, value: str) -> str:
        if len(value.encode("utf-8")) > _MAX_PASSWORD_BYTES:
            raise ValueError("password 太長（最多 72 bytes）")
        return value

    @field_validator("name")
    @classmethod
    def normalize_name(cls, value: str) -> str:
        cleaned = _clean_text(value)
        if not cleaned:
            raise ValueError("name 不可為空白")
        return cleaned


class UserLogin(BaseModel):
    email: EmailStr
    password: str = Field(min_length=1, max_length=72)

    @field_validator("email")
    @classmethod
    def normalize_email(cls, value: str) -> str:
        return value.strip().lower()


class GoogleLoginRequest(BaseModel):
    idToken: str = Field(min_length=1, max_length=8192)


class UserUpdate(BaseModel):
    name: str = Field(min_length=1, max_length=80)
    avatar_url: str | None = Field(default=None, max_length=500)

    @field_validator("name")
    @classmethod
    def normalize_name(cls, value: str) -> str:
        cleaned = _clean_text(value)
        if not cleaned:
            raise ValueError("name 不可為空白")
        return cleaned


class Token(BaseModel):
    token: str
    message: str
    name: str
    email: str
    avatar_url: str | None = None


class UserProfileResponse(BaseModel):
    name: str
    email: str
    avatar_url: str | None = None


class UploadResponse(BaseModel):
    avatar_url: str


class EventCreate(BaseModel):
    """建立事件。created_by 由伺服器從 JWT 取得，client 不需要（也不能）傳。"""

    title: str = Field(min_length=1, max_length=120)
    description: str = Field(default="", max_length=2000)
    type: str
    latitude: float = Field(ge=-90, le=90)
    longitude: float = Field(ge=-180, le=180)

    @field_validator("title")
    @classmethod
    def normalize_title(cls, value: str) -> str:
        cleaned = _clean_text(value)
        if not cleaned:
            raise ValueError("title 不可為空白")
        return cleaned

    @field_validator("description")
    @classmethod
    def normalize_description(cls, value: str) -> str:
        return _clean_text(value)

    @field_validator("type")
    @classmethod
    def normalize_type(cls, value: str) -> str:
        key = _clean_text(value).lower()
        if key not in _TYPE_BY_LOWER:
            raise ValueError(f"type 必須是 {', '.join(EVENT_TYPES)} 之一")
        return _TYPE_BY_LOWER[key]


class EventResponse(BaseModel):
    id: str
    title: str
    description: str
    type: str
    latitude: float
    longitude: float
    created_by: str
    created_at: str


class ChatMessageCreate(BaseModel):
    event_id: str = Field(min_length=1, max_length=64)
    content: str = Field(min_length=1, max_length=2000)

    @field_validator("content")
    @classmethod
    def normalize_content(cls, value: str) -> str:
        cleaned = _clean_text(value)
        if not cleaned:
            raise ValueError("content 不可為空白")
        return cleaned


class ChatMessageResponse(BaseModel):
    event_id: str
    sender_email: str
    sender_name: str
    content: str
    timestamp: str


class FcmTokenRequest(BaseModel):
    fcm_token: str = Field(min_length=10, max_length=4096)
