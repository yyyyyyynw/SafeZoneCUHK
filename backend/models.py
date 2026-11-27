from pydantic import BaseModel
from typing import Optional, List

class UserLogin(BaseModel):
    email: str
    password: str

class UserRegister(BaseModel):
    email: str
    password: str
    name: str

class GoogleLogin(BaseModel):
    token: str  # Google ID Token

class EventCreate(BaseModel):
    title: str
    description: str
    type: str       # e.g., "LostFound", "Danger", "Help"
    latitude: float
    longitude: float
    creator_email: str

class MessageCreate(BaseModel):
    event_id: str
    sender_email: str
    sender_name: str
    content: str