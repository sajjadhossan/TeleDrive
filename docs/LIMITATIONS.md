# Limitations (honest status)

- **Browser preview** (Vercel/Cloudflare) ডেমো data দেখায়। সেখানে MTProto login, SQLite, native media codecs, OCR, file I/O চলে না — এগুলো শুধু native Tauri app-এ।
- ** Telegram credentials** এখন নেই; তাই real login/storage unverified। Mock/injected transport দিয়ে কোড টেস্ট হলেও সেটা real verification নয়।
- ** Storage claims** “unlimited” নয়; Telegram-এর সীমা/nীতি যাচাই না হওয়া পর্যন্ত কোনো দাবি নেই।
- ** Watermark removal** শুধু নিজের ফাইলে; অন্যের কপিরাইট/DRM অপসারণ নয়।
- ** Long screenshot** = নির্বাচিত একাধিক ইমেজ উল্লম্বভাবে জোড়া; ব্রাউজার স্ক্রিন ক্যাপচার নয়।
- ** Windows/Linux/iOS** v1-এ নেই; কোড পোর্টেবল রাখা হয়েছে।
- ** Android host** এ Tauri CLI/workerd চলে না — APK/macOS build শুধু GitHub Actions-এ।
- **Secrets** Cloudflare/Vercel deploy-এর জন্য repo secrets দরকার; না থাকলে deploy skip হয়, সেটা success নয়।
- **Icons** P0-এ CloudVault রেপো থেকে placeholder icon নেওয়া হয়েছে; ব্র্যান্ডেড icon P7-এ বদলানো হবে।
