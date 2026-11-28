# Delivery phases (P0–P8)

প্রতিটি পর্ব শুধু তখনই শেষ যখন কাজ করা ও টেস্ট করা কোড থাকে। প্রতিটি ফিচারে backend command + frontend surface + test থাকবে।

| Phase | Scope | Exit gate |
|---|---|---|
| P0 | Repo bootstrap, docs, CI, Vercel/Cloudflare wiring | Fresh clone-এ CI green + preview URL live |
| P1 | Telegram storage adapter — MTProto login, encrypted blob round-trip | আসল credentials দিয়ে login→upload→download→SHA-256→delete; secret লিক নেই |
| P2 | Core drive on Telegram blobs — folders, CRUD, trash/restore, search | End-to-end file round trip with metadata |
| P3 | Media preview & streaming — PDF, Excel, image, audio/video, fallback | Supported formats play/render; others fall back to download |
| P4 | Image tools — crop/resize/compress, scanner+OCR(bn/en), long screenshot, image→PDF | Golden-file + OCR text verification |
| P5 | PDF & converter toolkit — PDF→image, merge/split, watermark removal (own files), real conversion | Output opens correctly; no extension-renaming |
| P6 | Web preview (Vercel) + Login Widget + Cloudflare review domain | দুই URL-এ একই commit/phase; browser bundle-এ secret নেই |
| P7 | Packaging — Android APK, macOS dmg x64 + arm64 | Artifacts downloadable/installable |
| P8 | Hardening, security review, docs, release gate | Release checks green |

**Current state: P0 complete** — `pnpm check`, `pnpm test:rust` lokal ও CI-তে green (commit `aa529cb`)। Vercel/Cloudflare deploy workflows স্ক্রিপ্ট অনুযায়ী skip করেছে কারণ নতুন রেপোতে secrets এখনো দেওয়া হয়নি; সেটা সফল deploy নয়।

## Dependencies & risk

- **Riskiest: P1** — real Telegram MTProto/storage. Front-loaded. User-supplied `api_id`, `api_hash`, phone ছাড়া real sign-off ব্লক; mock টেস্ট আলাদা লেবেল করা হয়, কখনো “done” নয়।
- P2 depends on P1-এর verified adapter; P3–P5 depend on P2-এর verified file round-trip; P6 depends on secrets; P7 depends on native slices.
- Long-lead inputs: Cloudflare custom domain, Telegram credentials.
- Open decisions: repo name (`sajjadhossan/TeleDrive` ধরা হয়েছে), Cloudflare domain, credential timeline.
