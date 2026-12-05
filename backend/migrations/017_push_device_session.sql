ALTER TABLE push_devices ADD COLUMN IF NOT EXISTS session_family TEXT;
ALTER TABLE push_devices ADD COLUMN IF NOT EXISTS time_zone TEXT;
