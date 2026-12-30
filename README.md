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

### Firebase App Distribution (Android)

`.github/workflows/deployment.yml` builds the Android app and sends it to testers with fastlane
(`fastlane/Fastfile`, lane `deploy_firebase`). Start it from GitHub: **Actions → Deploy to Firebase → Run workflow**,
with a version name (e.g. `0.3.0`), the build type and optional release notes. The version code is the
workflow run number, so every build installs over the previous one.

- `debug` (default) keeps the debug tools, such as the score picker behind "Test score"; `release` does not.
- Both are signed with the same upload key from the secrets below. Local builds are unchanged: without
  `keystore.properties` they use the usual debug key. A phone with a local debug build must uninstall it before
  installing a tester build (different keys).
- The workflow runs the shared tests before building.

One-time setup in the repository settings (**Settings → Secrets and variables → Actions**):

| Name | Kind | Value |
| --- | --- | --- |
| `KEYSTORE_BASE64` | secret | The upload keystore, base64 (`base64 -w0 mikhuy-upload.jks`) |
| `KEYSTORE_PASSWORD` | secret | Keystore password |
| `KEY_ALIAS` | secret | Key alias |
| `KEY_PASSWORD` | secret | Key password |
| `FIREBASE_SERVICE_ACCOUNT` | secret | Service account JSON key, base64. The account needs the **Firebase App Distribution Admin** role |
| `FIREBASE_APP_ID` | secret | Firebase Android app id of `com.crazyapps.mikhuy` (Project settings → Your apps), e.g. `1:123…:android:abc…` |
| `FIREBASE_TESTER_GROUPS` | variable | Comma-separated tester group aliases from App Distribution → Testers & Groups |

Google sign-in needs the upload key registered too, or tester builds fail with `TYPE_NO_CREDENTIAL`
("No credentials available"). In the Google Cloud project of `mikhuy.googleWebClientId`, go to
**APIs & Services → Credentials → Create credentials → OAuth client ID**, type **Android**, package
`com.crazyapps.mikhuy`, and the upload key's SHA-1 from `keytool -list -v -keystore mikhuy-upload.jks -alias <alias>`
(or `keytool -printcert -jarfile <tester APK>`). Keep the debug key's client for local builds. A new keystore, or
Google Play's app signing key, needs its own Android client.

The app does not use any Firebase SDK, so no `google-services.json` is needed. Keystores, `keystore.properties`
and the service account file are git-ignored; keep the keystore safe, because builds signed with a new key do
not install over old ones.
