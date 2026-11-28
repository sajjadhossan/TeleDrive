import { useEffect, useState } from "react";

type BuildInfo = {
  commit: string;
  phase: string;
  generatedAt: string;
};

const PHASES = [
  ["P0", "Repo bootstrap & scope lock"],
  ["P1", "Telegram storage adapter (riskiest)"],
  ["P2", "Core drive on Telegram blobs"],
  ["P3", "Media preview & streaming"],
  ["P4", "Image tools + scanner + long screenshot"],
  ["P5", "PDF & converter toolkit"],
  ["P6", "Vercel preview + Cloudflare review site"],
  ["P7", "Android APK + macOS (Intel/Apple Silicon)"],
  ["P8", "Hardening & release"],
];

export default function App() {
  const [info, setInfo] = useState<BuildInfo | null>(null);

  useEffect(() => {
    fetch("/build-info.json")
      .then((r) => (r.ok ? r.json() : null))
      .then((data: BuildInfo | null) => setInfo(data))
      .catch(() => setInfo(null));
  }, []);

  return (
    <main className="shell">
      <header>
        <div>
          <h1>TeleDrive</h1>
          <p className="sub">Telegram-backed personal drive</p>
        </div>
        <span className="badge">Preview · demo data</span>
      </header>

      <section className="card">
        <h2>Build</h2>
        <dl>
          <dt>Commit</dt>
          <dd className="mono">{info?.commit ?? "unknown"}</dd>
          <dt>Phase</dt>
          <dd>{info?.phase ?? "P0"}</dd>
          <dt>Generated</dt>
          <dd>{info?.generatedAt ?? "—"}</dd>
        </dl>
      </section>

      <section className="card note">
        <h2>এই পেইজটি শুধু প্রিভিউ</h2>
        <p>
          ব্রাউজারে MTProto login, SQLite, encrypted blobs, media codecs বা OCR
          চলে না। আসল ফাইল অপারেশন শুধু native অ্যাপে (Android APK / macOS)।
          Telegram Login Widget পরবর্তী স্লাইসে যোগ হবে।
        </p>
      </section>

      <section className="card">
        <h2>Roadmap</h2>
        <ol>
          {PHASES.map(([id, title]) => (
            <li key={id}>
              <span className="mono">{id}</span> {title}
            </li>
          ))}
        </ol>
      </section>

      <footer>Privacy first · Telegram = blob store · SQLite = source of truth</footer>
    </main>
  );
}
