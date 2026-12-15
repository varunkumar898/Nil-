# Decisions log

## Corner radius token conflict
- DESIGN.md lists `cornerRadius = 0dp`.
- The screenshot (`screen.png`) clearly shows rounded cards (~16dp).
- Decision: Use **16dp** as the default radius (exposed as `ThemeTokens.CornerRadius`).
- Rationale: Visual truth from the mockup takes precedence; the spec asks to note the conflict.

## Dependency version strategy
- All libraries are pinned to exact versions in the version catalog (see `build.gradle.kts`).
- No dynamic version ranges; this satisfies the security requirement of exact version pinning.

## Ad‑block engine selection
- The spec prefers Brave's `adblock‑rust` via JNI if feasible.
- Decision: Stub a Kotlin matcher now; a future iteration can replace it with the Rust library.
- Rationale: JNI packaging for multiple ABIs adds complexity; a pure‑Kotlin matcher meets the minimum functional requirement and can be swapped later.

## Low-RAM Android TV optimization (< 1 GB)
- Decision: Optimize architecture and runtime memory for Android TV devices with less than 1 GB RAM (single WebView instance, lightweight in-memory caches, no heavy background services).

## Strict 5-button remote navigation
- Decision: Every screen, overlay, and browsing control must be fully operable using only 5 buttons (D-pad Up, Down, Left, Right, and Center/OK), without requiring extra color or menu keys.

## Aggressive redirect and third-party app auto-close
- Decision: Intercept and automatically block/close unintended third-party app launches (`intent://`, `market://`, external package redirects) and popup/redirect chains, including on ad-blocker-proof sites.
