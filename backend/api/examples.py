"""Examples shown in the API docs.

Equal to the files in docs/api, which are not part of the Docker image;
tests/contract/test_examples.py fails when they differ.
"""

HOME = {
    "version": 1,
    "player": {"xp": 95, "level": 2},
    "progress": {"conquered": 1, "total": 30},
    "countries": [
        {"code": "PER", "state": "conquered", "dishesCooked": 5, "dishesTotal": 5},
        {"code": "MEX", "state": "in_progress", "dishesCooked": 3, "dishesTotal": 5},
        {"code": "ITA", "state": "in_progress", "dishesCooked": 2, "dishesTotal": 5},
        {"code": "CZE", "state": "in_progress", "dishesCooked": 4, "dishesTotal": 5},
        {"code": "JPN", "state": "in_progress", "dishesCooked": 1, "dishesTotal": 5},
        {"code": "FRA", "state": "not_started", "dishesCooked": 0, "dishesTotal": 5},
    ],
}

SETTINGS = {
    "version": 1,
    "profile": {
        "id": "u_0001",
        "displayName": "[Player name]",
        "email": "[player@email.com]",
        "avatarUrl": None,
        "signInProvider": "google",
        "memberSince": "2026-11-09",
        "homeCountry": None,
    },
    "stats": {
        "level": 2,
        "xp": 95,
        "dishesCooked": 15,
        "averageScore": 80,
        "bestScore": 91,
        "countriesStarted": 5,
        "streakWeeks": 3,
    },
    "passport": {"conquered": 1, "total": 30, "dishesCooked": 15},
    "preferences": {
        "language": "en",
        "units": "metric",
        "defaultServings": 4,
        "diet": [],
        "cookingReminders": True,
    },
    "account": {"profileVisibility": "private", "plan": "free"},
}

PASSPORT = {
    "version": 1,
    "summary": {"conquered": 1, "total": 30, "dishesCooked": 15},
    "continents": [
        {
            "id": "south-america",
            "name": "South America",
            "conquered": 1,
            "total": 5,
            "dishesCooked": 5,
            "countries": [
                {
                    "code": "PER",
                    "name": "Peru",
                    "state": "conquered",
                    "dishesCooked": 5,
                    "dishesTotal": 5,
                }
            ],
        },
        {
            "id": "north-america",
            "name": "North America",
            "conquered": 0,
            "total": 4,
            "dishesCooked": 3,
            "countries": [
                {
                    "code": "MEX",
                    "name": "Mexico",
                    "state": "in_progress",
                    "dishesCooked": 3,
                    "dishesTotal": 5,
                }
            ],
        },
        {
            "id": "europe",
            "name": "Europe",
            "conquered": 0,
            "total": 8,
            "dishesCooked": 6,
            "countries": [
                {
                    "code": "CZE",
                    "name": "Czech Republic",
                    "state": "in_progress",
                    "dishesCooked": 4,
                    "dishesTotal": 5,
                },
                {
                    "code": "ITA",
                    "name": "Italy",
                    "state": "in_progress",
                    "dishesCooked": 2,
                    "dishesTotal": 5,
                },
                {
                    "code": "FRA",
                    "name": "France",
                    "state": "not_started",
                    "dishesCooked": 0,
                    "dishesTotal": 5,
                },
            ],
        },
        {
            "id": "asia",
            "name": "Asia",
            "conquered": 0,
            "total": 7,
            "dishesCooked": 1,
            "countries": [
                {
                    "code": "JPN",
                    "name": "Japan",
                    "state": "in_progress",
                    "dishesCooked": 1,
                    "dishesTotal": 5,
                }
            ],
        },
        {
            "id": "africa",
            "name": "Africa",
            "conquered": 0,
            "total": 4,
            "dishesCooked": 0,
            "countries": [],
        },
        {
            "id": "oceania",
            "name": "Oceania",
            "conquered": 0,
            "total": 2,
            "dishesCooked": 0,
            "countries": [],
        },
    ],
}

PASSPORT_COUNTRY = {
    "version": 1,
    "code": "ITA",
    "name": "Italy",
    "continent": "europe",
    "dishesCooked": 2,
    "dishesTotal": 5,
    "dishes": [
        {
            "dishId": "ita-carbonara",
            "name": "Spaghetti carbonara",
            "status": "cooked",
            "bestScore": 82,
            "photoUrl": None,
            "cookedAt": "2026-11-14",
        },
        {
            "dishId": "ita-tiramisu",
            "name": "Tiramisù",
            "status": "cooked",
            "bestScore": 76,
            "photoUrl": None,
            "cookedAt": "2026-11-22",
        },
        {
            "dishId": "ita-risotto-milanese",
            "name": "Risotto alla milanese",
            "status": "tried",
            "bestScore": 42,
            "photoUrl": None,
            "cookedAt": "2026-11-29",
        },
        {
            "dishId": "ita-pizza-margherita",
            "name": "Pizza margherita",
            "status": "not_cooked",
            "bestScore": None,
            "photoUrl": None,
            "cookedAt": None,
        },
        {
            "dishId": "ita-lasagne",
            "name": "Lasagne alla bolognese",
            "status": "not_cooked",
            "bestScore": None,
            "photoUrl": None,
            "cookedAt": None,
        },
    ],
}

ATTEMPT_RESULT = {
    "version": 1,
    "attemptId": "att_0042",
    "dishId": "mex-pozole-rojo",
    "score": 42,
    "counts": False,
    "breakdown": {"resemblance": 45, "presentation": 38, "doneness": 44},
    "compliment": "The broth has a lovely deep red colour.",
    "tip": "Show the whole bowl in daylight and add the toppings: they are part of the dish.",
    "photoUrl": None,
    "streakWeeks": 3,
    "manualReview": {
        "canRequest": False,
        "pending": {
            "reviewId": "rev_0007",
            "attemptId": "att_0031",
            "dishId": "per-ceviche",
            "dishName": "Ceviche",
            "requestedAt": "2026-12-03",
        },
    },
}

# Described in the API README; there is no example file.
REVIEW_REQUESTED = {"version": 1, "reviewId": "rev_0007", "status": "pending"}

AUTH_SESSION = {
    "version": 1,
    "accessToken": "eyJhbGciOiJIUzI1NiJ9.access.example",
    "accessTokenExpiresAt": "2026-12-21T19:30:00Z",
    "refreshToken": "eyJhbGciOiJIUzI1NiJ9.refresh.example",
    "refreshTokenExpiresAt": "2027-01-20T18:30:00Z",
    "isNewPlayer": False,
    "player": {
        "id": "u_0001",
        "displayName": "[Player name]",
        "avatarUrl": None,
        "signInProvider": "google",
    },
}

# Request bodies of docs/api/AUTH.md, which has no example files for them.
GOOGLE_SIGN_IN = {"idToken": "<Google ID token>"}
APPLE_SIGN_IN = {
    "identityToken": "<Apple identity token>",
    "nonce": "<raw nonce>",
    "fullName": {"givenName": "Ana", "familyName": "Quispe"},
}
REFRESH_TOKEN = {"refreshToken": AUTH_SESSION["refreshToken"]}
