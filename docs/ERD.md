# Database relationships

```mermaid
erDiagram
  USERS ||--o| PARTNERS : has
  USERS ||--o| WALLETS : owns
  USERS ||--o{ TRIPS : books
  VEHICLE_TYPES ||--o{ PARTNERS : describes
  VEHICLE_TYPES ||--o{ TRIPS : prices
  PARTNERS ||--o{ TRIPS : assigned
  TRIPS ||--|{ TRIP_STOPS : contains
  WALLETS ||--o{ WALLET_TRANSACTIONS : records
```

The initial migration is in `backend/migrations/001_initial.sql`. Wallet and user tables are foundational and are not yet connected to payment or account flows.
