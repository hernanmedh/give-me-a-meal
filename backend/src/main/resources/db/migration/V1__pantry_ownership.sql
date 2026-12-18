CREATE TABLE pantry_owner (
    id UUID PRIMARY KEY,
    issuer TEXT NOT NULL,
    subject TEXT NOT NULL,
    UNIQUE (issuer, subject)
);

CREATE TABLE pantry (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL UNIQUE REFERENCES pantry_owner (id),
    time_zone TEXT NOT NULL DEFAULT 'UTC',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
