# main.py

from fastapi import FastAPI, HTTPException, Depends, status, Body, UploadFile, File
from fastapi.security import OAuth2PasswordBearer
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel
from typing import Optional, List
from motor.motor_asyncio import AsyncIOMotorClient
from passlib.context import CryptContext
from jose import JWTError, jwt
from datetime import datetime, timedelta
import os
import shutil
from google.oauth2 import id_token
from google.auth.transport import requests
from bson import ObjectId 
from dotenv import load_dotenv

# 從 backend/.env 讀取機密設定（請參考 backend/.env.example）
load_dotenv()

SECRET_KEY = os.getenv("SECRET_KEY")
ALGORITHM = "HS256"
ACCESS_TOKEN_EXPIRE_MINUTES = 3000
GOOGLE_CLIENT_ID = os.getenv("GOOGLE_CLIENT_ID", "")
MONGO_URI = os.getenv("MONGO_URI")

if not SECRET_KEY or not MONGO_URI:
    raise RuntimeError(
        "SECRET_KEY 與 MONGO_URI 必須透過環境變數設定，請複製 backend/.env.example 為 backend/.env 並填入內容。"
    )

app = FastAPI()

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

client = AsyncIOMotorClient(MONGO_URI)
db = client.safezone_db
users_collection = db.users
events_collection = db.events 
chats_collection = db.chats   

pwd_context = CryptContext(schemes=["bcrypt"], deprecated="auto")
oauth2_scheme = OAuth2PasswordBearer(tokenUrl="login")

def verify_password(plain_password, hashed_password):
    return pwd_context.verify(plain_password, hashed_password)

def get_password_hash(password):
    return pwd_context.hash(password)

def create_access_token(data: dict):
    to_encode = data.copy()
    expire = datetime.utcnow() + timedelta(minutes=ACCESS_TOKEN_EXPIRE_MINUTES)
    to_encode.update({"exp": expire})
    return jwt.encode(to_encode, SECRET_KEY, algorithm=ALGORITHM)

async def get_current_user(token: str = Depends(oauth2_scheme)):
    credentials_exception = HTTPException(
        status_code=status.HTTP_401_UNAUTHORIZED,
        detail="Could not validate credentials",
        headers={"WWW-Authenticate": "Bearer"},
    )
    try:
        payload = jwt.decode(token, SECRET_KEY, algorithms=[ALGORITHM])
        email: str = payload.get("sub")
        if email is None:
            raise credentials_exception
    except JWTError:
        raise credentials_exception
    
    user = await users_collection.find_one({"email": email})
    if user is None:
        raise credentials_exception
    return user

# --- Pydantic 模型 ---
class UserRegister(BaseModel):
    email: str
    password: str
    name: str

class UserLogin(BaseModel):
    email: str
    password: str

class GoogleLoginRequest(BaseModel):
    idToken: str

class UserUpdate(BaseModel):
    name: str
    avatar_url: Optional[str] = None

class Token(BaseModel):
    token: str
    message: str
    name: str
    email: str
    avatar_url: Optional[str] = None

class UserProfileResponse(BaseModel):
    name: str
    email: str
    avatar_url: Optional[str] = None

# --- 新增：地圖事件模型 ---
class EventCreate(BaseModel):
    title: str
    description: str
    type: str
    latitude: float
    longitude: float
    created_by: str

class EventResponse(BaseModel):
    id: str
    title: str
    description: str
    type: str
    latitude: float
    longitude: float
    created_by: str
    created_at: str

# --- 新增：聊天模型 ---
class ChatMessageModel(BaseModel):
    event_id: str
    sender_email: str
    sender_name: str
    content: str
    timestamp: Optional[str] = None

# --- API 路由 ---

@app.post("/register", response_model=Token)
async def register(user: UserRegister):
    # 1. 檢查郵箱是否已存在
    existing_user = await users_collection.find_one({"email": user.email})
    if existing_user:
        raise HTTPException(status_code=400, detail="Email already registered")
    
    # 2. 創建新用戶
    hashed_password = get_password_hash(user.password)
    new_user = {
        "email": user.email,
        "password": hashed_password,
        "name": user.name,
        "avatar_url": None,
        "auth_provider": "local",
        "created_at": datetime.utcnow()
    }
    await users_collection.insert_one(new_user)
    
    # 3. 自動登錄返回 Token
    access_token = create_access_token(data={"sub": user.email})
    return {
        "token": access_token, 
        "message": "Registration successful",
        "name": user.name,
        "email": user.email,
        "avatar_url": None
    }

