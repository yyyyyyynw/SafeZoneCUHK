import os

from dotenv import load_dotenv
from pymongo import MongoClient

load_dotenv()

MONGO_URI = os.getenv("MONGO_URI")

if not MONGO_URI:
    raise RuntimeError("MONGO_URI 必須透過環境變數設定，請參考 backend/.env.example")

client = MongoClient(MONGO_URI)
db = client.safezone_db

user_collection = db["users"]
event_collection = db["events"]
chat_collection = db["chats"]
