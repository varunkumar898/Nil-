# TV Browser

A minimal, secure, ad‑blocking web browser for Android TV.

## What is included
- Full Android Gradle project (`settings.gradle.kts`, `build.gradle.kts`).
- Kotlin source for the main activity, UI (Compose for TV), theming, and a simple Room entity for pinned sites.
- Basic dependency version catalog (`libs.versions.toml`‑style entries are in the top‑level `build.gradle.kts`).
- Hilt, Coroutines, Room, OkHttp, and Compose‑TV dependencies are pre‑declared.
- Stubbed UI that follows the colour, typography, spacing and focus specifications from the prompt.
- Placeholder icons and a simple `HomeViewModel` that exposes a `Flow<List<Pin>>`.
- Security‑hardening flags in the manifest and release build type.
- `README.md` (this file) and `DECISIONS.md` documenting the corner‑radius token conflict.

## Next steps
1. **Open the project** in Android Studio (or any IDE that supports Gradle). The project root is `c:\Users\varun\Desktop\Attes\TVBrowser`.
2. **Add the required font resources** (`epilogue` and `space_grotesk`) under `app/src/main/res/font/` and reference them in `Theme.kt` (the stub uses `R.font.epilogue` / `R.font.space_grotesk`).
3. **Provide icons / drawables** for the placeholder resources (`ic_launcher`, `ic_add`, etc.) or replace them with your own assets.
4. **Run the app** on an Android TV device or emulator (API 33+). The debug build is already configured for rapid iteration.
5. **Implement the remaining phases** (WebView, omnibar logic, ad‑blocking engine, profile handling, remote‑preset integration, security checklist, tests). The scaffold follows the Phase 1 foundation – you can now add the detailed logic without having to set up the project infrastructure.
6. **Run tests** (`./gradlew testDebugUnitTest` and `./gradlew connectedAndroidTest`). Add your unit/UI test suite as described in the spec.

Feel free to ask for any of the later phases, additional scaffolding, or help wiring up the WebView security hardening.
