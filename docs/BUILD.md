# Build & release

## Local (Android host)

```bash
pnpm install
pnpm dev          # browser preview
pnpm check        # tsc + vite build + cargo check
pnpm test:rust
```

Tauri CLI-র Android-host binary নেই; `pnpm desktop:dev` বা `tauri android build` এখান থেকে চলে না।

## GitHub Actions

| Artifact | Job | Status |
|---|---|---|
| Static preview | `ci.yml` build + `deploy-pages.yml` / `deploy-vercel.yml` | P0 |
| Android APK (ARM64 debug) | `apk.yml` — **প্রতি push-এ**, artifact হিসেবে | সক্রিয় |
| Android APK (signed release) | `release.yml` (P7) | পরবর্তী |
| macOS dmg x64 (Intel) | `release.yml` (`macos-13`) | P7 |
| macOS dmg arm64 (Apple Silicon) | `release.yml` (`macos-14`) | P7 |

Signed/notarized build প্রথম রিলিজে নেই; artifacts unsigned হয় — এটা release notes-এ স্পষ্ট লেখা থাকবে।

## Secrets

`CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`, `VERCEL_TOKEN`, `VERCEL_ORG_ID`, `VERCEL_PROJECT_ID` — repo Actions secrets-এ যোগ করুন। Telegram API credentials CI-এ দেওয়া হয় না; শুধু local runtime-এ।
