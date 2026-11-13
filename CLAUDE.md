# Mikhuy

A mobile game for Android and iOS: players conquer countries on a world map by cooking typical dishes (5 per country), photographing them with the in-app camera, and getting an AI score and badges.

- Product spec: docs/mvp-spec.md (read it before planning or building a feature).
- UI design: docs/design/README.md (palette, fonts, map states, interactions) and one HTML mockup per screen in docs/design/*.dc.html. Match them closely.
- Design status: docs/design/STATUS.md. Implement rows that are not "Implemented", then update the row and the date.
- Stack: Kotlin Multiplatform with Compose Multiplatform shared UI in `shared/`. Native code only where a platform needs it, such as the camera.
- Landscape only, dark theme only.
- Team: Ruben develops on Windows (Android); an iOS developer builds and tests iOS on a Mac.
- Rules from the spec: AI scoring runs on the backend, never in the app; recipe content lives in the backend (local sample data until the backend exists).
- Open decisions are listed in the spec and in docs/design/README.md: never guess them, leave a stub and say so.
- Work in small, testable steps; write tests for game rules in the shared module; build the Android app after each step.
