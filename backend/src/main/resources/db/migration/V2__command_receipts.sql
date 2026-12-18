CREATE TABLE pantry_command_receipt (
    pantry_id UUID NOT NULL REFERENCES pantry (id),
    command_id UUID NOT NULL,
    fingerprint BYTEA NOT NULL CHECK (octet_length(fingerprint) = 32),
    response_status INTEGER NOT NULL CHECK (response_status BETWEEN 200 AND 299),
    response_body TEXT NOT NULL,
    PRIMARY KEY (pantry_id, command_id)
);
