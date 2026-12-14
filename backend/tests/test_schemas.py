import pytest
from pydantic import ValidationError

from schemas import ChatMessageCreate, EventCreate, UserRegister


def _event(**overrides):
    payload = {
        "title": "Slippery floor",
        "description": "Near the library entrance",
        "type": "Danger",
        "latitude": 22.4136,
        "longitude": 114.2102,
    }
    payload.update(overrides)
    return payload


def test_event_type_is_normalized() -> None:
    event = EventCreate(**_event(type="  danger "))
    assert event.type == "Danger"


def test_event_rejects_unknown_type() -> None:
    with pytest.raises(ValidationError):
        EventCreate(**_event(type="Earthquake"))


def test_event_rejects_out_of_range_latitude() -> None:
    with pytest.raises(ValidationError):
        EventCreate(**_event(latitude=91))


def test_event_trims_text_fields() -> None:
    event = EventCreate(**_event(title="  Lost wallet  ", description="  black  "))
    assert event.title == "Lost wallet"
    assert event.description == "black"


def test_event_title_cannot_be_blank() -> None:
    with pytest.raises(ValidationError):
        EventCreate(**_event(title="   "))


def test_register_lowercases_email() -> None:
    user = UserRegister(
        email="Student@Link.CUHK.EDU.HK",
        password="longenough",
        name="Student",
    )
    assert user.email == "student@link.cuhk.edu.hk"


def test_register_rejects_short_password() -> None:
    with pytest.raises(ValidationError):
        UserRegister(email="a@b.com", password="short", name="A")


def test_register_rejects_multibyte_password_over_72_bytes() -> None:
    # 30 個中文字 = 90 bytes，字數雖然小於 72 但超過 bcrypt 上限
    with pytest.raises(ValidationError):
        UserRegister(email="a@b.com", password="密" * 30, name="A")


def test_chat_content_cannot_be_blank() -> None:
    with pytest.raises(ValidationError):
        ChatMessageCreate(event_id="abc", content="   ")
