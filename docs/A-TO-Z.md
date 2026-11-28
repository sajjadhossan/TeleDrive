# A to Z — কোথায় কী, কিভাবে কাজ চালাবেন

এই ডকুমেন্টে পুরো প্রক্রিয়া এক ধাপে এক ধাপে লেখা আছে: রেপো তৈরি, কোড কোথায় বসায়, লোকালে চালানো, GitHub-এ পুশ, Cloudflare/Vercel deploy, এবং প্রতি পর্বে রিভিউ URL পাওয়া।

## ০. একটা বিষয় পরিষ্কার: কতগুলো রেপো?

**শুধু একটিই GitHub রেপো:** `sajjadhossan/TeleDrive` (private) — এখানেই সব কোড থাকবে।

Cloudflare Pages আর Vercel আলাদা **প্রজেক্ট/সার্ভিস**, আলাদা কোড রেপো নয়। দুটোই এই একই GitHub রেপোর সাথে connect হয়ে `dist/` ফোল্ডার থেকে build নেয়। CloudVault রেপো শুধু রেফারেন্স; সেখানে কোড বদলাবেন না।

## ১. পথ (paths) — কোথায় কী আছে

| কী | পথ |
|---|---|
| Home | `/data/user/0/ai.antigem/files/home` |
| প্রজেক্ট রুট | `/data/user/0/ai.antigem/files/home/drive` |
| টেম্প ফাইল | `$TMPDIR` (= `/data/user/0/ai.antigem/files/usr/tmp`) — `/tmp` ব্যবহার করবেন না |
| GitHub অ্যাকাউন্ট | `sajjadhossan` (`gh auth status` দিয়ে দেখুন) |
| রেপো URL | `https://github.com/sajjadhossan/TeleDrive` |

প্রতিটি কমান্ডের আগে: `cd /data/user/0/ai.antigem/files/home/drive`

## ২. একবারের জন্য রেপো তৈরি (আগেই হয়ে গেছে — রেফারেন্সের জন্য)

```bash
gh auth status
gh repo create sajjadhossan/TeleDrive --private \
  --description "Telegram-backed personal drive" --confirm

cd /data/user/0/ai.antigem/files/home/drive
git init -b main
git remote add origin https://github.com/sajjadhossan/TeleDrive.git
git config user.name "sajjadhossan"
git config user.email "<your-github-email>"

pnpm install
pnpm approve-builds --all      # esbuild build script অনুমোদন (pnpm 10+)
git add -A && git commit -m "P0: bootstrap" && git push -u origin main
```

GitHub-এ manually করলে: github.com → New repository → name `TeleDrive` → **Private** → Create → দেখানো `git remote add origin ...` কমান্ডটি lokal-এ চালান।

## ৩. কোড কোথায় বসাবে — ফোল্ডার ম্যাপ

```
drive/
├── .github/workflows/
│   ├── ci.yml              → প্রতি push-এ check + test
│   ├── deploy-pages.yml    → Cloudflare Pages-এ রিভিউ প্রিভিউ
│   └── deploy-vercel.yml   → Vercel-এ ওয়েব প্রিভিউ
├── docs/
│   ├── PHASES.md           → P0–P8 পর্ব আর প্রতিটির "exit gate"
│   ├── ARCHITECTURE.md     → কোন অংশ কোথায় থাকে
│   ├── TELEGRAM.md         → ক্রেডেনশিয়াল, login, storage নীতি
│   ├── LIMITATIONS.md      → যা এখনো করা হয়নি
│   ├── CLOUDFLARE.md       → রিভিউ সাইট সেটআপ
│   ├── VERCEL.md           → ওয়েব প্রিভিউ সেটআপ
│   ├── BUILD.md            → APK/macOS build
│   └── A-TO-Z.md           → এই গাইড
├── public/build-info.json  → প্রিভিউ পেইজে commit/phase দেখায়
├── scripts/                → build helper স্ক্রিপ্ট
├── src/                    → React UI (native webview + browser preview)
│   ├── App.tsx             → মূল পেইজ
│   └── *.Panel.tsx         → নতুন ফিচারের UI এখানে
├── src-tauri/              → Rust native core (Android/macOS)
│   ├── src/lib.rs          → Tauri entry; নতুন module এখানে declare করুন
│   ├── src/<name>.rs       → নতুন Rust কোড এখানে
│   ├── src/db/migrations/  → SQLite schema (00N_*.sql)
│   ├── Cargo.toml          → Rust dependencies
│   ├── capabilities/       → UI-র অনুমতি
│   ├── icons/              → placeholder icon (P7-এ বদলাবেন)
│   └── tauri.conf.json     → window, bundle, identifier
├── .env.example            → শুধু নাম; কখনো real value commit করবেন না
├── package.json            → JS dependencies + scripts
├── pnpm-lock.yaml          → exact versions — অবশ্যই commit করুন
├── pnpm-workspace.yaml     → pnpm settings (esbuild approval)
├── tsconfig.json / vite.config.ts / index.html
└── README.md
```

