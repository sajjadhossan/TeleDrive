# Telegram: credentials, login, storage

## User prerequisites (P1-এর জন্য ব্লকিং)

আসল login/storage-এর জন্য আপনার নিজের নিচের তথ্যগুলো দিতে হবে:

- `api_id` ও `api_hash` — https://my.telegram.org/apps থেকে নেওয়া।
- ফোন নম্বর, OTP, এবং থাকলে 2FA password।

এগুলো না দিলে P1 কোড লেখা যাবে, কিন্তু real login/upload/download **verified** করা যাবে না। সে ক্ষেত্রে স্ট্যাটাস `unverified` থাকবে — কখনো “done” বলা হবে না। সিক্রেটগুলো শুধু local/Runtime environment-এ; frontend, preview bundle বা git-এ যাবে না।

## Login

Native: MTProto phone → OTP → optional 2FA → encrypted session store → reconnect/FloodWait handling.
Web (Vercel preview): Telegram Login Widget শুধু UI demo-র জন্য; preview-এ কোনো real file backend নেই।

## Storage model

- Default location: ব্যবহারকারীর নিজের **Saved Messages** chat (অন্যের সাথে শেয়ার হয় না)।
- Blob = AES-256-GCM encrypted bytes; বড় ফাইল chunked; প্রতি chunk-এ SHA-256।
- Metadata SQLite-এ; Telegram message id-গুলো metadata-এ store হয়। Telegram কখনো folder DB নয়।

## Limits / policy (verify before claiming)

- Telegram-কে “unlimited storage” বলা যাবে না। বর্তমান file-size/rate/retention নীতি real credentials দিয়ে যাচাই করে এই ফাইল আপডেট করুন।
- FloodWait, rate limit, deletion/retention সব respect করুন; কোনো bypass নয়।
- আপনার নিজের ফাইল/অ্যাকাউন্ট ছাড়া অন্যের ডেটা অ্যাক্সেস নয়।

## Verification gate (P1 exit)

নমুনা ফাইল → login → upload → download → decrypt → SHA-256 match → delete। লগে secret/OTP/session/file content না থাকা। একটিও ধাপ ব্যর্থ হলে P1 শেষ হয় না।
