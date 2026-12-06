package com.crazyapps.mikhuy.model

/** Continent ids of the API contract (docs/api/README.md). Antarctica has no recipes and no id. */
enum class ContinentId(val id: String) {
    Africa("africa"),
    Asia("asia"),
    Europe("europe"),
    NorthAmerica("north-america"),
    Oceania("oceania"),
    SouthAmerica("south-america"),
    ;

    companion object {
        /** Null for an id this app version does not know. */
        fun fromId(id: String): ContinentId? = entries.firstOrNull { it.id == id }
    }
}
