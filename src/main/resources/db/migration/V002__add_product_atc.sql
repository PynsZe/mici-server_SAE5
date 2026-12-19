-- V002: ATC code of the medicinal products (BDPM file CIS_MITM.txt).
-- Only the products of major therapeutic interest have one: about 57 % of the marketed ones.

CREATE TABLE product_atc (
    product_id BIGINT      PRIMARY KEY REFERENCES medicinal_product (id),
    atc_code   TEXT        NOT NULL CHECK (atc_code ~ '^[A-Z][0-9]{2}[A-Z]{2}([0-9]{2})?$'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
