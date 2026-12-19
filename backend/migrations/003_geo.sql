CREATE TABLE IF NOT EXISTS geo_cache (
  key text PRIMARY KEY,
  value jsonb NOT NULL,
  expires_at timestamptz NOT NULL
);
CREATE INDEX IF NOT EXISTS geo_cache_expiry_idx ON geo_cache(expires_at);
CREATE TABLE IF NOT EXISTS geo_provider_clock (
  provider text PRIMARY KEY,
  next_at timestamptz NOT NULL
);
ALTER TABLE trip_stops ADD COLUMN IF NOT EXISTS lat double precision;
ALTER TABLE trip_stops ADD COLUMN IF NOT EXISTS lng double precision;
CREATE INDEX IF NOT EXISTS trips_status_idx ON trips(status);
CREATE INDEX IF NOT EXISTS wallets_transactions_wallet_idx ON wallet_transactions(wallet_id);
