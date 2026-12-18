CREATE TABLE device_owners (
    user_id UUID PRIMARY KEY,
    deleted BOOLEAN NOT NULL DEFAULT FALSE
);
