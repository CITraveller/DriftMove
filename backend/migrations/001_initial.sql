CREATE TABLE users (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name text NOT NULL,
  role text NOT NULL CHECK (role IN ('SUPER_ADMIN','ADMIN','ONBOARDING_EXEC','PARTNER','CUSTOMER')),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE vehicle_types (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  name text UNIQUE NOT NULL,
  capacity_kg integer NOT NULL,
  dimensions text NOT NULL,
  base_km integer NOT NULL DEFAULT 5,
  base_fare integer NOT NULL,
  per_km_rate integer NOT NULL,
  active boolean NOT NULL DEFAULT true
);
CREATE TABLE partners (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id bigint REFERENCES users(id),
  name text NOT NULL,
  vehicle_type_id bigint REFERENCES vehicle_types(id),
  vehicle_number text NOT NULL,
  kyc_status text NOT NULL DEFAULT 'PENDING' CHECK (kyc_status IN ('PENDING','UNDER_REVIEW','APPROVED','REJECTED')),
  reject_reason text,
  is_online boolean NOT NULL DEFAULT false,
  nearby_only boolean NOT NULL DEFAULT true
);
CREATE TABLE trips (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  customer_id bigint REFERENCES users(id),
  partner_id bigint REFERENCES partners(id),
  vehicle_type_id bigint NOT NULL REFERENCES vehicle_types(id),
  status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','ASSIGNED','IN_TRANSIT','COMPLETED','CANCELLED')),
  fare integer NOT NULL,
  distance_km numeric NOT NULL,
  pickup_time timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE trip_stops (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  trip_id bigint NOT NULL REFERENCES trips(id),
  sequence integer NOT NULL,
  address text NOT NULL,
  UNIQUE(trip_id, sequence)
);
CREATE TABLE wallets (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id bigint UNIQUE REFERENCES users(id),
  balance integer NOT NULL DEFAULT 0,
  locked_min integer NOT NULL DEFAULT 0
);
CREATE TABLE wallet_transactions (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  wallet_id bigint NOT NULL REFERENCES wallets(id),
  type text NOT NULL,
  amount integer NOT NULL,
  balance_after integer NOT NULL,
  reference text UNIQUE,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE audit_logs (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  action text NOT NULL,
  entity text NOT NULL,
  entity_id bigint,
  created_at timestamptz NOT NULL DEFAULT now()
);
INSERT INTO vehicle_types(name,capacity_kg,dimensions,base_fare,per_km_rate) VALUES
 ('3 Wheeler',500,'1.5 × 1.2 × 1.2 m',220,18),
 ('7ft',750,'2.1 × 1.3 × 1.5 m',300,22),
 ('8ft',1000,'2.5 × 1.4 × 1.8 m',420,25),
 ('Pickup/Dost',1250,'2.2 × 1.4 × 1.8 m',480,28),
 ('Tata 407',2500,'3.1 × 1.7 × 1.9 m',650,34),
 ('Motorcycle',20,'0.5 × 0.5 × 0.5 m',100,12),
 ('Mumbai Intercity',3000,'4.0 × 1.8 × 2.0 m',1800,40);
