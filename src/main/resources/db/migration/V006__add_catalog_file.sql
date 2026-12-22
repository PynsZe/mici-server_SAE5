CREATE TABLE catalog_file (
    name                TEXT        NOT NULL CHECK (name IN ('catalog', 'availability')),
    version             BIGINT      NOT NULL REFERENCES catalog_import (id),
    size_bytes          BIGINT      NOT NULL CHECK (size_bytes > 0),
    sha256              TEXT        NOT NULL CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    content_fingerprint TEXT        NOT NULL CHECK (content_fingerprint ~ '^[0-9a-f]{64}$'),
    source_updated_on   DATE,
    generated_at        TIMESTAMPTZ NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (name, version)
);

CREATE TRIGGER trg_catalog_file_updated_at
    BEFORE UPDATE ON catalog_file
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
