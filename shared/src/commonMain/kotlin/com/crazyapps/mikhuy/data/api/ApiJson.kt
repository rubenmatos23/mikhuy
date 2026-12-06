package com.crazyapps.mikhuy.data.api

import kotlinx.serialization.json.Json

/** JSON settings for every payload of docs/api (docs/architecture.md, section 1.3). */
val ApiJson: Json = Json {
    // The backend may add fields without breaking older app versions.
    ignoreUnknownKeys = true
    // Contract: missing optional values are null, not absent.
    explicitNulls = true
    // A null for a non-null field that has a default gives the default instead of failing.
    coerceInputValues = true
}

/** Like [ApiJson] but fails on fields the DTOs do not model. Used by the contract tests. */
val StrictApiJson: Json = Json(ApiJson) { ignoreUnknownKeys = false }
