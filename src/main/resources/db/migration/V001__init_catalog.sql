-- V001: public medicine catalog (no health data, no accounts).
-- Initial source: BDPM. Status columns hold normalized codes (mapped at import time); unknown source values are rejected.

CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;
CREATE EXTENSION IF NOT EXISTS unaccent WITH SCHEMA public;

-- Defined ONCE, reused by triggers.
CREATE FUNCTION set_updated_at() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END;
$$;

-- unaccent() is not IMMUTABLE: a wrapper is required to use it in an index.
CREATE FUNCTION immutable_unaccent(text) RETURNS text
LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT
AS $$ SELECT public.unaccent('public.unaccent'::regdictionary, $1) $$;

-- ---------------------------------------------------------------------------
-- Imports: traceability + source update date (attribution required by the licence)
-- ---------------------------------------------------------------------------
CREATE TABLE catalog_import (
    id                BIGSERIAL   PRIMARY KEY,
    source            TEXT        NOT NULL CHECK (source <> ''),
    source_updated_on DATE,
    status            TEXT        NOT NULL DEFAULT 'running'
                                  CHECK (status IN ('running', 'succeeded', 'failed')),
    error_message     TEXT,
    started_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    finished_at       TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (finished_at IS NULL OR finished_at >= started_at)
);
CREATE TRIGGER trg_catalog_import_updated_at
    BEFORE UPDATE ON catalog_import
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Active substances
-- ---------------------------------------------------------------------------
CREATE TABLE substance (
    id             BIGSERIAL   PRIMARY KEY,
    substance_code TEXT        NOT NULL UNIQUE CHECK (substance_code <> ''),
    name           TEXT        NOT NULL CHECK (name <> ''),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_substance_name_trgm
    ON substance USING gin (immutable_unaccent(lower(name)) public.gin_trgm_ops);
CREATE TRIGGER trg_substance_updated_at
    BEFORE UPDATE ON substance
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Medicinal products (CIS)
-- withdrawn_at: the row is never deleted; it is flagged when the source stops publishing it.
-- ---------------------------------------------------------------------------
CREATE TABLE medicinal_product (
    id                   BIGSERIAL   PRIMARY KEY,
    cis_code             TEXT        NOT NULL UNIQUE CHECK (cis_code ~ '^[0-9]{8}$'),
    name                 TEXT        NOT NULL CHECK (name <> ''),
    pharmaceutical_form  TEXT,
    administration_routes TEXT[]     NOT NULL DEFAULT '{}',
    authorization_status TEXT        NOT NULL CHECK (authorization_status IN ('active', 'abrogated', 'suspended', 'withdrawn', 'archived')),
    marketing_status     TEXT        NOT NULL CHECK (marketing_status IN ('marketed', 'not_marketed')),
    authorization_date   DATE,
    last_seen_import_id  BIGINT      NOT NULL REFERENCES catalog_import (id),
    withdrawn_at         TIMESTAMPTZ,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_medicinal_product_name_trgm
    ON medicinal_product USING gin (immutable_unaccent(lower(name)) public.gin_trgm_ops);
CREATE INDEX idx_medicinal_product_last_seen_import ON medicinal_product (last_seen_import_id);
CREATE TRIGGER trg_medicinal_product_updated_at
    BEFORE UPDATE ON medicinal_product
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Presentations (CIP): price and reimbursement.
-- NULL price/rate = absent from the source (e.g. hospital dispensing).
-- ---------------------------------------------------------------------------
CREATE TABLE product_presentation (
    id                         BIGSERIAL    PRIMARY KEY,
    product_id                 BIGINT       NOT NULL REFERENCES medicinal_product (id),
    cip13                      TEXT         NOT NULL UNIQUE CHECK (cip13 ~ '^[0-9]{13}$'),
    cip7                       TEXT         CHECK (cip7 ~ '^[0-9]{7}$'),
    label                      TEXT         NOT NULL CHECK (label <> ''),
    marketing_status           TEXT         NOT NULL CHECK (marketing_status IN ('declared', 'discontinued', 'suspended', 'resumed')),
    reimbursement_rate_percent SMALLINT     CHECK (reimbursement_rate_percent BETWEEN 0 AND 100),
    price_eur                  NUMERIC(10, 2) CHECK (price_eur >= 0),
    price_with_fees_eur        NUMERIC(10, 2) CHECK (price_with_fees_eur >= 0),
    dispensing_fee_eur         NUMERIC(10, 2) CHECK (dispensing_fee_eur >= 0),
    last_seen_import_id        BIGINT       NOT NULL REFERENCES catalog_import (id),
    withdrawn_at               TIMESTAMPTZ,
    created_at                 TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at                 TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_product_presentation_product ON product_presentation (product_id);
CREATE TRIGGER trg_product_presentation_updated_at
    BEFORE UPDATE ON product_presentation
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Composition: substances of a product
-- nature: SA = active substance, FT = therapeutic fraction
-- Key: (product, element, substance, link_number). The same substance can appear twice in one element
-- with two dosages, each with its own link_number (see data-model.md).
-- ---------------------------------------------------------------------------
CREATE TABLE product_substance (
    id                     BIGSERIAL   PRIMARY KEY,
    product_id             BIGINT      NOT NULL REFERENCES medicinal_product (id),
    substance_id           BIGINT      NOT NULL REFERENCES substance (id),
    pharmaceutical_element TEXT        NOT NULL,
    nature                 TEXT        NOT NULL CHECK (nature IN ('SA', 'FT')),
    dosage                 TEXT,
    dosage_reference       TEXT,
    link_number            SMALLINT    NOT NULL,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_product_substance
    ON product_substance (product_id, pharmaceutical_element, substance_id, link_number);
CREATE INDEX idx_product_substance_substance ON product_substance (substance_id);

-- ---------------------------------------------------------------------------
-- Excipients: empty until the spike (BDPM composition probably does not list them)
-- ---------------------------------------------------------------------------
CREATE TABLE excipient (
    id         BIGSERIAL   PRIMARY KEY,
    name       TEXT        NOT NULL UNIQUE CHECK (name <> ''),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TRIGGER trg_excipient_updated_at
    BEFORE UPDATE ON excipient
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE product_excipient (
    product_id   BIGINT      NOT NULL REFERENCES medicinal_product (id),
    excipient_id BIGINT      NOT NULL REFERENCES excipient (id),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (product_id, excipient_id)
);
CREATE INDEX idx_product_excipient_excipient ON product_excipient (excipient_id);

-- ---------------------------------------------------------------------------
-- Generic groups
-- generic_type (BDPM, to be confirmed at the spike): 0 princeps, 1 generic, 2..4 variants
-- ---------------------------------------------------------------------------
CREATE TABLE generic_group (
    id         BIGSERIAL   PRIMARY KEY,
    group_code TEXT        NOT NULL UNIQUE CHECK (group_code <> ''),
    label      TEXT        NOT NULL CHECK (label <> ''),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TRIGGER trg_generic_group_updated_at
    BEFORE UPDATE ON generic_group
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE generic_group_member (
    group_id     BIGINT      NOT NULL REFERENCES generic_group (id),
    product_id   BIGINT      NOT NULL REFERENCES medicinal_product (id),
    generic_type SMALLINT    NOT NULL CHECK (generic_type BETWEEN 0 AND 4),
    sort_order   INTEGER,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (group_id, product_id)
);
CREATE INDEX idx_generic_group_member_product ON generic_group_member (product_id);

-- ---------------------------------------------------------------------------
-- Substance-substance interactions: EMPTY for now (probably unusable, no source exists anymore)
-- Canonical pair (substance_a_id < substance_b_id): the import must order the IDs.
-- ---------------------------------------------------------------------------
CREATE TABLE interaction (
    id             BIGSERIAL   PRIMARY KEY,
    substance_a_id BIGINT      NOT NULL REFERENCES substance (id),
    substance_b_id BIGINT      NOT NULL REFERENCES substance (id),
    severity       TEXT        NOT NULL
                               CHECK (severity IN ('contraindicated', 'not_recommended', 'precaution', 'consider')),
    description    TEXT        NOT NULL CHECK (description <> ''),
    source         TEXT        NOT NULL CHECK (source <> ''),
    source_ref     TEXT,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (substance_a_id < substance_b_id)
);
CREATE UNIQUE INDEX uq_interaction_pair_source
    ON interaction (substance_a_id, substance_b_id, source);
CREATE INDEX idx_interaction_substance_b ON interaction (substance_b_id);
CREATE TRIGGER trg_interaction_updated_at
    BEFORE UPDATE ON interaction
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
