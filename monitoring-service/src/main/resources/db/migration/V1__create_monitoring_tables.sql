CREATE TABLE monitored_devices (
    id UUID PRIMARY KEY,
    name VARCHAR(100),
    max_consumption NUMERIC(12,3),
    user_id UUID,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_monitored_devices_user_id ON monitored_devices(user_id);

CREATE TABLE energy_readings (
    id UUID PRIMARY KEY,
    device_id UUID NOT NULL REFERENCES monitored_devices(id),
    measured_at TIMESTAMPTZ NOT NULL,
    energy_kwh NUMERIC(14,6) NOT NULL CHECK (energy_kwh >= 0),
    CONSTRAINT uq_energy_reading_device_time UNIQUE (device_id, measured_at)
);
CREATE INDEX idx_energy_readings_device_time ON energy_readings(device_id, measured_at);

CREATE TABLE hourly_consumption (
    id UUID PRIMARY KEY,
    device_id UUID NOT NULL REFERENCES monitored_devices(id),
    hour_start TIMESTAMPTZ NOT NULL,
    energy_kwh NUMERIC(16,6) NOT NULL DEFAULT 0 CHECK (energy_kwh >= 0),
    CONSTRAINT uq_hourly_consumption_device_hour UNIQUE (device_id, hour_start)
);
CREATE INDEX idx_hourly_consumption_device_time ON hourly_consumption(device_id, hour_start);