@app.post("/login", response_model=Token)
async def login(user: UserLogin):
    db_user = await users_collection.find_one({"email": user.email})
    if not db_user:
        raise HTTPException(status_code=401, detail="Invalid email or password")
    
    # 如果是用戶是 Google 註冊的，可能沒有密碼，需要處理
    if db_user.get("auth_provider") == "google" and not db_user.get("password"):
         raise HTTPException(status_code=400, detail="Please login with Google")

    if not verify_password(user.password, db_user["password"]):
        raise HTTPException(status_code=401, detail="Invalid email or password")
    
    access_token = create_access_token(data={"sub": user.email})
    return {
        "token": access_token, 
        "message": "Login successful",
        "name": db_user.get("name"),
        "email": db_user.get("email"),
        "avatar_url": db_user.get("avatar_url")
    }

# --- Google Login ---
@app.post("/google-login", response_model=Token)
async def google_login(request: GoogleLoginRequest):
    try:
        try:
            id_info = id_token.verify_oauth2_token(request.idToken, requests.Request(), GOOGLE_CLIENT_ID)
        except ValueError:
            raise HTTPException(status_code=401, detail="Invalid Google Token")

        email = id_info['email']
        name = id_info.get('name', 'Google User')
        google_avatar = id_info.get('picture')

        db_user = await users_collection.find_one({"email": email})

        if db_user:
            print(f"User {email} found, logging in...")
        else:
            print(f"User {email} not found, creating new profile...")
            new_user = {
                "email": email,
                "password": "", 
                "name": name,
                "avatar_url": google_avatar,
                "auth_provider": "google",
                "created_at": datetime.utcnow()
            }
            await users_collection.insert_one(new_user)
            db_user = new_user

        access_token = create_access_token(data={"sub": email})
        
        return {
            "token": access_token,
            "message": "Google Login successful",
            "name": db_user.get("name"),
            "email": db_user.get("email"),
            "avatar_url": db_user.get("avatar_url")
        }

    except Exception as e:
        print(f"Google Login Error: {str(e)}")
        raise HTTPException(status_code=400, detail=f"Google Login Failed: {str(e)}")

# --- Profile 相關接口 ---

@app.get("/profile", response_model=UserProfileResponse)
async def read_profile(current_user: dict = Depends(get_current_user)):
    return {
        "name": current_user.get("name"),
        "email": current_user.get("email"),
        "avatar_url": current_user.get("avatar_url")
    }

@app.put("/profile/{email}", response_model=UserProfileResponse)
async def update_profile(email: str, update_data: UserUpdate, current_user: dict = Depends(get_current_user)):
    if current_user["email"] != email:
        raise HTTPException(status_code=403, detail="Not authorized")

    update_fields = {"name": update_data.name}
    if update_data.avatar_url is not None:
        update_fields["avatar_url"] = update_data.avatar_url

    result = await users_collection.update_one(
        {"email": email},
        {"$set": update_fields}
    )

    if result.matched_count == 0:
        raise HTTPException(status_code=404, detail="User not found")

    updated_user = await users_collection.find_one({"email": email})
    return {
        "name": updated_user.get("name"),
        "email": updated_user.get("email"),
        "avatar_url": updated_user.get("avatar_url")
    }

@app.post("/profile/avatar")
async def upload_avatar(avatar: UploadFile = File(...)):
    upload_dir = "static/avatars"
    os.makedirs(upload_dir, exist_ok=True)
    
    file_location = f"{upload_dir}/{avatar.filename}"
    with open(file_location, "wb") as buffer:
        shutil.copyfileobj(avatar.file, buffer)
    
    return {"avatar_url": f"http://10.0.2.2:8000/{file_location}"}

# --- 新增：地圖事件 API (解決 404 錯誤) ---

@app.get("/events", response_model=List[EventResponse])
async def get_events():
    events = []
    async for event in events_collection.find():
        events.append({
            "id": str(event["_id"]), # 將 ObjectId 轉為 String
            "title": event["title"],
            "description": event["description"],
            "type": event["type"],
            "latitude": event["latitude"],
            "longitude": event["longitude"],
            "created_by": event.get("created_by", "Anonymous"),
            "created_at": event.get("created_at", "")
        })
    return events

@app.post("/events")
async def create_event(event: EventCreate):
    new_event = event.dict()
    new_event["created_at"] = datetime.utcnow().isoformat()
    result = await events_collection.insert_one(new_event)
    return {"id": str(result.inserted_id), "message": "Event created"}

# --- 新增：聊天 API ---

@app.get("/chat/{event_id}", response_model=List[ChatMessageModel])
async def get_chats(event_id: str):
    chats = []
    async for chat in chats_collection.find({"event_id": event_id}):
        chats.append(chat)
    return chats

@app.post("/chat")
async def send_message(message: ChatMessageModel):
    new_message = message.dict()
    new_message["timestamp"] = datetime.utcnow().isoformat()
    await chats_collection.insert_one(new_message)
    return {"message": "Message sent"}

# 掛載靜態文件目錄
from fastapi.staticfiles import StaticFiles
if os.path.exists("static"):
    app.mount("/static", StaticFiles(directory="static"), name="static")

if __name__ == "__main__":
    import uvicorn
    uvicorn.run(app, host="0.0.0.0", port=8000)