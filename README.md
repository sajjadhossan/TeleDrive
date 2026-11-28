# TeleDrive

টেলিগ্রাম-ব্যাকড ব্যক্তিগত ক্লাউড ড্রাইভ — **Android APK, macOS (Intel + Apple Silicon) এবং Vercel-এর ওয়েব প্রিভিউ**-র জন্য এক কোডবেস।

> **Status: P0 complete (CI green).** কোনো ফিচারকে “done” বলা হবে না যদি না সেটি আসলে বানানো ও টেস্ট করা হয়। টেলিগ্রাম API ক্রেডেনশিয়াল না পাওয়া পর্যন্ত real login/storage **unverified** থাকবে; নতুন রেপোতে deploy secrets না থাকায় preview deploy এখনো skip হচ্ছে।

## Stack

| Layer | Choice | Reason |
|---|---|---|
| UI | React 19 + TypeScript + Vite | একই UI native webview ও Vercel প্রিভিউতে চলে |
| Shell | Tauri 2 | Android APK + macOS dmg (x64/arm64) |
| Core | Rust | MTProto, SQLite, AES-256-GCM, media/image workers |
| DB | SQLite (bundled), WAL | লোকাল metadata; Telegram শুধু blob store |
| Web | Vercel static preview | demo data + Telegram Login Widget; real file ops native-এ |
| Review | Cloudflare Pages | নতুন URL/কাস্টম ডোমেইন; প্রতি পুশে commit/phase |

## Quick start

```bash
pnpm install
pnpm dev            # browser preview (http://localhost:1420)
pnpm check          # frontend typecheck/build + cargo check
pnpm test:rust      # Rust unit tests
```

Tauri CLI/Android host binary এই Android হোস্টে নেই। **প্রতিটি push-এ `.github/workflows/apk.yml` একটি ARM64 debug APK বানিয়ে GitHub Actions artifact-এ আপলোড করে** — সেটি ডাউনলোড করে চ্যাটে লিংক দেওয়া হয়; lokal কপি `~/releases/teledrive-latest.apk`। macOS build GitHub Actions-এ — [`docs/BUILD.md`](docs/BUILD.md)।

## Preview & review

- Vercel: production web preview (deploy workflow)।
- Cloudflare Pages: পর্যালোচনার সাইট — URL/প্রার্থী কাস্টম ডোমেইন প্রথম deploy-এ নির্ধারণ হবে; [`docs/CLOUDFLARE.md`](docs/CLOUDFLARE.md)।
- দুই পেইজেই live commit ও phase দেখা যায়; browser mode শুধু demo data।

## নীতি

- Telegram = **blob store**; SQLite = **source of truth**। Telegram messages কখনো folder database নয়।
- Session/key/OTP/frontend-এ যাবে না, লগে যাবে না; at-rest AES-256-GCM।
- কোনো “fake success” নেই — verification-এর পরেই status বদলায়।
- Telegram-কে “unlimited storage” বলা হবে না; [`docs/TELEGRAM.md`](docs/TELEGRAM.md)।
- অন্যের কপিরাইট/DRM/ওয়াটারমার্ক অপসারণ নয় — শুধু নিজের ফাইল।

বিস্তারিত: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md), [`docs/PHASES.md`](docs/PHASES.md), [`docs/LIMITATIONS.md`](docs/LIMITATIONS.md)।
