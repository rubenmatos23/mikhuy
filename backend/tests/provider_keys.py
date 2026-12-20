"""Sign provider tokens like Google and Apple do, with our own keys instead of theirs."""

import hashlib
import time
from datetime import UTC, datetime, timedelta

import jwt
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.x509.oid import NameOID

KEY = rsa.generate_private_key(public_exponent=65537, key_size=2048)
OTHER_KEY = rsa.generate_private_key(public_exponent=65537, key_size=2048)
RAW_NONCE = "raw-nonce"


def google_certificates():
    name = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "test")])
    now = datetime.now(UTC)
    certificate = (
        x509.CertificateBuilder()
        .subject_name(name)
        .issuer_name(name)
        .public_key(KEY.public_key())
        .serial_number(1)
        .not_valid_before(now - timedelta(days=1))
        .not_valid_after(now + timedelta(days=1))
        .sign(KEY, hashes.SHA256())
    )
    return {"test-key": certificate.public_bytes(serialization.Encoding.PEM).decode()}


def apple_key_set():
    jwk = jwt.algorithms.RSAAlgorithm.to_jwk(KEY.public_key(), as_dict=True)
    return {"keys": [{**jwk, "kid": "test-key", "use": "sig", "alg": "RS256"}]}


def google_token(key=KEY, **claims):
    return _sign(
        key,
        {
            "iss": "https://accounts.google.com",
            "aud": "google-web",
            "sub": "google-1",
            "email": "ana@example.com",
            "name": "Ana Quispe",
            "picture": "https://example.com/ana.jpg",
            **claims,
        },
    )


def apple_token(key=KEY, **claims):
    return _sign(
        key,
        {
            "iss": "https://appleid.apple.com",
            "aud": "com.crazyapps.mikhuy",
            "sub": "apple-1",
            "email": "ana@privaterelay.appleid.com",
            "nonce": hashlib.sha256(RAW_NONCE.encode()).hexdigest(),
            **claims,
        },
    )


def _sign(key, claims):
    now = int(time.time())
    claims = {"iat": now, "exp": now + 600, **claims}
    return jwt.encode(claims, key, algorithm="RS256", headers={"kid": "test-key"})
