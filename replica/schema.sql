PRAGMA foreign_keys = ON;

CREATE TABLE folders (
    id          TEXT PRIMARY KEY,
    parent_id   TEXT REFERENCES folders(id) ON DELETE CASCADE,
    name        TEXT NOT NULL,
    color_hex   TEXT NOT NULL DEFAULT '#4A6CF7',
    locked      INTEGER NOT NULL DEFAULT 0,
    created_at  INTEGER NOT NULL,
    updated_at  INTEGER NOT NULL
);

CREATE TABLE documents (
    id          TEXT PRIMARY KEY,
    folder_id   TEXT REFERENCES folders(id) ON DELETE SET NULL,
    name        TEXT NOT NULL,
    pinned      INTEGER NOT NULL DEFAULT 0,
    created_at  INTEGER NOT NULL,
    updated_at  INTEGER NOT NULL
);

CREATE TABLE pages (
    id              TEXT PRIMARY KEY,
    document_id     TEXT NOT NULL REFERENCES documents(id) ON DELETE CASCADE,
    position        INTEGER NOT NULL,
    original_path   TEXT NOT NULL,
    processed_path  TEXT,
    crop_points     TEXT,
    rotation_deg    INTEGER NOT NULL DEFAULT 0,
    filter_name     TEXT NOT NULL DEFAULT 'auto',
    ocr_text        TEXT,
    created_at      INTEGER NOT NULL
);

CREATE TABLE signatures (
    id          TEXT PRIMARY KEY,
    image_path  TEXT NOT NULL,
    created_at  INTEGER NOT NULL
);

CREATE TABLE sync_state (
    item_id         TEXT PRIMARY KEY,
    item_type       TEXT NOT NULL CHECK (item_type IN ('folder', 'document', 'page')),
    provider        TEXT NOT NULL CHECK (provider IN ('gdrive', 'dropbox')),
    remote_id       TEXT,
    last_synced_at  INTEGER,
    status          TEXT NOT NULL DEFAULT 'pending'
);

CREATE INDEX idx_folders_parent      ON folders(parent_id);
CREATE INDEX idx_documents_folder    ON documents(folder_id);
CREATE INDEX idx_documents_pinned_ts ON documents(pinned DESC, updated_at DESC);
CREATE INDEX idx_pages_doc_pos       ON pages(document_id, position ASC);
CREATE INDEX idx_pages_ocr           ON pages(ocr_text);
