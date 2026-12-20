-- V003: therapeutic classes kept by the team (the BDPM gives no label for the ATC codes).
-- A product takes the class whose atc_prefix is the longest start of its ATC code; without one, it shows no class.
-- Prefixes checked on the WHO ATC index (https://atcddd.fhi.no/atc_ddd_index/), list validated by the PO (#50).

CREATE TABLE atc_class (
    atc_prefix    TEXT        PRIMARY KEY CHECK (atc_prefix ~ '^[A-Z]([0-9]{2}([A-Z]([A-Z]([0-9]{2})?)?)?)?$'),
    label         TEXT        NOT NULL CHECK (label <> ''),
    is_biotherapy BOOLEAN     NOT NULL DEFAULT false,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO atc_class (atc_prefix, label, is_biotherapy) VALUES
    ('A07EC',   'Aminosalicylé',                        false),
    ('A07EA',   'Corticoïde à action intestinale',      false),
    ('H02AB',   'Corticoïde',                           false),
    ('L04AX01', 'Immunosuppresseur (thiopurine)',       false),
    ('L01BB02', 'Immunosuppresseur (thiopurine)',       false),
    ('L04AX03', 'Immunosuppresseur (méthotrexate)',     false),
    ('L04AD',   'Immunosuppresseur (anticalcineurine)', false),
    ('L04AB',   'Anti-TNF alpha',                       true),
    ('L04AC',   'Anti-interleukine',                    true),
    ('L04AG',   'Anticorps monoclonal',                 true),
    ('L04AG03', 'Anti-intégrine',                       true),
    ('L04AG05', 'Anti-intégrine',                       true),
    ('L04AF',   'Inhibiteur de JAK',                    false),
    ('L04AE',   'Modulateur des récepteurs S1P',        false),
    ('N02A',    'Antalgique',                           false),
    ('N02B',    'Antalgique',                           false),
    ('A07DA',   'Antidiarrhéique',                      false),
    ('B03A',    'Fer',                                  false),
    ('A03A',    'Antispasmodique',                      false),
    ('A03BB',   'Antispasmodique',                      false);
