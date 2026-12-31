ALTER TABLE duels ADD COLUMN bet_b INTEGER;
CREATE TABLE stakes (
    id INTEGER PRIMARY KEY,
    duel INTEGER NOT NULL,
    player TEXT NOT NULL,
    item BLOB NOT NULL,
    state TEXT NOT NULL
);
CREATE INDEX stakes_duel ON stakes (duel);
CREATE INDEX stakes_state ON stakes (state)
