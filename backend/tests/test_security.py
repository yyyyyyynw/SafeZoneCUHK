from jose import jwt

import config
from security import create_access_token, hash_password, verify_password


def test_hash_is_not_plaintext() -> None:
    hashed = hash_password("supersecret")
    assert hashed != "supersecret"
    assert hashed.startswith("$2")


def test_verify_password_roundtrip() -> None:
    hashed = hash_password("supersecret")
    assert verify_password("supersecret", hashed) is True


def test_verify_password_rejects_wrong_password() -> None:
    hashed = hash_password("supersecret")
    assert verify_password("wrong-password", hashed) is False


def test_verify_password_handles_empty_hash() -> None:
    # Google 帳號的 password 欄位是空字串
    assert verify_password("anything", "") is False
    assert verify_password("anything", None) is False


def test_token_contains_subject_and_expiry() -> None:
    token = create_access_token("student@link.cuhk.edu.hk")
    payload = jwt.decode(token, config.SECRET_KEY, algorithms=[config.ALGORITHM])
    assert payload["sub"] == "student@link.cuhk.edu.hk"
    assert "exp" in payload
    assert "iat" in payload
