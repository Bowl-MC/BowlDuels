CREATE TABLE duels (
    id INTEGER PRIMARY KEY,
    a TEXT NOT NULL,
    a_name TEXT NOT NULL,
    b TEXT NOT NULL,
    b_name TEXT NOT NULL,
    kit TEXT,
    bet INTEGER NOT NULL,
    status TEXT NOT NULL,
    arena TEXT,
    winner TEXT,
    reason TEXT,
    ended_at INTEGER
);
CREATE INDEX duels_status ON duels (status);
CREATE TABLE states (
    duel INTEGER NOT NULL,
    player TEXT NOT NULL,
    pre BLOB NOT NULL,
    result BLOB,
    settled INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (duel, player)
);
CREATE INDEX states_player ON states (player, settled);
CREATE TABLE movements (
    id INTEGER PRIMARY KEY,
    duel INTEGER NOT NULL,
    player TEXT NOT NULL,
    name TEXT NOT NULL,
    amount INTEGER NOT NULL,
    before INTEGER NOT NULL,
    state TEXT NOT NULL
);
CREATE INDEX movements_state ON movements (state);
CREATE INDEX movements_duel ON movements (duel);
CREATE TABLE prizes (
    id INTEGER PRIMARY KEY,
    duel INTEGER NOT NULL,
    player TEXT NOT NULL,
    item BLOB NOT NULL
);
CREATE INDEX prizes_player ON prizes (player);
CREATE TABLE dirty_arenas (
    name TEXT PRIMARY KEY
)
