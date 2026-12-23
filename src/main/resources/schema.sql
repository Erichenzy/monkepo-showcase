CREATE TABLE IF NOT EXISTS demo_players (
    username VARCHAR(24) PRIMARY KEY,
    password_hash VARCHAR(100) NOT NULL,
    token_hash CHAR(64) UNIQUE,
    expires_at BIGINT
);

CREATE TABLE IF NOT EXISTS demo_saves (
    username VARCHAR(24) PRIMARY KEY,
    revision BIGINT NOT NULL,
    pos_x INT NOT NULL,
    pos_y INT NOT NULL,
    step_count BIGINT NOT NULL,
    FOREIGN KEY (username) REFERENCES demo_players(username)
);
