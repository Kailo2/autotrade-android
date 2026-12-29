# AutoTrade Android

Standalone Android app for AutoTrade. All data stays on the live server
`https://autotrade.site.je`.

- `LoginActivity.kt` — native first screen (no web page): AutoTrade logo,
  mobile number input, «دریافت کد تایید» button, OTP code step, and a signup
  form for numbers that have no dealer yet. Talks to the server directly with
  `ApiClient` (`POST /api/auth/otp/request`, `POST /api/auth/otp/verify`,
  `POST /api/auth/register`). A valid code for an approved dealer signs the
  user in; the session is saved in `SessionStore` (SharedPreferences). If a
  stored session is still valid the login screen is skipped.
- `MainActivity.kt` — WebView that loads the bundled app UI
  (`app/src/main/assets/www/index.html`, built from the live `index.html` by
  `tools/fetch-site.mjs` + `tools/prepare-assets.mjs`) and opens directly on
  `#/dashboard`. The injected script seeds the web session from the native
  store and calls `AutoTradeNative.logout()` on logout or a 401 response, which
  returns to `LoginActivity`.
- `ApiClient.kt` — native HTTPS client for `/api/*`. The host serves an
  InfinityFree AES challenge; the client solves it with `AES/CBC/NoPadding`,
  keeps the `__test` cookie and retries. No proxy, no browser.
- GitHub Actions (`.github/workflows/build-apk.yml`) fetches the UI and fonts,
  builds the signed APK, uploads it as an artifact and attaches it to the
  release (`v1.1.0` for this version).

Download: https://autotrade.site.je/download/AutoTrade.apk
