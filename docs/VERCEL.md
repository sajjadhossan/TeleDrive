# Vercel web preview

Vercel-এ static frontend deploy হয় — এটি **প্রিভিউ + Telegram Login Widget** স্লাইস, পুরো ড্রাইভ নয়।

## Scope

- দেখা যায়: UI shell, demo drive data, Telegram Login Widget, live commit/phase, “native-only” লেবেল।
- দেখা যায় না: real MTProto session, SQLite, encrypted blobs, media codecs, OCR — এগুলো শুধু native app-এ।

## Setup

1. Vercel project তৈরি করে repo `sajjadhossan/TeleDrive` connect করুন (framework: Vite)।
2. প্রয়োজনীয় secret: `VERCEL_TOKEN`, `VERCEL_ORG_ID`, `VERCEL_PROJECT_ID` — GitHub Actions secrets-এ যোগ করুন।
3. Social login widget-এর জন্য bot username frontend config-এ দিন (secret নয়; public bot username)।

Secret না থাকলে workflow skip হয় — deploy success নয়।

## Rule

Browser bundle-এ কোনো API hash/session/key/OTP/password যাবে না। Login Widget শুধু UI demo; এটি দিয়ে ফাইল অপারেশন চলে না।
