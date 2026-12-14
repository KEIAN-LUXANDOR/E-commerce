-- V20: fancy-colour diamonds (yellow, pink, blue...) and white colours below M (N to Z).
-- A diamond has EITHER a white colour grade (color) OR a fancy colour (fancy_color + fancy_intensity).
-- Lower colours N-Z are graded in ranges ("W-X"); they are stored with "_" ("W_X").

ALTER TABLE diamond_details DROP CONSTRAINT diamond_details_color_check;
ALTER TABLE diamond_details ALTER COLUMN color TYPE VARCHAR(3);
ALTER TABLE diamond_details ALTER COLUMN color DROP NOT NULL;
ALTER TABLE diamond_details ADD CONSTRAINT diamond_details_color_check
    CHECK (color IN ('D','E','F','G','H','I','J','K','L','M','N','O_P','Q_R','S_T','U_V','W_X','Y_Z'));

ALTER TABLE diamond_details
    ADD COLUMN color_type      VARCHAR(5)  NOT NULL DEFAULT 'WHITE' CHECK (color_type IN ('WHITE','FANCY')),
    ADD COLUMN fancy_color     VARCHAR(10) CHECK (fancy_color IN ('YELLOW','PINK','BLUE','GREEN','ORANGE','RED',
                                                                  'PURPLE','VIOLET','BROWN','GRAY','BLACK','WHITE')),
    ADD COLUMN fancy_intensity VARCHAR(15) CHECK (fancy_intensity IN ('FAINT','VERY_LIGHT','LIGHT','FANCY_LIGHT','FANCY',
                                                                      'FANCY_INTENSE','FANCY_VIVID','FANCY_DEEP','FANCY_DARK')),
    -- the secondary tint, e.g. "Pinkish" in "Fancy Vivid Pinkish Orange"
    ADD COLUMN fancy_overtone  VARCHAR(30) CHECK (fancy_overtone ~ '^[A-Za-z ]{2,30}$');

-- White = colour grade only. Fancy = fancy colour + intensity, no colour grade.
ALTER TABLE diamond_details ADD CONSTRAINT diamond_details_colour_kind_chk CHECK (
       (color_type = 'WHITE' AND color IS NOT NULL
            AND fancy_color IS NULL AND fancy_intensity IS NULL AND fancy_overtone IS NULL)
    OR (color_type = 'FANCY' AND color IS NULL
            AND fancy_color IS NOT NULL AND fancy_intensity IS NOT NULL));

CREATE INDEX diamond_details_color_type_fancy_idx ON diamond_details (color_type, fancy_color);