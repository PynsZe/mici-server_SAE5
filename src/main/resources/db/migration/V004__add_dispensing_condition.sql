-- V004: conditions of prescription and dispensing of the medicinal products (BDPM file CIS_CPD_bdpm.txt).
-- Kept as the source writes them, one row per condition; a product without condition has no row.

CREATE TABLE dispensing_condition (
    product_id BIGINT      NOT NULL REFERENCES medicinal_product (id),
    label      TEXT        NOT NULL CHECK (label <> ''),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (product_id, label)
);
