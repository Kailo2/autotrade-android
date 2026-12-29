# AutoTrade Android

Standalone Android app for AutoTrade. The UI is bundled in the APK
(`app/src/main/assets/www/index.html`, built from the live `public/index.html`
by `tools/` during CI). All data stays on the live server `https://autotrade.site.je`.

- `MainActivity.kt` — WebView that loads the bundled UI, file chooser for car
  photos, back button, external links open in the browser.
- `ApiClient.kt` — native HTTPS client for `/api/*`. The host serves an
  InfinityFree AES challenge; the client solves it with `AES/CBC/NoPadding`,
  keeps the `__test` cookie and retries. No proxy, no browser.
- GitHub Actions (`.github/workflows/build-apk.yml`) fetches the UI, generates
  icons, builds the signed APK, uploads it as an artifact and attaches it to
  release `v1.0.0`.

Download: https://github.com/Kailo2/autotrade-android/releases/latest
