CREATE TABLE IF NOT EXISTS event_publication (
    id               UUID         NOT NULL PRIMARY KEY,
    listener_id      TEXT         NOT NULL,
    event_type       TEXT         NOT NULL,
    serialized_event TEXT         NOT NULL,
    publication_date TIMESTAMPTZ  NOT NULL,
    completion_date  TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS ix_event_publication_incomplete
    ON event_publication (completion_date, publication_date)
    WHERE completion_date IS NULL;