import { useMemo, useState } from "react";

type View = "home" | "backups" | "settings";
type BackupStatus = "Completed" | "In progress" | "Needs attention";

type Backup = {
  name: string;
  meta: string;
  status: BackupStatus;
  icon: string;
  tone: string;
};

const backups: Backup[] = [
  { name: "Family photos", meta: "124 files · 2.8 GB · Today", status: "Completed", icon: "▦", tone: "cyan" },
  { name: "Work documents", meta: "38 files · 416 MB · Yesterday", status: "Completed", icon: "▤", tone: "violet" },
  { name: "Camera uploads", meta: "12 files · 86 MB · 3 days ago", status: "Needs attention", icon: "◌", tone: "amber" },
];

const navItems: Array<{ id: View; label: string; icon: string }> = [
  { id: "home", label: "Overview", icon: "⌂" },
  { id: "backups", label: "Backups", icon: "↥" },
  { id: "settings", label: "Settings", icon: "⚙" },
];

export default function App() {
  const [view, setView] = useState<View>("home");
  const [showConnect, setShowConnect] = useState(false);
  const [showPicker, setShowPicker] = useState(false);
  const [toast, setToast] = useState("");

  const title = useMemo(() => {
    if (view === "backups") return "Your backups";
    if (view === "settings") return "Settings";
    return "Good morning, Sajjad";
  }, [view]);

  function notify(message: string) {
    setToast(message);
    window.setTimeout(() => setToast(""), 2800);
  }

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand-lockup">
          <div className="brand-mark">✦</div>
          <div><strong>CloudNest</strong><span>Personal backup</span></div>
        </div>
        <div className="demo-pill"><span className="pulse-dot" /> Demo workspace</div>
        <nav aria-label="Main navigation">
          {navItems.map((item) => (
            <button className={`nav-item ${view === item.id ? "active" : ""}`} key={item.id} onClick={() => setView(item.id)}>
              <span>{item.icon}</span>{item.label}
            </button>
          ))}
        </nav>
        <div className="sidebar-bottom">
          <div className="privacy-mini"><span>⌁</span><div><strong>Private by design</strong><small>Your files stay yours.</small></div></div>
          <div className="profile"><div className="avatar">S</div><div><strong>Sajjad</strong><small>Free plan</small></div><span className="more">•••</span></div>
        </div>
      </aside>

      <main className="main-content">
        <header className="topbar">
          <div><p className="eyebrow">CLOUDNEST / {view.toUpperCase()}</p><h1>{title}</h1></div>
          <div className="top-actions"><button className="icon-button" aria-label="Notifications" onClick={() => notify("No new notifications")}>♧</button><button className="help-button" onClick={() => notify("Help center is coming soon")}>Need help?</button></div>
        </header>

        {view === "home" && <>
          <section className="hero-grid">
            <div className="hero-card">
              <div className="hero-copy"><span className="status-label"><span className="status-dot" /> Telegram not connected</span><h2>Keep your memories<br /><em>close, always.</em></h2><p>Connect Telegram to turn your Saved Messages into a private, personal backup space.</p><button className="primary-button" onClick={() => setShowConnect(true)}>Connect Telegram <span>→</span></button></div>
              <div className="orbital-art" aria-hidden="true"><div className="orbit orbit-one" /><div className="orbit orbit-two" /><div className="orbital-core">✦</div><span className="star star-one">✦</span><span className="star star-two">·</span></div>
            </div>
            <div className="storage-card"><div className="card-heading"><span>Storage snapshot</span><span className="mini-icon">⌁</span></div><div className="storage-number">3.2 <span>GB</span></div><p className="muted">of 10 GB used in this demo</p><div className="storage-track"><span /></div><div className="storage-footer"><span><i className="legend cyan" />Backups <strong>2.8 GB</strong></span><span><i className="legend violet" />Other <strong>0.4 GB</strong></span></div></div>
          </section>
          <section className="section-heading"><div><p className="eyebrow">ACTIVITY</p><h2>Recent backups</h2></div><button className="text-button" onClick={() => setView("backups")}>View all <span>→</span></button></section>
          <section className="backup-list">{backups.map((backup) => <BackupRow key={backup.name} backup={backup} onRetry={() => notify(`${backup.name} queued for retry`)} />)}</section>
          <button className="backup-cta" onClick={() => setShowPicker(true)}><span className="plus">＋</span><span><strong>Back up files</strong><small>Choose files from your device</small></span><span className="cta-arrow">→</span></button>
        </>}

        {view === "backups" && <section className="page-card"><div className="page-card-header"><div><p className="eyebrow">3 DEMO BACKUPS</p><h2>Everything in one place</h2></div><button className="primary-button compact" onClick={() => setShowPicker(true)}>＋ New backup</button></div><div className="backup-list expanded">{backups.concat([{ name: "Project archive", meta: "6 files · 742 MB · Last week", status: "Completed", icon: "▧", tone: "cyan" }]).map((backup) => <BackupRow key={backup.name} backup={backup} onRetry={() => notify(`${backup.name} queued for retry`)} />)}</div></section>}

        {view === "settings" && <section className="page-card settings-page"><p className="eyebrow">PREFERENCES</p><h2>Simple, secure, yours.</h2><div className="setting-row"><div><strong>Telegram connection</strong><small>Not connected · Demo mode</small></div><button className="outline-button" onClick={() => setShowConnect(true)}>Connect</button></div><div className="setting-row"><div><strong>Automatic backup</strong><small>Choose when CloudNest checks for new files</small></div><span className="toggle" aria-label="Automatic backup off" /></div><div className="setting-row"><div><strong>Privacy lock</strong><small>Protect the app with your device lock</small></div><span className="toggle on" aria-label="Privacy lock on" /></div></section>}

        <footer className="main-footer"><span>CloudNest · Demo prototype</span><span>Telegram is used as your private storage layer</span></footer>
      </main>

      {showConnect && <Modal title="Connect your Telegram" onClose={() => setShowConnect(false)}><div className="modal-illustration">✦</div><p>CloudNest uses Telegram's official connection flow. Your OTP and password never enter this prototype.</p><div className="secure-note">⌁ <span>Encrypted session · stored on your device</span></div><button className="primary-button full" onClick={() => { setShowConnect(false); notify("Demo connection complete"); }}>Continue in demo mode <span>→</span></button><button className="modal-link" onClick={() => setShowConnect(false)}>Not now</button></Modal>}
      {showPicker && <Modal title="Start a new backup" onClose={() => setShowPicker(false)}><p>Select files in the full Android app. This prototype shows the backup flow without reading anything from your device.</p><div className="fake-file"><span className="file-icon">▤</span><div><strong>Vacation-photos.zip</strong><small>428 MB · Ready to upload</small></div><span className="check">✓</span></div><div className="progress-demo"><div><span>Preparing secure upload</span><strong>68%</strong></div><div className="progress-track"><span /></div></div><button className="primary-button full" onClick={() => { setShowPicker(false); notify("Demo backup completed"); }}>Complete demo backup <span>→</span></button></Modal>}
      {toast && <div className="toast" role="status">✓ {toast}</div>}
    </div>
  );
}

function BackupRow({ backup, onRetry }: { backup: Backup; onRetry: () => void }) {
  const done = backup.status === "Completed";
  return <article className="backup-row"><div className={`file-icon ${backup.tone}`}>{backup.icon}</div><div className="file-details"><strong>{backup.name}</strong><small>{backup.meta}</small></div><span className={`backup-status ${done ? "done" : "attention"}`}>{done ? "✓ " : "! "}{backup.status}</span>{!done && <button className="retry-button" onClick={onRetry}>Retry</button>}<button className="row-menu" aria-label={`More options for ${backup.name}`} onClick={onRetry}>•••</button></article>;
}

function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: React.ReactNode }) {
  return <div className="modal-backdrop" role="presentation" onClick={onClose}><div className="modal" role="dialog" aria-modal="true" aria-label={title} onClick={(event) => event.stopPropagation()}><button className="close-button" aria-label="Close" onClick={onClose}>×</button><h2>{title}</h2>{children}</div></div>;
}
