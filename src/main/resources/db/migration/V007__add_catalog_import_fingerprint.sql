-- SHA-256 of the source files, to skip an import when nothing changed
ALTER TABLE catalog_import ADD COLUMN source_fingerprint TEXT CHECK (source_fingerprint ~ '^[0-9a-f]{64}$');
