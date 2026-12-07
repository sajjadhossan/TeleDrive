use crate::db::{now_unix, Database, SyncMode};
use serde::Serialize;
use sha2::{Digest, Sha256};
use std::fs::{self, File};
use std::io::{BufReader, Read};
use std::path::Path;
use walkdir::WalkDir;

#[derive(Debug, Clone, Serialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct SyncReport {
    pub sync_folder_id: i64,
    pub scanned_files: usize,
    pub uploaded_verified: usize,
    pub pending_verification: usize,
    pub skipped_unchanged: usize,
    pub deleted_local: usize,
    pub errors: Vec<String>,
}

/// Uploads a local file to remote blob storage and returns its verified remote message ID.
/// Returning `Ok(None)` means remote storage is not connected yet (local index only).
pub trait BlobUploader {
    fn upload_and_verify(
        &self,
        local_path: &Path,
        relative_path: &str,
        sha256: &str,
    ) -> Result<Option<String>, String>;
}

/// Default offline/P0 uploader: indexes files locally without claiming remote verification.
pub struct UnconnectedUploader;

impl BlobUploader for UnconnectedUploader {
    fn upload_and_verify(
        &self,
        _local_path: &Path,
        _relative_path: &str,
        _sha256: &str,
    ) -> Result<Option<String>, String> {
        Ok(None)
    }
}

pub fn sha256_file(path: &Path) -> Result<String, String> {
    let file = File::open(path).map_err(|e| format!("open {}: {e}", path.display()))?;
    let mut reader = BufReader::with_capacity(64 * 1024, file);
    let mut hasher = Sha256::new();
    let mut buf = [0u8; 64 * 1024];
    loop {
        let read = reader
            .read(&mut buf)
            .map_err(|e| format!("read {}: {e}", path.display()))?;
        if read == 0 {
            break;
        }
        hasher.update(&buf[..read]);
    }
    Ok(format!("{:x}", hasher.finalize()))
}

