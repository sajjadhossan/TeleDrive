import { invoke } from "@tauri-apps/api/core";

export type SyncMode = "keep_both" | "delete_after_backup";

export type SyncFolder = {
  id: number;
  name: string;
  localPath: string;
  mode: SyncMode;
  autoBackup: boolean;
  includeSubfolders: boolean;
  lastSyncedAt: number | null;
};

export type SuggestedFolder = {
  name: string;
  localPath: string;
  exists: boolean;
};

export type SyncReport = {
  syncFolderId: number;
  scannedFiles: number;
  uploadedVerified: number;
  pendingVerification: number;
  skippedUnchanged: number;
  deletedLocal: number;
  errors: string[];
};

export type DriveFolder = {
  id: number;
  parentId: number | null;
  name: string;
};

export type DriveFile = {
  id: number;
  folderId: number;
  syncFolderId: number | null;
  name: string;
  relativePath: string;
  sizeBytes: number;
  sha256: string;
  telegramMsgId: string | null;
  status: string;
  updatedAt: number;
};

export type DriveListing = {
  folders: DriveFolder[];
  files: DriveFile[];
  breadcrumbs: DriveFolder[];
};

export const isTauri = (): boolean =>
  typeof window !== "undefined" && "__TAURI_INTERNALS__" in window;

const DEMO_FOLDERS: SyncFolder[] = [
  {
    id: 1,
    name: "Camera",
    localPath: "/storage/emulated/0/DCIM/Camera",
    mode: "keep_both",
    autoBackup: true,
    includeSubfolders: true,
    lastSyncedAt: null,
  },
];

const DEMO_DRIVE: Record<string, DriveListing> = {
  root: {
    folders: [{ id: 1, parentId: null, name: "Camera" }],
    files: [],
    breadcrumbs: [],
  },
  "1": {
    folders: [{ id: 2, parentId: 1, name: "2026" }],
    files: [
      {
        id: 1,
        folderId: 1,
        syncFolderId: 1,
        name: "clip.mp4",
        relativePath: "clip.mp4",
        sizeBytes: 4_200_000,
        sha256: "demo",
        telegramMsgId: null,
        status: "indexed",
        updatedAt: 0,
      },
    ],
    breadcrumbs: [{ id: 1, parentId: null, name: "Camera" }],
  },
  "2": {
    folders: [],
    files: [
      {
        id: 2,
        folderId: 2,
        syncFolderId: 1,
        name: "IMG_001.jpg",
        relativePath: "2026/IMG_001.jpg",
        sizeBytes: 1_850_000,
        sha256: "demo",
        telegramMsgId: null,
        status: "indexed",
        updatedAt: 0,
      },
    ],
    breadcrumbs: [
      { id: 1, parentId: null, name: "Camera" },
      { id: 2, parentId: 1, name: "2026" },
    ],
  },
};

export async function getDefaultPhoneFolders(): Promise<SuggestedFolder[]> {
  if (!isTauri()) {
    return [
      { name: "Camera", localPath: "/storage/emulated/0/DCIM/Camera", exists: true },
      { name: "Pictures", localPath: "/storage/emulated/0/Pictures", exists: true },
      { name: "Documents", localPath: "/storage/emulated/0/Documents", exists: true },
      { name: "Downloads", localPath: "/storage/emulated/0/Download", exists: true },
    ];
  }
  return invoke("get_default_phone_folders");
}

export async function listSyncFolders(): Promise<SyncFolder[]> {
  if (!isTauri()) return DEMO_FOLDERS;
  return invoke("list_sync_folders");
}

export async function addSyncFolder(
  name: string,
  localPath: string,
  mode: SyncMode,
  autoBackup: boolean,
  includeSubfolders: boolean,
): Promise<SyncFolder> {
  if (!isTauri()) {
    return {
      id: Date.now(),
      name,
      localPath,
      mode,
      autoBackup,
      includeSubfolders,
      lastSyncedAt: null,
    };
  }
  return invoke("add_sync_folder", {
    name,
    localPath,
    mode,
    autoBackup,
    includeSubfolders,
  });
}

export async function updateSyncFolderPolicy(
  id: number,
  mode: SyncMode,
  autoBackup: boolean,
  includeSubfolders: boolean,
): Promise<SyncFolder> {
  if (!isTauri()) {
    const found = DEMO_FOLDERS.find((f) => f.id === id) ?? DEMO_FOLDERS[0];
    return { ...found, id, mode, autoBackup, includeSubfolders };
  }
  return invoke("update_sync_folder_policy", {
    id,
    mode,
    autoBackup,
    includeSubfolders,
  });
}

export async function removeSyncFolder(id: number): Promise<void> {
  if (!isTauri()) return;
  return invoke("remove_sync_folder", { id });
}

export async function syncFolderNow(id: number): Promise<SyncReport> {
  if (!isTauri()) {
    return {
      syncFolderId: id,
      scannedFiles: 2,
      uploadedVerified: 0,
      pendingVerification: 2,
      skippedUnchanged: 0,
      deletedLocal: 0,
      errors: [],
    };
  }
  return invoke("sync_folder_now", { id });
}

export async function runAutoBackupAll(): Promise<SyncReport[]> {
  if (!isTauri()) return [];
  return invoke("run_auto_backup_all");
}

export async function listDriveNodes(parentId: number | null): Promise<DriveListing> {
  if (!isTauri()) {
    return DEMO_DRIVE[parentId === null ? "root" : String(parentId)] ?? DEMO_DRIVE.root;
  }
  return invoke("list_drive_nodes", { parentId });
}
