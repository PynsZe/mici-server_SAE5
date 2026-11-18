-- V001 : catalogue public de médicaments (aucune donnée de santé, aucun compte).
-- Source initiale : BDPM. Les valeurs de statut sont stockées telles que publiées par la source.

CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS unaccent;

-- Défini UNE fois, réutilisé par les triggers.
CREATE FUNCTION set_updated_at() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END;
$$;

-- unaccent() n'est pas IMMUTABLE : wrapper nécessaire pour l'utiliser dans un index.
CREATE FUNCTION immutable_unaccent(text) RETURNS text
LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT
AS $$ SELECT public.unaccent('public.unaccent', $1) $$;

-- ---------------------------------------------------------------------------
-- Imports : traçabilité + date de mise à jour de la source (mention obligatoire, licence)
-- ---------------------------------------------------------------------------
CREATE TABLE catalogue_import (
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
CREATE TRIGGER trg_catalogue_import_updated_at
    BEFORE UPDATE ON catalogue_import
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Substances actives
-- ---------------------------------------------------------------------------
CREATE TABLE substance (
    id             BIGSERIAL   PRIMARY KEY,
    substance_code TEXT        NOT NULL UNIQUE CHECK (substance_code <> ''),
    name           TEXT        NOT NULL CHECK (name <> ''),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_substance_name_trgm
    ON substance USING gin (immutable_unaccent(lower(name)) gin_trgm_ops);
CREATE TRIGGER trg_substance_updated_at
    BEFORE UPDATE ON substance
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Spécialités (CIS)
-- withdrawn_at : la ligne n'est jamais supprimée ; elle est marquée quand la source ne la publie plus.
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
    last_seen_import_id  BIGINT      NOT NULL REFERENCES catalogue_import (id),
    withdrawn_at         TIMESTAMPTZ,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_medicinal_product_name_trgm
    ON medicinal_product USING gin (immutable_unaccent(lower(name)) gin_trgm_ops);
CREATE INDEX idx_medicinal_product_last_seen_import ON medicinal_product (last_seen_import_id);
CREATE TRIGGER trg_medicinal_product_updated_at
    BEFORE UPDATE ON medicinal_product
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Présentations (CIP) : prix et remboursement.
-- Prix/taux NULL = absent de la source (ex. dispensation hospitalière).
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
    last_seen_import_id        BIGINT       NOT NULL REFERENCES catalogue_import (id),
    withdrawn_at               TIMESTAMPTZ,
    created_at                 TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at                 TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_product_presentation_product ON product_presentation (product_id);
CREATE TRIGGER trg_product_presentation_updated_at
    BEFORE UPDATE ON product_presentation
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Composition : substances d'une spécialité
-- nature : SA = substance active, FT = fraction thérapeutique
-- ---------------------------------------------------------------------------
CREATE TABLE product_substance (
    id                     BIGSERIAL   PRIMARY KEY,
    product_id             BIGINT      NOT NULL REFERENCES medicinal_product (id),
    substance_id           BIGINT      NOT NULL REFERENCES substance (id),
    pharmaceutical_element TEXT        NOT NULL,
    nature                 TEXT        NOT NULL CHECK (nature IN ('SA', 'FT')),
    dosage                 TEXT,
    dosage_reference       TEXT,
    link_number            SMALLINT,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_product_substance
    ON product_substance (product_id, substance_id, pharmaceutical_element, nature);
CREATE INDEX idx_product_substance_substance ON product_substance (substance_id);

-- ---------------------------------------------------------------------------
-- Excipients : vide en attendant le spike (la composition BDPM ne les liste probablement pas)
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
-- Groupes génériques
-- generic_type (BDPM, à confirmer au spike) : 0 princeps, 1 générique, 2..4 variantes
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
-- Interactions substance–substance : VIDE pour le moment (surement inutilisable comme plus aucune source n'existe)
-- Paire canonique (substance_a_id < substance_b_id) : l'import doit ordonner les identifiants.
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
