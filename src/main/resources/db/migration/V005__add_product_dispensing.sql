-- V005: dispensing of the medicinal products, deduced at import from their conditions (table dispensing_condition).
-- What the medication sheet shows under « Délivrance »; a product without condition has no row.

CREATE TABLE product_dispensing (
    product_id        BIGINT      PRIMARY KEY REFERENCES medicinal_product (id),
    hospital_only     BOOLEAN     NOT NULL,
    prescription_only BOOLEAN     NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);
