import { FormEvent, useCallback, useEffect, useState } from "react";
import {
  addSyncFolder,
  DriveListing,
  getDefaultPhoneFolders,
  isTauri,
  listDriveNodes,
  listSyncFolders,
  removeSyncFolder,
  runAutoBackupAll,
  SuggestedFolder,
  SyncFolder,
  SyncMode,
  SyncReport,
  syncFolderNow,
  updateSyncFolderPolicy,
} from "./api";

type BuildInfo = {
  commit: string;
  phase: string;
  generatedAt: string;
};

type Tab = "backup" | "drive" | "build";

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export default function App() {
  const [tab, setTab] = useState<Tab>("backup");
  const [info, setInfo] = useState<BuildInfo | null>(null);
  const [folders, setFolders] = useState<SyncFolder[]>([]);
  const [suggested, setSuggested] = useState<SuggestedFolder[]>([]);
  const [drive, setDrive] = useState<DriveListing>({
    folders: [],
    files: [],
    breadcrumbs: [],
  });
  const [currentFolderId, setCurrentFolderId] = useState<number | null>(null);
  const [reports, setReports] = useState<Record<number, SyncReport>>({});
  const [customName, setCustomName] = useState("");
  const [customPath, setCustomPath] = useState("");
  const [newMode, setNewMode] = useState<SyncMode>("keep_both");
  const [busyId, setBusyId] = useState<number | null>(null);
  const [error, setError] = useState("");

  const native = isTauri();

  const refreshBackup = useCallback(async () => {
    const [list, defaults] = await Promise.all([
      listSyncFolders(),
      getDefaultPhoneFolders(),
    ]);
    setFolders(list);
    setSuggested(defaults);
  }, []);

  const refreshDrive = useCallback(async (parentId: number | null) => {
    const listing = await listDriveNodes(parentId);
    setDrive(listing);
    setCurrentFolderId(parentId);
  }, []);

  useEffect(() => {
    fetch("/build-info.json")
      .then((r) => (r.ok ? r.json() : null))
      .then((data: BuildInfo | null) => setInfo(data))
      .catch(() => setInfo(null));

    refreshBackup().catch((e) => setError(String(e)));
    refreshDrive(null).catch((e) => setError(String(e)));
  }, [refreshBackup, refreshDrive]);

  async function handleAddFolder(name: string, localPath: string) {
    setError("");
    try {
      const created = await addSyncFolder(name, localPath, newMode, true, true);
      setFolders((prev) => [...prev, created]);
      setCustomName("");
      setCustomPath("");
    } catch (e) {
      setError(String(e));
    }
  }

  async function handleCustomSubmit(e: FormEvent) {
    e.preventDefault();
    if (!customName.trim() || !customPath.trim()) return;
    await handleAddFolder(customName, customPath);
  }

  async function handlePolicyChange(
    folder: SyncFolder,
    patch: Partial<Pick<SyncFolder, "mode" | "autoBackup" | "includeSubfolders">>,
  ) {
    setError("");
    try {
      const updated = await updateSyncFolderPolicy(
        folder.id,
        patch.mode ?? folder.mode,
        patch.autoBackup ?? folder.autoBackup,
        patch.includeSubfolders ?? folder.includeSubfolders,
      );
      setFolders((prev) => prev.map((f) => (f.id === folder.id ? updated : f)));
    } catch (e) {
      setError(String(e));
    }
  }

  async function handleSyncOne(id: number) {
    setError("");
    setBusyId(id);
    try {
      const report = await syncFolderNow(id);
      setReports((prev) => ({ ...prev, [id]: report }));
      await Promise.all([refreshBackup(), refreshDrive(currentFolderId)]);
    } catch (e) {
      setError(String(e));
    } finally {
      setBusyId(null);
    }
  }

  async function handleAutoAll() {
    setError("");
    setBusyId(-1);
    try {
      const list = await runAutoBackupAll();
      const map: Record<number, SyncReport> = {};
      for (const r of list) map[r.syncFolderId] = r;
      setReports((prev) => ({ ...prev, ...map }));
      await Promise.all([refreshBackup(), refreshDrive(currentFolderId)]);
    } catch (e) {
      setError(String(e));
    } finally {
      setBusyId(null);
    }
  }

  async function handleRemove(id: number) {
    setError("");
    try {
      await removeSyncFolder(id);
      setFolders((prev) => prev.filter((f) => f.id !== id));
    } catch (e) {
      setError(String(e));
    }
  }

  return (
    <main className="shell">
      <header>
        <div>
          <h1>TeleDrive</h1>
          <p className="sub">Telegram-backed personal drive</p>
        </div>
        <span className="badge">
          {native ? "Native · SQLite" : "Preview · demo"}
        </span>
      </header>

      <nav className="tabs" aria-label="Primary">
        <button
          className={`tab ${tab === "backup" ? "active" : ""}`}
          onClick={() => setTab("backup")}
        >
          Phone Backup
        </button>
        <button
          className={`tab ${tab === "drive" ? "active" : ""}`}
          onClick={() => setTab("drive")}
        >
          Drive
        </button>
        <button
          className={`tab ${tab === "build" ? "active" : ""}`}
          onClick={() => setTab("build")}
        >
          Build
        </button>
      </nav>

      {error && <div className="card error">{error}</div>}

      {tab === "backup" && (
        <>
          <section className="card">
            <div className="row-between">
              <h2>Add Phone Folder</h2>
              <button
                className="btn"
                disabled={busyId !== null}
                onClick={handleAutoAll}
              >
                {busyId === -1 ? "Syncing..." : "Run Auto Backup"}
              </button>
            </div>

            <div className="chip-row">
              {suggested.map((item) => {
                const added = folders.some((f) => f.localPath === item.localPath);
                return (
                  <button
                    key={item.localPath}
                    className="chip"
                    disabled={added}
                    onClick={() => handleAddFolder(item.name, item.localPath)}
                  >
                    {added ? `✓ ${item.name}` : `+ ${item.name}`}
                  </button>
                );
              })}
            </div>

            <form className="add-form" onSubmit={handleCustomSubmit}>
              <input
                type="text"
                placeholder="Folder name (e.g. Camera)"
                value={customName}
                onChange={(e) => setCustomName(e.target.value)}
              />
              <input
                type="text"
                placeholder="/storage/emulated/0/DCIM/Camera"
                value={customPath}
                onChange={(e) => setCustomPath(e.target.value)}
              />
              <select
                aria-label="Backup mode"
                value={newMode}
                onChange={(e) => setNewMode(e.target.value as SyncMode)}
              >
                <option value="keep_both">Keep on Phone + Drive</option>
                <option value="delete_after_backup">
                  Delete Local After Verified
                </option>
              </select>
              <button className="btn primary" type="submit">
                Add Folder
              </button>
            </form>
          </section>

          {folders.map((folder) => {
            const report = reports[folder.id];
            return (
              <section className="card" key={folder.id}>
                <div className="row-between">
                  <div>
                    <h2>{folder.name}</h2>
                    <p className="mono muted">{folder.localPath}</p>
                  </div>
                  <div className="actions">
                    <button
                      className="btn primary"
                      disabled={busyId !== null}
                      onClick={() => handleSyncOne(folder.id)}
                    >
                      {busyId === folder.id ? "Syncing..." : "Backup Now"}
                    </button>
                    <button
                      className="btn ghost"
                      onClick={() => handleRemove(folder.id)}
                    >
                      Remove
                    </button>
                  </div>
                </div>

                <div className="controls">
                  <label className="check">
                    <input
                      type="checkbox"
                      checked={folder.autoBackup}
                      onChange={(e) =>
                        handlePolicyChange(folder, {
                          autoBackup: e.target.checked,
                        })
                      }
                    />
                    Auto backup
                  </label>

                  <label className="check">
                    <input
                      type="checkbox"
                      checked={folder.includeSubfolders}
                      onChange={(e) =>
                        handlePolicyChange(folder, {
                          includeSubfolders: e.target.checked,
                        })
                      }
                    />
                    Include subfolders (exact tree)
                  </label>

                  <select
                    aria-label={`Storage mode for ${folder.name}`}
                    value={folder.mode}
                    onChange={(e) =>
                      handlePolicyChange(folder, {
                        mode: e.target.value as SyncMode,
                      })
                    }
                  >
                    <option value="keep_both">Keep on Phone + Drive</option>
                    <option value="delete_after_backup">
                      Delete Local After Verified Backup
                    </option>
                  </select>
                </div>

                {folder.mode === "delete_after_backup" && (
                  <p className="warn-text">
                    Local files are deleted only after verified remote backup.
                  </p>
                )}

                {report && (
                  <p className="report">
                    Scanned: {report.scannedFiles} · Verified:{" "}
                    {report.uploadedVerified} · Pending:{" "}
                    {report.pendingVerification} · Skipped:{" "}
                    {report.skippedUnchanged} · Deleted local:{" "}
                    {report.deletedLocal}
                  </p>
                )}
              </section>
            );
          })}
        </>
      )}

      {tab === "drive" && (
        <section className="card">
          <div className="breadcrumbs">
            <button className="crumb" onClick={() => refreshDrive(null)}>
              Drive
            </button>
            {drive.breadcrumbs.map((b) => (
              <span key={b.id}>
                {" / "}
                <button className="crumb" onClick={() => refreshDrive(b.id)}>
                  {b.name}
                </button>
              </span>
            ))}
          </div>

          {drive.folders.length === 0 && drive.files.length === 0 && (
            <p className="muted">
              No backed-up folders yet. Run a folder backup first.
            </p>
          )}

          <ul className="node-list">
            {drive.folders.map((f) => (
              <li key={`d-${f.id}`}>
                <button
                  className="node-btn"
                  onClick={() => refreshDrive(f.id)}
                >
                  <span>📁 {f.name}</span>
                  <span className="muted">Open →</span>
                </button>
              </li>
            ))}
            {drive.files.map((file) => (
              <li className="node-file" key={`f-${file.id}`}>
                <div>
                  <div>{file.name}</div>
                  <small className="mono muted">
                    {formatBytes(file.sizeBytes)} · {file.relativePath}
                  </small>
                </div>
                <span className="badge">{file.status}</span>
              </li>
            ))}
          </ul>
        </section>
      )}

      {tab === "build" && (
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
      )}

      <footer>Telegram = blob store · SQLite = source of truth</footer>
    </main>
  );
}
