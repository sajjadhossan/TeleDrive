mod backup;
mod db;

use backup::{sync_folder_with_uploader, SyncReport, UnconnectedUploader};
use db::{Database, DriveListing, SyncFolder, SyncMode};
use serde::Serialize;
use std::path::Path;
use tauri::{Manager, State};

struct AppState {
    db: Database,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct SuggestedFolder {
    name: String,
    local_path: String,
    exists: bool,
}

#[tauri::command]
fn list_sync_folders(state: State<'_, AppState>) -> Result<Vec<SyncFolder>, String> {
    state.db.list_sync_folders()
}

#[tauri::command]
fn add_sync_folder(
    state: State<'_, AppState>,
    name: String,
    local_path: String,
    mode: SyncMode,
    auto_backup: bool,
    include_subfolders: bool,
) -> Result<SyncFolder, String> {
    state
        .db
        .add_sync_folder(&name, &local_path, &mode, auto_backup, include_subfolders)
}

#[tauri::command]
fn update_sync_folder_policy(
    state: State<'_, AppState>,
    id: i64,
    mode: SyncMode,
    auto_backup: bool,
    include_subfolders: bool,
) -> Result<SyncFolder, String> {
    state
        .db
        .update_sync_folder_policy(id, &mode, auto_backup, include_subfolders)
}

#[tauri::command]
fn remove_sync_folder(state: State<'_, AppState>, id: i64) -> Result<(), String> {
    state.db.remove_sync_folder(id)
}

#[tauri::command]
fn sync_folder_now(state: State<'_, AppState>, id: i64) -> Result<SyncReport, String> {
    sync_folder_with_uploader(&state.db, id, &UnconnectedUploader)
}

#[tauri::command]
fn run_auto_backup_all(state: State<'_, AppState>) -> Result<Vec<SyncReport>, String> {
    let folders = state.db.list_sync_folders()?;
    let mut reports = Vec::new();
    for folder in folders.into_iter().filter(|f| f.auto_backup) {
        reports.push(sync_folder_with_uploader(
            &state.db,
            folder.id,
            &UnconnectedUploader,
        )?);
    }
    Ok(reports)
}

#[tauri::command]
fn list_drive_nodes(
    state: State<'_, AppState>,
    parent_id: Option<i64>,
) -> Result<DriveListing, String> {
    state.db.list_drive_nodes(parent_id)
}

#[tauri::command]
fn get_default_phone_folders() -> Vec<SuggestedFolder> {
    let candidates = [
        ("Camera", "/storage/emulated/0/DCIM/Camera"),
        ("Pictures", "/storage/emulated/0/Pictures"),
        ("Documents", "/storage/emulated/0/Documents"),
        ("Downloads", "/storage/emulated/0/Download"),
    ];
    candidates
        .into_iter()
        .map(|(name, path)| SuggestedFolder {
            name: name.to_string(),
            local_path: path.to_string(),
            exists: Path::new(path).is_dir(),
        })
        .collect()
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .setup(|app| {
            let data_dir = app
                .path()
                .app_data_dir()
                .map_err(|e| format!("failed to resolve app data dir: {e}"))?;
            let db = Database::open(&data_dir.join("teledrive.db"))?;
            app.manage(AppState { db });
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            list_sync_folders,
            add_sync_folder,
            update_sync_folder_policy,
            remove_sync_folder,
            sync_folder_now,
            run_auto_backup_all,
            list_drive_nodes,
            get_default_phone_folders,
        ])
        .run(tauri::generate_context!())
        .expect("error while running TeleDrive");
}

#[cfg(test)]
mod tests {
    #[test]
    fn bootstrap_compiles() {
        assert_eq!(env!("CARGO_PKG_NAME"), "teledrive");
    }
}
