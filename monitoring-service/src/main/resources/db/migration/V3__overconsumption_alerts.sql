CREATE TABLE overconsumption_alerts (
    id UUID PRIMARY KEY,
    device_id UUID NOT NULL REFERENCES monitored_devices(id),
    user_id UUID NOT NULL,
    hour_start TIMESTAMPTZ NOT NULL,
    energy_kwh NUMERIC(16,6) NOT NULL,
    threshold_kwh NUMERIC(12,3) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMPTZ,
    CONSTRAINT uq_overconsumption_device_hour UNIQUE (device_id, hour_start)
);

CREATE INDEX idx_overconsumption_unpublished
    ON overconsumption_alerts (created_at) WHERE published_at IS NULL;
CREATE INDEX idx_overconsumption_user_created
    ON overconsumption_alerts (user_id, created_at DESC);
