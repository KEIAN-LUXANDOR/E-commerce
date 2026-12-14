-- V25: promotional banners on the home page
CREATE TABLE banners (
    id          UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    title       VARCHAR(120)  NOT NULL,
    text        VARCHAR(300)  NOT NULL DEFAULT '',
    cta_label   VARCHAR(40)   NOT NULL,
    cta_href    VARCHAR(500)  NOT NULL CHECK (cta_href ~ '^(/|https://)'),
    image_url   VARCHAR(1000),
    shape       VARCHAR(10)   CHECK (shape IN ('ROUND','CUSHION','EMERALD','PEAR','ASSCHER',
                                               'PRINCESS','OVAL','HEART','MARQUISE','RADIANT')),
    starts_at   TIMESTAMPTZ   NOT NULL,
    ends_at     TIMESTAMPTZ   NOT NULL,
    sort_order  INT           NOT NULL DEFAULT 0,
    active      BOOLEAN       NOT NULL DEFAULT true,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT banners_dates_chk CHECK (ends_at > starts_at)
);

CREATE INDEX banners_live_idx ON banners (starts_at, ends_at) WHERE active;