pub fn sync_folder_with_uploader(
    db: &Database,
    sync_folder_id: i64,
    uploader: &dyn BlobUploader,
) -> Result<SyncReport, String> {
    let folder = db.get_sync_folder(sync_folder_id)?;
    let root_path = Path::new(&folder.local_path);
    if !root_path.exists() || !root_path.is_dir() {
        return Err(format!("folder not accessible: {}", folder.local_path));
    }

    let drive_root_id = db.ensure_folder(None, &folder.name)?;
    let mut report = SyncReport {
        sync_folder_id,
        ..Default::default()
    };

    let walker = if folder.include_subfolders {
        WalkDir::new(root_path)
    } else {
        WalkDir::new(root_path).max_depth(1)
    };

    for entry in walker.into_iter().filter_map(Result::ok) {
        if !entry.file_type().is_file() {
            continue;
        }
        let file_path = entry.path();
        let rel = match file_path.strip_prefix(root_path) {
            Ok(p) => p,
            Err(e) => {
                report.errors.push(format!("{}: {e}", file_path.display()));
                continue;
            }
        };
        let Some(file_name) = rel.file_name().and_then(|n| n.to_str()) else {
            continue;
        };
        let rel_str = rel.to_string_lossy().replace('\\', "/");
        report.scanned_files += 1;

        let sub_parts: Vec<&str> = rel
            .parent()
            .map(|p| {
                p.components()
                    .filter_map(|c| c.as_os_str().to_str())
                    .collect()
            })
            .unwrap_or_default();

        let target_folder_id = match db.ensure_folder_path(drive_root_id, &sub_parts) {
            Ok(id) => id,
            Err(e) => {
                report.errors.push(format!("{rel_str}: {e}"));
                continue;
            }
        };

        let size_bytes = entry
            .metadata()
            .map(|m| m.len() as i64)
            .unwrap_or(0);
        let sha256 = match sha256_file(file_path) {
            Ok(hash) => hash,
            Err(e) => {
                report.errors.push(e);
                continue;
            }
        };

        if let Ok(Some((prev_hash, prev_status, prev_msg))) =
            db.find_file_status(target_folder_id, file_name)
        {
            if prev_hash == sha256
                && (prev_status == "verified" || prev_status == "local_deleted")
                && prev_msg.is_some()
            {
                report.skipped_unchanged += 1;
                if folder.mode == SyncMode::DeleteAfterBackup && prev_status == "verified" {
                    if let Err(e) = fs::remove_file(file_path) {
                        report.errors.push(format!("delete {rel_str}: {e}"));
                    } else {
                        let _ = db.upsert_drive_file(
                            target_folder_id,
                            sync_folder_id,
                            file_name,
                            &rel_str,
                            size_bytes,
                            &sha256,
                            prev_msg.as_deref(),
                            "local_deleted",
                        );
                        report.deleted_local += 1;
                    }
                }
                continue;
            }
        }

        match uploader.upload_and_verify(file_path, &rel_str, &sha256) {
            Ok(Some(msg_id)) => {
                report.uploaded_verified += 1;
                let mut final_status = "verified";
                if folder.mode == SyncMode::DeleteAfterBackup {
                    if let Err(e) = fs::remove_file(file_path) {
                        report.errors.push(format!("delete {rel_str}: {e}"));
                    } else {
                        final_status = "local_deleted";
                        report.deleted_local += 1;
                    }
                }
                if let Err(e) = db.upsert_drive_file(
                    target_folder_id,
                    sync_folder_id,
                    file_name,
                    &rel_str,
                    size_bytes,
                    &sha256,
                    Some(&msg_id),
                    final_status,
                ) {
                    report.errors.push(format!("db {rel_str}: {e}"));
                }
            }
            Ok(None) => {
                // Never delete local files when remote backup is unverified.
                report.pending_verification += 1;
                if let Err(e) = db.upsert_drive_file(
                    target_folder_id,
                    sync_folder_id,
                    file_name,
                    &rel_str,
                    size_bytes,
                    &sha256,
                    None,
                    "indexed",
                ) {
                    report.errors.push(format!("db {rel_str}: {e}"));
                }
            }
            Err(e) => {
                report.errors.push(format!("upload {rel_str}: {e}"));
            }
        }
    }

    db.mark_folder_synced(sync_folder_id, now_unix())?;
    Ok(report)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::PathBuf;

    struct VerifiedMockUploader;
    impl BlobUploader for VerifiedMockUploader {
        fn upload_and_verify(
            &self,
            _local_path: &Path,
            relative_path: &str,
            _sha256: &str,
        ) -> Result<Option<String>, String> {
            Ok(Some(format!("tg-msg:{relative_path}")))
        }
    }

    fn temp_dir(label: &str) -> PathBuf {
        let dir = std::env::temp_dir().join(format!(
            "teledrive_test_{label}_{}_{}",
            std::process::id(),
            now_unix()
        ));
        let _ = fs::remove_dir_all(&dir);
        fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn preserves_recursive_subfolders_and_keeps_local_in_keep_both() {
        let root = temp_dir("keep_both");
        fs::create_dir_all(root.join("2026/Portraits")).unwrap();
        fs::write(root.join("2026/Portraits/a.jpg"), b"photo-bytes").unwrap();
        fs::write(root.join("clip.mp4"), b"video-bytes").unwrap();

        let db = Database::open_in_memory().unwrap();
        let sf = db
            .add_sync_folder(
                "Camera",
                root.to_str().unwrap(),
                &SyncMode::KeepBoth,
                true,
                true,
            )
            .unwrap();

        let report = sync_folder_with_uploader(&db, sf.id, &VerifiedMockUploader).unwrap();
        assert_eq!(report.scanned_files, 2);
        assert_eq!(report.uploaded_verified, 2);
        assert_eq!(report.deleted_local, 0);
        assert!(root.join("2026/Portraits/a.jpg").exists());

        let top = db.list_drive_nodes(None).unwrap();
        assert_eq!(top.folders.len(), 1);
        assert_eq!(top.folders[0].name, "Camera");

        let cam = db.list_drive_nodes(Some(top.folders[0].id)).unwrap();
        assert_eq!(cam.folders[0].name, "2026");
        assert_eq!(cam.files[0].name, "clip.mp4");

        let y2026 = db.list_drive_nodes(Some(cam.folders[0].id)).unwrap();
        assert_eq!(y2026.folders[0].name, "Portraits");

        let portraits = db.list_drive_nodes(Some(y2026.folders[0].id)).unwrap();
        assert_eq!(portraits.files[0].name, "a.jpg");
        assert_eq!(portraits.files[0].status, "verified");

        // Second sync skips unchanged files
        let second = sync_folder_with_uploader(&db, sf.id, &VerifiedMockUploader).unwrap();
        assert_eq!(second.skipped_unchanged, 2);
        assert_eq!(second.uploaded_verified, 0);

        let _ = fs::remove_dir_all(&root);
    }

    #[test]
    fn delete_after_backup_only_deletes_when_verified() {
        let root = temp_dir("delete_after");
        fs::create_dir_all(root.join("Raw")).unwrap();
        let file_a = root.join("Raw/shot.dng");
        fs::write(&file_a, b"raw-image-data").unwrap();

        let db = Database::open_in_memory().unwrap();
        let sf = db
            .add_sync_folder(
                "Camera",
                root.to_str().unwrap(),
                &SyncMode::DeleteAfterBackup,
                true,
                true,
            )
            .unwrap();

        // Unverified uploader must NEVER delete local file
        let r1 = sync_folder_with_uploader(&db, sf.id, &UnconnectedUploader).unwrap();
        assert_eq!(r1.pending_verification, 1);
        assert_eq!(r1.deleted_local, 0);
        assert!(file_a.exists());

        // Verified uploader deletes local file and marks local_deleted
        let r2 = sync_folder_with_uploader(&db, sf.id, &VerifiedMockUploader).unwrap();
        assert_eq!(r2.uploaded_verified, 1);
        assert_eq!(r2.deleted_local, 1);
        assert!(!file_a.exists());

        let _ = fs::remove_dir_all(&root);
    }
}
