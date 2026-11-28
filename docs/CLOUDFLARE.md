# Cloudflare review site

প্রতিটি পর্বের কাজ পর্যালোচনার জন্য ক্লাউডফ্লেয়ার Pages-এ একটি আলাদা URL (এবং পরে কাস্টম ডোমেইন) ব্যবহার হবে।

## Setup (একবার)

1. Cloudflare dashboard → Workers & Pages → নতুন Pages project (direct upload / Git integration)।
2. Repo `sajjadhossan/TeleDrive`-এ Actions secrets যোগ করুন:
   - `CLOUDFLARE_API_TOKEN` — শুধু `Cloudflare Pages: Edit` permission।
   - `CLOUDFLARE_ACCOUNT_ID`।
   - `CLOUDFLARE_PROJECT_NAME` (default: `teledrive`)।
3. কাস্টম ডোমেইন ঠিক হলে `CLOUDFLARE_DOMAIN` secret বা Pages dashboard-এ সেট করুন।

## Deploy

প্রতি push-এ `main` → `.github/workflows/deploy-pages.yml` static frontend build করে Pages-এ deploy করে। পেইজে live commit SHA ও phase দেখা যায়; browser mode শুধু demo data।

Secret না থাকলে workflow deploy skip করবে — সেটা সফল deploy নয়; লগে স্পষ্ট বার্তা থাকবে।

প্রতি পর্ব শেষে এই URL-টি চ্যাটে দেওয়া হবে।
