ALTER TABLE partners ADD COLUMN IF NOT EXISTS nearby_radius_km integer NOT NULL DEFAULT 5;
ALTER TABLE partners ADD COLUMN IF NOT EXISTS last_lat double precision;
ALTER TABLE partners ADD COLUMN IF NOT EXISTS last_lng double precision;
ALTER TABLE partners ADD COLUMN IF NOT EXISTS location_updated_at timestamptz;
