-- The tables of Rook and Polar are the same.
-- SQLite has no length of a text, RookLogs cuts it.

CREATE TABLE IF NOT EXISTS rooklogs_player (
    uuid BLOB NOT NULL PRIMARY KEY,
    name TEXT NOT NULL,
    name_lower TEXT NOT NULL,
    last_seen INTEGER NOT NULL
) WITHOUT ROWID;

CREATE INDEX IF NOT EXISTS rooklogs_player_name ON rooklogs_player (name_lower);

CREATE TABLE IF NOT EXISTS rooklogs_server (
    id INTEGER PRIMARY KEY,
    name TEXT NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS rooklogs_rook_check (
    id INTEGER PRIMARY KEY,
    check_key TEXT NOT NULL,
    type TEXT NOT NULL,
    name TEXT NOT NULL,
    UNIQUE (check_key, type)
);

CREATE TABLE IF NOT EXISTS rooklogs_polar_check (
    id INTEGER PRIMARY KEY,
    check_key TEXT NOT NULL,
    type TEXT NOT NULL,
    name TEXT NOT NULL,
    UNIQUE (check_key, type)
);

CREATE TABLE IF NOT EXISTS rooklogs_rook_flag (
    player BLOB NOT NULL,
    created_at INTEGER NOT NULL,
    id BLOB NOT NULL,
    server_id INTEGER NOT NULL,
    check_id INTEGER NOT NULL,
    kind TEXT NOT NULL,
    level REAL,
    count INTEGER NOT NULL,
    alerted INTEGER NOT NULL,
    reason TEXT,
    details TEXT,
    client_version TEXT,
    client_brand TEXT,
    ping INTEGER,
    PRIMARY KEY (player, created_at, id)
) WITHOUT ROWID;

CREATE INDEX IF NOT EXISTS rooklogs_rook_flag_created ON rooklogs_rook_flag (created_at);

CREATE TABLE IF NOT EXISTS rooklogs_rook_punishment (
    player BLOB NOT NULL,
    created_at INTEGER NOT NULL,
    id BLOB NOT NULL,
    server_id INTEGER NOT NULL,
    kind TEXT NOT NULL,
    check_id INTEGER,
    level REAL,
    reason TEXT,
    details TEXT,
    command TEXT,
    source TEXT,
    issued_by TEXT,
    duration INTEGER,
    client_version TEXT,
    client_brand TEXT,
    ping INTEGER,
    PRIMARY KEY (player, created_at, id)
) WITHOUT ROWID;

CREATE INDEX IF NOT EXISTS rooklogs_rook_punishment_created ON rooklogs_rook_punishment (created_at);

CREATE TABLE IF NOT EXISTS rooklogs_polar_flag (
    player BLOB NOT NULL,
    created_at INTEGER NOT NULL,
    id BLOB NOT NULL,
    server_id INTEGER NOT NULL,
    check_id INTEGER NOT NULL,
    kind TEXT NOT NULL,
    level REAL,
    count INTEGER NOT NULL,
    alerted INTEGER NOT NULL,
    reason TEXT,
    details TEXT,
    client_version TEXT,
    client_brand TEXT,
    ping INTEGER,
    PRIMARY KEY (player, created_at, id)
) WITHOUT ROWID;

CREATE INDEX IF NOT EXISTS rooklogs_polar_flag_created ON rooklogs_polar_flag (created_at);

CREATE TABLE IF NOT EXISTS rooklogs_polar_punishment (
    player BLOB NOT NULL,
    created_at INTEGER NOT NULL,
    id BLOB NOT NULL,
    server_id INTEGER NOT NULL,
    kind TEXT NOT NULL,
    check_id INTEGER,
    level REAL,
    reason TEXT,
    details TEXT,
    command TEXT,
    source TEXT,
    issued_by TEXT,
    duration INTEGER,
    client_version TEXT,
    client_brand TEXT,
    ping INTEGER,
    PRIMARY KEY (player, created_at, id)
) WITHOUT ROWID;

CREATE INDEX IF NOT EXISTS rooklogs_polar_punishment_created ON rooklogs_polar_punishment (created_at);

CREATE TABLE IF NOT EXISTS rooklogs_webhook_limit (
    webhook_id INTEGER NOT NULL PRIMARY KEY,
    bytes INTEGER NOT NULL,
    learned_at INTEGER NOT NULL
);
