CREATE TABLE known_users (
    user_id UUID PRIMARY KEY,
    active BOOLEAN NOT NULL,
    last_event_id BIGINT NOT NULL
);
