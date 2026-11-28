# Architecture

```
React/Vite UI  ──IPC──>  Rust core (Tauri 2)
                          ├── SQLite (metadata, jobs, versions)  ← source of truth
                          ├── Telegram adapter (MTProto blobs)  ← blob store only
                          ├── Crypto vault (AES-256-GCM keys, sessions)
                          └── Media / imaging / PDF workers
```

## Rules

1. ব্রাউজার (Vercel/Cloudflare preview) শুধু demo data দেখায়। MTProto, SQLite, native codecs শুধু native app-এ। Browser-এ Telegram Login Widget দেখা যাবে, কিন্তু সেখান থেকে ফাইল অপারেশন চলবে না।
2. Telegram messages/folders কখনো DB-র বিকল্প নয়। Folder hierarchy SQLite-এ থাকে; প্রতিটি blob-এর সাথে Telegram message/chat id store হয়।
3. Secrets (API hash, session, encryption key, OTP, password) frontend বা preview bundle-এ যাবে না; লগে যাবে না। at-rest encrypted।
4. Status শুধু verification-এর পরে `verified` হয় — upload/backup/restore-এ “fake success” নেই।
5. ফাইল সাইজ/স্টোরেজ সীমা সম্পর্কে কোনো দাবি করার আগে [`docs/TELEGRAM.md`](TELEGRAM.md) অনুযায়ী বর্তমান সীমা যাচাই করতে হবে।

## Platform matrix

| Target | Where built | Status |
|---|---|---|
| Web preview | Vercel + Cloudflare Pages (GitHub Actions) | P0 wiring |
| Android APK | GitHub Actions | P7 |
| macOS dmg (Intel x64 / Apple Silicon arm64) | GitHub Actions | P7 |
| Windows / Linux | deferred (code portable) | non-goal v1 |
| iOS | deferred | non-goal v1 |
