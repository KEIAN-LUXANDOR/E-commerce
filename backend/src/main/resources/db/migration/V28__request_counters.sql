-- V28: "at most N requests per window" counters for public forms (tracking, enquiries, newsletter).
-- Stored in the database so the limits work across restarts and several servers.
CREATE TABLE request_counters (
    counter_key   VARCHAR(320)  PRIMARY KEY,   -- e.g. "track:203.0.113.7"
    window_start  TIMESTAMPTZ   NOT NULL,
    hits          INT           NOT NULL
);

CREATE INDEX request_counters_window_idx ON request_counters (window_start);