**নতুন কোড কোথায়:**
- নতুন Rust ফিচার → `src-tauri/src/telegram.rs` (বা `src-tauri/src/<name>.rs`), `lib.rs`-এ `mod <name>;` যোগ, দরকার হলে `Cargo.toml`-এ dependency যোগ।
- নতুন UI → `src/<Feature>Panel.tsx`, `src/App.tsx`-এ import করে দেখান।
- নতুন DB টেবিল → `src-tauri/src/db/migrations/004_<name>.sql` (ক্রমিক নম্বর বাড়িয়ে)।
- নতুন automation → `.github/workflows/<name>.yml`।
- নতুন নীতি/গাইড → `docs/<name>.md`।

## ৪. প্রতিদিনের A→Z লুপ (প্রতি পর্বে এটা চালান)

**ধাপ 1 — আপডেট নিন**
```bash
cd /data/user/0/ai.antigem/files/home/drive
git pull
git status --short --branch
```

**ধাপ 2 — পর্ব ঠিক করুন**
`docs/PHASES.md` খুলুন → বর্তমান পর্বের “Exit gate” পড়ুন → শুধু সেই অংশ বানান। P1 এখন পরবর্তী (টেলিগ্রাম স্টোরেজ)।

**ধাপ 3 — কোড লিখুন**
উপরের ম্যাপ অনুযায়ী ফাইল এডিট করুন। কোনো secret কোডে লিখবেন না — শুধু environment variable-এর নাম ব্যবহার করুন (`TELEDRIVE_API_ID` ইত্যাদি)।

**ধাপ 4 — লোকালে যাচাই**
```bash
pnpm check          # TypeScript + Vite build + cargo check
pnpm test:rust      # Rust unit tests
pnpm dev            # browser preview: http://localhost:1420
```
`pnpm dev` চালিয়ে রেখে ব্রাউজারে `http://localhost:1420` খুলুন — সেখানে commit/phase দেখা যাবে।

**ধাপ 5 — commit ও push**
```bash
git status --short
git add -A
git commit -m "P1: telegram storage adapter (mock-verified)"
git push
```
কমিট মেসেজ শুরু করুন `P<number>:` দিয়ে — পরে ইতিহাস পড়া সহজ হয়।

**ধাপ 6 — CI দেখুন**
```bash
gh run list --limit 5
gh run view <run-id> --log-failed     # failure হলে
```
CI সবুজ না হলে next পর্বে যাবেন না।

**ধাপ 7 — APK ও রিভিউ URL দিন**
প্রতি push-এ `apk.yml` ARM64 debug APK বানায়। সেটি ডাউনলোড করে `~/releases/teledrive-latest.apk`-এ কপি করুন এবং চ্যাটে ফাইল লিংক দিন:
```bash
gh api repos/sajjadhossan/TeleDrive/actions/runs/<run-id>/artifacts \
  --jq '.artifacts[] | select(.name|startswith("teledrive-apk-")) | .id'
gh api repos/sajjadhossan/TeleDrive/actions/artifacts/<artifact-id>/zip > "$TMPDIR/apk.zip"
cd "$TMPDIR" && unzip -o apk.zip
cp teledrive-*.apk ~/releases/teledrive-latest.apk
```
Deploy সবুজ হলে Cloudflare Pages URL (এবং Vercel URL) চ্যাটে দিন। URL না থাকলে স্পষ্ট বলুন “secrets missing, deploy skipped” — সেটা success নয়।

**ধাপ 8 — ডক্স আপডেট**
`docs/PHASES.md`-এ “Current state” বদলে নতুন পর্ব লিখুন → আবার commit/push।

## ৫. GitHub-এ secrets কোথায় দেবেন

খুলুন: https://github.com/sajjadhossan/TeleDrive → **Settings** → বাঁ পাশে **Secrets and variables** → **Actions** → **New repository secret**।

দিতে হবে:

| Secret | কোথা থেকে পাবেন |
|---|---|
| `CLOUDFLARE_ACCOUNT_ID` | Cloudflare Dashboard → Workers & Pages → ডান পাশে Account ID |
| `CLOUDFLARE_API_TOKEN` | Cloudflare Dashboard → আমার প্রোফাইল → API Tokens → Create Token → **Edit Cloudflare Workers** টেমপ্লেট (বা কাস্টম: `Cloudflare Pages: Edit`) |
| `VERCEL_TOKEN` | Vercel → Settings → Tokens → Create |
| `VERCEL_ORG_ID`, `VERCEL_PROJECT_ID` | Vercel project → Settings → General (অথবা lokal `vercel pull` পর `.vercel/project.json`) |

