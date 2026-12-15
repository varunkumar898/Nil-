# Release & Signing Instructions

1. Generate a signing keystore once (never commit `release.jks`):
   ```powershell
   keytool -genkeypair -v -keystore release.jks -alias tvbrowser -keyalg RSA -keysize 4096 -validity 10000
   ```
2. Base64-encode it for GitHub Actions:
   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("release.jks"))
   ```
3. Add these GitHub repository secrets:
   - `KEYSTORE_BASE64`
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS` (`tvbrowser`)
   - `KEY_PASSWORD`
4. Push a version tag (e.g. `git tag v1.0.0 && git push origin v1.0.0`) to trigger `.github/workflows/release.yml` and attach the signed APK to a GitHub Release.
