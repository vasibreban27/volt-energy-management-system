CREATE TABLE devices
(
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name            VARCHAR(100)   NOT NULL,
    description     VARCHAR(1000),
    address         VARCHAR(255),
    max_consumption NUMERIC(12, 3) NOT NULL,
    user_id         UUID,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_devices_name_not_blank
        CHECK (LENGTH(TRIM(name)) > 0),

    CONSTRAINT chk_devices_max_consumption_positive
        CHECK (max_consumption > 0)
);

CREATE INDEX idx_devices_user_id ON devices (user_id);