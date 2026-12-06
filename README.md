This is a Kotlin Multiplatform project targeting Android, iOS.

* [/iosApp](./iosApp/iosApp) contains an iOS application. Even if you’re sharing your UI with Compose Multiplatform,
  you need this entry point for your iOS app. This is also where you should add SwiftUI code for your project.

* [/shared](./shared/src) is for code that will be shared across your Compose Multiplatform applications.
  It contains several subfolders:
  - [commonMain](./shared/src/commonMain/kotlin) is for code that’s common for all targets.
  - Other folders are for Kotlin code that will be compiled for only the platform indicated in the folder name.
    For example, if you want to use Apple’s CoreCrypto for the iOS part of your Kotlin app,
    the [iosMain](./shared/src/iosMain/kotlin) folder would be the right place for such calls.
    Similarly, if you want to edit the Desktop (JVM) specific part, the [jvmMain](./shared/src/jvmMain/kotlin)
    folder is the appropriate location.

### Running the apps

Use the run configurations provided by the run widget in your IDE's toolbar. You can also use these commands and options:

- Android app: `./gradlew :androidApp:assembleDebug`
- iOS app: open the [/iosApp](./iosApp) directory in Xcode and run it from there.

### Running tests

Use the run button in your IDE's editor gutter, or run tests using Gradle tasks:

- Android tests: `./gradlew :shared:testAndroidHostTest`
- iOS tests: `./gradlew :shared:iosSimulatorArm64Test`

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)…
### World map data

The map is Natural Earth 1:110m Admin 0 countries (public domain, https://www.naturalearthdata.com),
projected and simplified by `tools/map/build-world-map.mjs` into
`shared/src/commonMain/composeResources/files/world_110m.txt`. To regenerate it:

```
node tools/map/build-world-map.mjs path/to/ne_110m_admin_0_countries.geojson
```

### Fonts

Fredoka and Nunito (SIL Open Font License, see `licenses/`) are bundled in
`shared/src/commonMain/composeResources/font`.

### Player data: local or remote

Player data (home, settings, passport, scores) comes from one repository per endpoint of `docs/api`
(see `docs/architecture.md`). By default the app reads the sample JSON in
`shared/src/commonMain/composeResources/files/api`. To use a backend instead:

- Android: in `local.properties` (not committed), set `mikhuy.dataMode=remote` and
  `mikhuy.apiBaseUrl=https://…/v1`, then rebuild.
- iOS: add the `Info.plist` keys `MikhuyDataMode` (`remote`) and `MikhuyApiBaseUrl`.

Remote mode without a base URL falls back to the local samples. The example files in `docs/api` are the
contract's golden files: `ContractTest` parses them (embedded at build time by `:shared:generateContractFixtures`).
