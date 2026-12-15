# Security Architecture

- **WebView hardening**: `allowFileAccess = false`, `allowContentAccess = false`, `allowFileAccessFromFileURLs = false`, `allowUniversalAccessFromFileURLs = false`, `mixedContentMode = MIXED_CONTENT_NEVER_ALLOW`, Safe Browsing enabled, no `addJavascriptInterface`, third-party cookies blocked, `saveFormData = false`.
- **TLS**: `onReceivedSslError` cancels loading and shows an error screen (`handler.proceed()` is never called automatically).
- **Network**: `cleartextTrafficPermitted="false"` in `network_security_config.xml` (localhost/LAN debug exception only).
- **External app redirects**: Non-HTTP(S) schemes (`intent://`, `market://`, `tel:`, `javascript:`, `data:`, `file:`) are blocked/auto-closed automatically.
- **App hardening**: `android:allowBackup="false"`, `android:usesCleartextTraffic="false"`, R8 minification + resource shrinking + `Log.*` stripping in release builds.
