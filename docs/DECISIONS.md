# Decisions

- The first runnable experience is a browser workspace with seeded example records. It can optionally use the local API for bookings, partners and trip assignment.
- The web console uses React, Vite, TypeScript, React Router and TanStack Query. The visual workspace is rendered through a shared HTML surface with delegated controls.
- Android projects use separate application IDs and shared native Compose source. Hilt supplies the API and Room database. API addresses are supplied at build time.
- Fare amounts are whole rupees. The initial tariff includes five kilometres and charges ₹60 per additional stop. The API calculates the authoritative booking fare.
- PostgreSQL migrations are applied in filename order and recorded in `schema_migrations`.
- The API is a local development foundation. Account management, real payment processing and location services need further implementation before deployment.
- The visual chart is illustrative. Dashboard counts derive from the currently loaded records.
