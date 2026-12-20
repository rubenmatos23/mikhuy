# Mikhuy — authentication and session (v4)

Part of the data contracts in `README.md`. Example response: `auth-session.json`.

Players sign in with Google or Apple. The provider's token is only used once, to prove who the player is; after that the app uses **our own tokens**:

| Token | Lifetime | Used for |
| --- | --- | --- |
| Access token (JWT) | 60 minutes | Sent on every API call: `Authorization: Bearer <accessToken>` |
| Refresh token | 30 days, renewed on every refresh | Getting a new access token without asking the player to sign in |

Because each refresh returns a new refresh token (rotation), an active player stays signed in. A player only has to sign in again after **30 days without using the app**, after signing out, or when the server revokes the session.

## `POST /auth/google` and `POST /auth/apple` — sign in

- Google request: `{ "idToken": "<Google ID token>" }` (from Credential Manager on Android, Google Sign-In on iOS).
- Apple request: `{ "identityToken": "<Apple identity token>", "nonce": "<raw nonce>", "fullName": { "givenName": "…", "familyName": "…" } }`. Apple sends the name only the first time a player signs in, so `fullName` is `null` afterwards. On Android, Sign in with Apple runs through Apple's web sign-in flow.
- Response `200`: `auth-session.json`. `isNewPlayer` is `true` the first time (the app can show onboarding later). `player` is enough to fill the profile until `GET /settings` loads.
- `401` with `{ "version": 1, "error": "provider_token_invalid" }` when the provider's token is invalid or expired: the login screen shows "Sign-in didn't work. Please try again."
- The server verifies the provider's token (signature, issuer, audience = our client ids, expiry, and the nonce for Apple), then finds or creates the player by provider and the provider's user id.

## `POST /auth/refresh` — new access token

- Request: `{ "refreshToken": "…" }`.
- Response `200`: same shape as `auth-session.json` (a new access token **and** a new refresh token; the old refresh token stops working).
- `401` with `{ "version": 1, "error": "session_expired" }` when the refresh token is expired or revoked.

## `POST /auth/logout` — sign out

- Request: `{ "refreshToken": "…" }`. Response `204`. The server revokes the refresh token; the app deletes both tokens.

## How the app handles tokens

1. **App start:** no stored refresh token → Login screen. A stored refresh token → straight to the world map (refresh in the background if the access token has expired). Requests need no network check first: a 401 is handled as below.
2. **Every API call** carries the access token (Ktor `Auth { bearer { … } }`, see `docs/architecture.md` 1.7).
3. **A call answers `401`:** the app calls `POST /auth/refresh` once (only one refresh at a time, other calls wait for it), then retries the original call with the new access token.
4. **Refresh answers `401`** (session expired): delete both tokens, clear the API cache, and open the **Login after session expired** screen. Data stored only on the device (cooking in progress, last continent, prep ticks) is kept. After signing in, go to the world map.
5. **Offline** is not "signed out": a network error never deletes tokens or opens the login screen.
6. **Storage:** tokens live only in secure storage (Android Keystore-backed storage, iOS Keychain), never in logs, the API cache or backups. The "Last used" provider is remembered in ordinary device storage.
7. **Sign out** (Settings → Account → Sign out): `POST /auth/logout`, delete tokens, clear the API cache, open the Login screen. Device-only data stays.