**Variable** (secret নয়): Settings → Secrets and variables → Actions → **Variables** → `CLOUDFLARE_PROJECT_NAME = teledrive`।

কমান্ড দিয়েও দেওয়া যায় (টার্মিনালে):
```bash
gh secret set CLOUDFLARE_ACCOUNT_ID --repo sajjadhossan/TeleDrive
gh secret set CLOUDFLARE_API_TOKEN --repo sajjadhossan/TeleDrive
gh secret list --repo sajjadhossan/TeleDrive
```

## ৬. Cloudflare Pages রিভিউ সাইট কিভাবে বানাবেন

1. https://dash.cloudflare.com → **Workers & Pages** → **Create** → **Pages** → **Connect to Git** → GitHub → `sajjadhossan/TeleDrive`।
2. Build settings: framework **Vite**, build command `pnpm build`, output directory `dist`।
3. Project name `teledrive` রাখলে workflow-এর সাথে মিলবে; অন্য নাম হলে repo variable `CLOUDFLARE_PROJECT_NAME` বদলান।
4. Deploy হয়ে গেলে URL পাবেন: `https://teledrive-<suffix>.pages.dev` — সেটিই রিভিউ URL।
5. কাস্টম ডোমেইন: Pages project → **Custom domains** → **Add domain** → DNS record যোগ করুন।

অথবা workflow-কেই বানাতে দিন: secret দেওয়ার পর পরবর্তী push-এ `pages deploy dist --project-name=teledrive` প্রজেক্ট তৈরি/deploy করবে।

## ৭. Vercel ওয়েব প্রিভিউ

1. https://vercel.com/new → Import Git Repository → `sajjadhossan/TeleDrive` → Framework **Vite** → Deploy।
2. Secrets (ধাপ ৫) দেওয়ার পর প্রতি push-এ `deploy-vercel.yml` auto deploy করবে।
3. মনে রাখবেন: ব্রাউজারে শুধু ডেমো data + Login Widget; আসল ফাইল অপারেশন native অ্যাপে।

## ৮. Telegram ক্রেডেনশিয়াল কোথায় যাবে

1. https://my.telegram.org/apps → ফোন দিয়ে login → **Create application** → `api_id` ও `api_hash` পাবেন।
2. P1-এ native app-এ ফোন নম্বর → OTP → (থাকলে) 2FA password লাগবে।
3. **কোথায় রাখবেন:** শুধু lokal runtime environment বা OS-এর secure storage-এ:
   ```bash
   export TELEDRIVE_API_ID=...
   export TELEDRIVE_API_HASH=...
   export TELEDRIVE_PHONE=+880...
   ```
4. **কোথায় রাখবেন না:** `src/`, `public/`, `.env` (commit হয়ে যাবে), GitHub secrets (এগুলো CI-এ দেবেন না), কোনো লগ।
5. `.env.example`-এ শুধু নাম আছে — real value কখনো সেখানে লিখবেন না। `.gitignore`-এ `.env` আছে, তবুও সাবধান।

## ৯. APK / macOS build (P7)

Android হোস্টে Tauri CLI চলে না। তাই:
- GitHub Actions-এ `release.yml` যোগ করুন (P7-এ) → Ubuntu+Android SDK দিয়ে APK, `macos-13` দিয়ে Intel dmg, `macos-14` দিয়ে Apple Silicon dmg।
- GitHub Releases থেকে artifacts ডাউনলোড করুন; প্রথম রিলিজ unsigned হবে — সেটা release note-এ লিখুন।

## ১০. সাধারণ সমস্যা ও সমাধান

| সমস্যা | সমাধান |
|---|---|
| `ERR_PNPM_IGNORED_BUILDS` | `pnpm approve-builds --all` |
| CI-তে `glib-2.0 not found` | `ci.yml`-এ system libraries ইনস্টল (আগেই যোগ করা আছে) |
| “deploy skipped” | GitHub secrets নেই → ধাপ ৫ অনুযায়ী যোগ করুন |
| `Skill not found: idea-to-plan` | Active config `~/.antigem_bridge/opencode/opencode.json`-এ `skills` array-এ global skills dir যোগ করুন (আগেই করা হয়েছে) |
| Push rejected | আগে `git pull --rebase`, তারপর `git push` |

## ১১. কমান্ড চিটশিট

```bash
cd /data/user/0/ai.antigem/files/home/drive
git status --short --branch
git log --oneline -5
git diff
pnpm dev
pnpm check
pnpm test:rust
git add -A && git commit -m "P1: ..." && git push
gh run list --limit 5
gh run view <run-id> --log-failed
gh secret list --repo sajjadhossan/TeleDrive
gh repo view sajjadhossan/TeleDrive --web
```
