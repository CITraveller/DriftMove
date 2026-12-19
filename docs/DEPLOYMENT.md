# Deployment and testing

The web interface and API deploy together as one Vercel project. Android packages are separate applications.

## Preview environment

1. Create a new, empty PostgreSQL database for testing. Keep the existing database unchanged.
2. Import the GitHub repository into a separate Vercel project using the repository root.
3. Set DATABASE_URL to the new database connection string and RUN_MIGRATIONS to true in that project's environment settings. Set ENABLE_TEST_WALLET to true only for a disposable testing environment.
4. Deploy the upgrade branch. The build applies migrations. Local test seed data is excluded.
5. Create test users in Operations, then select the appropriate account in the Android app. Account selection is intended for controlled testing only.
6. Set DRIFTMOVE_API_URL in GitHub repository variables to the preview URL followed by /api/v1/ before rebuilding Android packages. The default packages point to the existing site.

## Maps

Location search uses Photon, with an explicit Nominatim fallback. Routing uses OSRM. Public services are for development testing and may be unavailable. Configure PHOTON_BASE_URL, NOMINATIM_BASE_URL and OSRM_BASE_URL for dedicated services when needed.

## Android downloads

GitHub Actions builds debug APKs and attaches them to each successful workflow run. See the repository Actions tab and open the latest Build and test run. Download the Customer or Partner artifact and extract its APK.

## Production readiness

Production needs separate database and deployment configuration, real account authentication and access controls, payment integration, document storage, background notifications and release signing. These integrations are incomplete. Test wallet transactions are simulated. Do not use the testing account selector for real customers.

No existing production data is deleted by this process.
