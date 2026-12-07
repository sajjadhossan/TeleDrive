use rusqlite::{params, Connection, OptionalExtension};
use serde::{Deserialize, Serialize};
use std::path::Path;
use std::sync::Mutex;
use std::time::{SystemTime, UNIX_EPOCH};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "snake_case")]
pub enum SyncMode {
    KeepBoth,
    DeleteAfterBackup,
}

impl SyncMode {
    pub fn as_str(&self) -> &'static str {
        match self {
            SyncMode::KeepBoth => "keep_both",
            SyncMode::DeleteAfterBackup => "delete_after_backup",
        }
    }

    pub fn from_str(value: &str) -> Result<Self, String> {
        match value {
            "keep_both" => Ok(SyncMode::KeepBoth),
            "delete_after_backup" => Ok(SyncMode::DeleteAfterBackup),
            other => Err(format!("invalid sync mode: {other}")),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SyncFolder {
    pub id: i64,
    pub name: String,
    pub local_path: String,
    pub mode: SyncMode,
    pub auto_backup: bool,
    pub include_subfolders: bool,
    pub last_synced_at: Option<i64>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DriveFolder {
    pub id: i64,
    pub parent_id: Option<i64>,
    pub name: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DriveFile {
    pub id: i64,
    pub folder_id: i64,
    pub sync_folder_id: Option<i64>,
    pub name: String,
    pub relative_path: String,
    pub size_bytes: i64,
    pub sha256: String,
    pub telegram_msg_id: Option<String>,
    pub status: String,
    pub updated_at: i64,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct DriveListing {
    pub folders: Vec<DriveFolder>,
    pub files: Vec<DriveFile>,
    pub breadcrumbs: Vec<DriveFolder>,
}

pub struct Database {
    conn: Mutex<Connection>,
}

pub fn now_unix() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs() as i64)
        .unwrap_or(0)
}

impl Database {
    pub fn open(path: &Path) -> Result<Self, String> {
        if let Some(parent) = path.parent() {
            std::fs::create_dir_all(parent).map_err(|e| e.to_string())?;
        }
        let conn = Connection::open(path).map_err(|e| e.to_string())?;
        Self::init(conn)
    }

    #[cfg(test)]
    pub fn open_in_memory() -> Result<Self, String> {
        let conn = Connection::open_in_memory().map_err(|e| e.to_string())?;
        Self::init(conn)
    }

    fn init(conn: Connection) -> Result<Self, String> {
        conn.execute_batch(
            "PRAGMA journal_mode=WAL;
             PRAGMA foreign_keys=ON;
             CREATE TABLE IF NOT EXISTS sync_folders (
                 id INTEGER PRIMARY KEY AUTOINCREMENT,
                 name TEXT NOT NULL,
                 local_path TEXT NOT NULL UNIQUE,
                 mode TEXT NOT NULL DEFAULT 'keep_both',
                 auto_backup INTEGER NOT NULL DEFAULT 1,
                 include_subfolders INTEGER NOT NULL DEFAULT 1,
                 last_synced_at INTEGER
             );
             CREATE TABLE IF NOT EXISTS drive_folders (
                 id INTEGER PRIMARY KEY AUTOINCREMENT,
                 parent_id INTEGER REFERENCES drive_folders(id) ON DELETE CASCADE,
                 name TEXT NOT NULL
             );
             CREATE UNIQUE INDEX IF NOT EXISTS idx_drive_folders_root
                 ON drive_folders(name) WHERE parent_id IS NULL;
             CREATE UNIQUE INDEX IF NOT EXISTS idx_drive_folders_child
                 ON drive_folders(parent_id, name) WHERE parent_id IS NOT NULL;
             CREATE TABLE IF NOT EXISTS drive_files (
                 id INTEGER PRIMARY KEY AUTOINCREMENT,
                 folder_id INTEGER NOT NULL REFERENCES drive_folders(id) ON DELETE CASCADE,
                 sync_folder_id INTEGER REFERENCES sync_folders(id) ON DELETE SET NULL,
                 name TEXT NOT NULL,
                 relative_path TEXT NOT NULL,
                 size_bytes INTEGER NOT NULL,
                 sha256 TEXT NOT NULL,
                 telegram_msg_id TEXT,
                 status TEXT NOT NULL,
                 updated_at INTEGER NOT NULL,
                 UNIQUE(folder_id, name)
             );",
        )
        .map_err(|e| e.to_string())?;
        Ok(Self {
            conn: Mutex::new(conn),
        })
    }

    fn lock(&self) -> Result<std::sync::MutexGuard<'_, Connection>, String> {
        self.conn.lock().map_err(|_| "database lock poisoned".to_string())
    }

    pub fn list_sync_folders(&self) -> Result<Vec<SyncFolder>, String> {
        let conn = self.lock()?;
        let mut stmt = conn
            .prepare(
                "SELECT id, name, local_path, mode, auto_backup, include_subfolders, last_synced_at
                 FROM sync_folders ORDER BY id ASC",
            )
            .map_err(|e| e.to_string())?;
        let rows = stmt
            .query_map([], map_sync_folder)
            .map_err(|e| e.to_string())?;
        rows.collect::<Result<Vec<_>, _>>().map_err(|e| e.to_string())
    }

    pub fn get_sync_folder(&self, id: i64) -> Result<SyncFolder, String> {
        let conn = self.lock()?;
        conn.query_row(
            "SELECT id, name, local_path, mode, auto_backup, include_subfolders, last_synced_at
             FROM sync_folders WHERE id = ?1",
            params![id],
            map_sync_folder,
        )
        .map_err(|e| e.to_string())
    }

    pub fn add_sync_folder(
        &self,
        name: &str,
        local_path: &str,
        mode: &SyncMode,
        auto_backup: bool,
        include_subfolders: bool,
    ) -> Result<SyncFolder, String> {
        let trimmed_name = name.trim();
        let trimmed_path = local_path.trim();
        if trimmed_name.is_empty() || trimmed_path.is_empty() {
            return Err("folder name and path are required".to_string());
        }
        let conn = self.lock()?;
        conn.execute(
            "INSERT INTO sync_folders (name, local_path, mode, auto_backup, include_subfolders)
             VALUES (?1, ?2, ?3, ?4, ?5)",
            params![
                trimmed_name,
                trimmed_path,
                mode.as_str(),
                auto_backup as i64,
                include_subfolders as i64
            ],
        )
        .map_err(|e| e.to_string())?;
        let id = conn.last_insert_rowid();
        drop(conn);
        self.get_sync_folder(id)
    }

    pub fn update_sync_folder_policy(
        &self,
        id: i64,
        mode: &SyncMode,
        auto_backup: bool,
        include_subfolders: bool,
    ) -> Result<SyncFolder, String> {
        let conn = self.lock()?;
        let updated = conn
            .execute(
                "UPDATE sync_folders
                 SET mode = ?1, auto_backup = ?2, include_subfolders = ?3
                 WHERE id = ?4",
                params![mode.as_str(), auto_backup as i64, include_subfolders as i64, id],
            )
            .map_err(|e| e.to_string())?;
        if updated == 0 {
            return Err(format!("sync folder {id} not found"));
        }
        drop(conn);
        self.get_sync_folder(id)
    }

    pub fn mark_folder_synced(&self, id: i64, ts: i64) -> Result<(), String> {
        let conn = self.lock()?;
        conn.execute(
            "UPDATE sync_folders SET last_synced_at = ?1 WHERE id = ?2",
            params![ts, id],
        )
        .map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn remove_sync_folder(&self, id: i64) -> Result<(), String> {
        let conn = self.lock()?;
        conn.execute("DELETE FROM sync_folders WHERE id = ?1", params![id])
            .map_err(|e| e.to_string())?;
        Ok(())
    }

    /// Ensures a single folder exists under `parent_id` and returns its id.
    pub fn ensure_folder(&self, parent_id: Option<i64>, name: &str) -> Result<i64, String> {
        let conn = self.lock()?;
        let existing: Option<i64> = match parent_id {
            Some(pid) => conn
                .query_row(
                    "SELECT id FROM drive_folders WHERE parent_id = ?1 AND name = ?2",
                    params![pid, name],
                    |row| row.get(0),
                )
                .optional()
                .map_err(|e| e.to_string())?,
            None => conn
                .query_row(
                    "SELECT id FROM drive_folders WHERE parent_id IS NULL AND name = ?1",
                    params![name],
                    |row| row.get(0),
                )
                .optional()
                .map_err(|e| e.to_string())?,
        };
        if let Some(id) = existing {
            return Ok(id);
        }
        conn.execute(
            "INSERT INTO drive_folders (parent_id, name) VALUES (?1, ?2)",
            params![parent_id, name],
        )
        .map_err(|e| e.to_string())?;
        Ok(conn.last_insert_rowid())
    }

    /// Ensures a nested path of subfolders exists under `root_id`.
    pub fn ensure_folder_path(&self, root_id: i64, components: &[&str]) -> Result<i64, String> {
        let mut current = root_id;
        for part in components {
            if !part.is_empty() {
                current = self.ensure_folder(Some(current), part)?;
            }
        }
        Ok(current)
    }

    pub fn find_file_status(
        &self,
        folder_id: i64,
        name: &str,
    ) -> Result<Option<(String, String, Option<String>)>, String> {
        let conn = self.lock()?;
        conn.query_row(
            "SELECT sha256, status, telegram_msg_id FROM drive_files
             WHERE folder_id = ?1 AND name = ?2",
            params![folder_id, name],
            |row| Ok((row.get(0)?, row.get(1)?, row.get(2)?)),
        )
        .optional()
        .map_err(|e| e.to_string())
    }

    #[allow(clippy::too_many_arguments)]
    pub fn upsert_drive_file(
        &self,
        folder_id: i64,
        sync_folder_id: i64,
        name: &str,
        relative_path: &str,
        size_bytes: i64,
        sha256: &str,
        telegram_msg_id: Option<&str>,
        status: &str,
    ) -> Result<(), String> {
        let conn = self.lock()?;
        conn.execute(
            "INSERT INTO drive_files
                (folder_id, sync_folder_id, name, relative_path, size_bytes, sha256, telegram_msg_id, status, updated_at)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)
             ON CONFLICT(folder_id, name) DO UPDATE SET
                sync_folder_id = excluded.sync_folder_id,
                relative_path = excluded.relative_path,
                size_bytes = excluded.size_bytes,
                sha256 = excluded.sha256,
                telegram_msg_id = COALESCE(excluded.telegram_msg_id, drive_files.telegram_msg_id),
                status = excluded.status,
                updated_at = excluded.updated_at",
            params![
                folder_id,
                sync_folder_id,
                name,
                relative_path,
                size_bytes,
                sha256,
                telegram_msg_id,
                status,
                now_unix(),
            ],
        )
        .map_err(|e| e.to_string())?;
        Ok(())
    }

    pub fn list_drive_nodes(&self, parent_id: Option<i64>) -> Result<DriveListing, String> {
        let conn = self.lock()?;
        let folders = {
            let mut stmt = match parent_id {
                Some(_) => conn
                    .prepare(
                        "SELECT id, parent_id, name FROM drive_folders
                         WHERE parent_id = ?1 ORDER BY name COLLATE NOCASE ASC",
                    )
                    .map_err(|e| e.to_string())?,
                None => conn
                    .prepare(
                        "SELECT id, parent_id, name FROM drive_folders
                         WHERE parent_id IS NULL ORDER BY name COLLATE NOCASE ASC",
                    )
                    .map_err(|e| e.to_string())?,
            };
            let rows = match parent_id {
                Some(pid) => stmt.query_map(params![pid], map_drive_folder),
                None => stmt.query_map([], map_drive_folder),
            }
            .map_err(|e| e.to_string())?;
            rows.collect::<Result<Vec<_>, _>>().map_err(|e| e.to_string())?
        };

        let files = match parent_id {
            Some(pid) => {
                let mut stmt = conn
                    .prepare(
                        "SELECT id, folder_id, sync_folder_id, name, relative_path,
                                size_bytes, sha256, telegram_msg_id, status, updated_at
                         FROM drive_files WHERE folder_id = ?1
                         ORDER BY name COLLATE NOCASE ASC",
                    )
                    .map_err(|e| e.to_string())?;
                let rows = stmt
                    .query_map(params![pid], map_drive_file)
                    .map_err(|e| e.to_string())?;
                rows.collect::<Result<Vec<_>, _>>().map_err(|e| e.to_string())?
            }
            None => Vec::new(),
        };

        let mut breadcrumbs = Vec::new();
        let mut cursor = parent_id;
        while let Some(cid) = cursor {
            if let Some(folder) = conn
                .query_row(
                    "SELECT id, parent_id, name FROM drive_folders WHERE id = ?1",
                    params![cid],
                    map_drive_folder,
                )
                .optional()
                .map_err(|e| e.to_string())?
            {
                cursor = folder.parent_id;
                breadcrumbs.push(folder);
            } else {
                break;
            }
        }
        breadcrumbs.reverse();

        Ok(DriveListing {
            folders,
            files,
            breadcrumbs,
        })
    }
}

fn map_sync_folder(row: &rusqlite::Row<'_>) -> rusqlite::Result<SyncFolder> {
    let mode_raw: String = row.get(3)?;
    let mode = SyncMode::from_str(&mode_raw).unwrap_or(SyncMode::KeepBoth);
    Ok(SyncFolder {
        id: row.get(0)?,
        name: row.get(1)?,
        local_path: row.get(2)?,
        mode,
        auto_backup: row.get::<_, i64>(4)? != 0,
        include_subfolders: row.get::<_, i64>(5)? != 0,
        last_synced_at: row.get(6)?,
    })
}

fn map_drive_folder(row: &rusqlite::Row<'_>) -> rusqlite::Result<DriveFolder> {
    Ok(DriveFolder {
        id: row.get(0)?,
        parent_id: row.get(1)?,
        name: row.get(2)?,
    })
}

fn map_drive_file(row: &rusqlite::Row<'_>) -> rusqlite::Result<DriveFile> {
    Ok(DriveFile {
        id: row.get(0)?,
        folder_id: row.get(1)?,
        sync_folder_id: row.get(2)?,
        name: row.get(3)?,
        relative_path: row.get(4)?,
        size_bytes: row.get(5)?,
        sha256: row.get(6)?,
        telegram_msg_id: row.get(7)?,
        status: row.get(8)?,
        updated_at: row.get(9)?,
    })
}
