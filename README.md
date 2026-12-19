# DriftMove

DriftMove is a logistics booking workspace with a React operations console, a PostgreSQL-backed API and two native Kotlin/Jetpack Compose Android projects. The supplied logo and vehicle artwork are included in the interface.

## Shared live testing

For Vercel, follow [the Vercel deployment guide](docs/VERCEL.md). The root configuration builds the console and API together and runs PostgreSQL migrations.

An alternative Dockerfile and Render Blueprint are included. In the [Render dashboard](https://dashboard.render.com/), create a Blueprint from [CITraveller/DriftMove](https://github.com/CITraveller/DriftMove). Review the resource plans before creating them. The included plan uses free instances, whose database expires after 30 days.

After deployment, open the web service URL. The operations, customer and partner workspaces share the PostgreSQL test data. The web workspace refreshes periodically. On either Android app, open **Profile**, enter the web service HTTPS URL and select **Connect to test server**.

This environment is for synthetic testing only. Wallets and cashouts are simulated. Account access controls, real payments, document uploads, live maps and notifications are not implemented. Do not enter personal, banking or payment information. The public test API is not suitable for production use.

## Preview the web workspace

From the repository root run

```powershell
cd web
npm install
npm run dev
```

Open the URL printed by Vite. The default workspace uses example records saved in the current browser. Switch between Operations, Customer and Partner in the sidebar. Settings includes theme selection and a reset for the local records.

The demo supports booking with scheduled pickups and stop addresses, fare estimates, booking status changes, partner onboarding and review, trip assignment, CSV export, and simulated wallet actions. The example chart is illustrative. Wallet actions do not move money.

## Run the API

Install Node.js 22 or newer and PostgreSQL 16. Copy `backend/.env.example` to `backend/.env` and set the database connection to your local database.

```powershell
cd backend
npm install
npm run migrate
npm run dev
```

The API listens on port 4000 by default. Migrations create the tables and seed vehicle types. To use the API from the web workspace, set `VITE_API_MODE=true` in `web/.env.local` and restart Vite. Its development proxy forwards `/api` to port 4000. The API-backed workspace starts with an empty trip and partner list. User management and wallet actions remain local demonstrations.

Docker Compose is also available. Create a root `.env` with `POSTGRES_PASSWORD` and `CONTAINER_DATABASE_URL` pointing to the `postgres` service. Then run `docker compose up --build`. The password in the connection URL must match the database password.

## Android

Installable offline demo builds are in `artifacts/DriftMove-Customer-Demo.apk` and `artifacts/DriftMove-Partner-Demo.apk` when supplied. They require Android 8 or newer and keep their example records on the device. The two apps maintain separate local data.

Open `android-customer` or `android-partner` as a separate project in Android Studio. The projects require JDK 17, Android SDK 35 and Gradle 8.9. Both use the shared source in `mobile-shared`.

Set the Gradle property `apiUrl` to a reachable HTTPS API base URL ending in `/api/v1/`. For example, use `-PapiUrl=https://your-host/api/v1/` when building. The default build runs in local demo mode. API builds load vehicles and trips through Retrofit and cache vehicles in Room. The partner pickup screen uses a partner ID for the current assignment demonstration.

## Verification

```powershell
cd web
npm run build
cd ../backend
npm run build
npm test
```

## Scope and limitations

This is a development foundation. The web workspace is fully usable with local demonstration data. API-backed booking, partner review and assignment require PostgreSQL. Account sign-in and role enforcement, document storage, actual payments and withdrawals, live location, maps, notifications and background processing remain unimplemented. The Android wallet and account onboarding screens are placeholders. The API has no account access controls and must remain in a local development environment. It is unsuitable for public deployment or real personal or financial data.

See [decisions](docs/DECISIONS.md), [API specification](docs/openapi.yaml) and [database relationships](docs/ERD.md).
