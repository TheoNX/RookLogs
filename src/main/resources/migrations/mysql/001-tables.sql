-- The tables of Rook and Polar are the same.
-- The collation compares by character, so that upper and lower case differ as in the other databases.

CREATE TABLE IF NOT EXISTS rooklogs_player (
    uuid BINARY(16) NOT NULL PRIMARY KEY,
    name VARCHAR(32) NOT NULL,
    name_lower VARCHAR(32) NOT NULL,
    last_seen BIGINT NOT NULL,
    INDEX rooklogs_player_name (name_lower)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_bin;

CREATE TABLE IF NOT EXISTS rooklogs_server (
    id INT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(64) NOT NULL UNIQUE
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_bin;

CREATE TABLE IF NOT EXISTS rooklogs_rook_check (
    id INT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    check_key VARCHAR(128) NOT NULL,
    type VARCHAR(32) NOT NULL,
    name VARCHAR(128) NOT NULL,
    UNIQUE (check_key, type)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_bin;

CREATE TABLE IF NOT EXISTS rooklogs_polar_check (
    id INT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    check_key VARCHAR(128) NOT NULL,
    type VARCHAR(32) NOT NULL,
    name VARCHAR(128) NOT NULL,
    UNIQUE (check_key, type)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_bin;

CREATE TABLE IF NOT EXISTS rooklogs_rook_flag (
    player BINARY(16) NOT NULL,
    created_at BIGINT NOT NULL,
    id BINARY(16) NOT NULL,
    server_id INT NOT NULL,
    check_id INT NOT NULL,
    kind VARCHAR(16) NOT NULL,
    level DOUBLE,
    count INT NOT NULL,
    alerted BOOLEAN NOT NULL,
    reason VARCHAR(255),
    details VARCHAR(1024),
    client_version VARCHAR(32),
    client_brand VARCHAR(64),
    ping INT,
    PRIMARY KEY (player, created_at, id),
    INDEX rooklogs_rook_flag_created (created_at)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_bin;

CREATE TABLE IF NOT EXISTS rooklogs_rook_punishment (
    player BINARY(16) NOT NULL,
    created_at BIGINT NOT NULL,
    id BINARY(16) NOT NULL,
    server_id INT NOT NULL,
    kind VARCHAR(16) NOT NULL,
    check_id INT,
    level DOUBLE,
    reason VARCHAR(1024),
    details VARCHAR(1024),
    command VARCHAR(1024),
    source VARCHAR(64),
    issued_by VARCHAR(64),
    duration BIGINT,
    client_version VARCHAR(32),
    client_brand VARCHAR(64),
    ping INT,
    PRIMARY KEY (player, created_at, id),
    INDEX rooklogs_rook_punishment_created (created_at)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_bin;

CREATE TABLE IF NOT EXISTS rooklogs_polar_flag (
    player BINARY(16) NOT NULL,
    created_at BIGINT NOT NULL,
    id BINARY(16) NOT NULL,
    server_id INT NOT NULL,
    check_id INT NOT NULL,
    kind VARCHAR(16) NOT NULL,
    level DOUBLE,
    count INT NOT NULL,
    alerted BOOLEAN NOT NULL,
    reason VARCHAR(255),
    details VARCHAR(1024),
    client_version VARCHAR(32),
    client_brand VARCHAR(64),
    ping INT,
    PRIMARY KEY (player, created_at, id),
    INDEX rooklogs_polar_flag_created (created_at)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_bin;

CREATE TABLE IF NOT EXISTS rooklogs_polar_punishment (
    player BINARY(16) NOT NULL,
    created_at BIGINT NOT NULL,
    id BINARY(16) NOT NULL,
    server_id INT NOT NULL,
    kind VARCHAR(16) NOT NULL,
    check_id INT,
    level DOUBLE,
    reason VARCHAR(1024),
    details VARCHAR(1024),
    command VARCHAR(1024),
    source VARCHAR(64),
    issued_by VARCHAR(64),
    duration BIGINT,
    client_version VARCHAR(32),
    client_brand VARCHAR(64),
    ping INT,
    PRIMARY KEY (player, created_at, id),
    INDEX rooklogs_polar_punishment_created (created_at)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_bin;

CREATE TABLE IF NOT EXISTS rooklogs_webhook_limit (
    webhook_id BIGINT NOT NULL PRIMARY KEY,
    bytes BIGINT NOT NULL,
    learned_at BIGINT NOT NULL
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_bin;
