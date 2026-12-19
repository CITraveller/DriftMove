# Vercel deployment

The root `vercel.json` builds the web console and exposes the Express API through a Vercel Function. The console uses periodic refreshes to share test data across browsers. The Android apps can connect to the deployed HTTPS URL from **Profile**.

1. Import [CITraveller/DriftMove](https://github.com/CITraveller/DriftMove) as a new project in the [Vercel dashboard](https://vercel.com/new). Use the repository root and the settings from `vercel.json`.
2. Create a PostgreSQL database for testing, for example through the Neon integration in the Vercel Marketplace. Set its connection string as `DATABASE_URL` in the Vercel project environment variables before deploying. Use a separate database for previews if needed.
3. Deploy. The build runs the database migrations and loads example records. Open the generated deployment URL and check `/api/v1/health`.
4. In the customer or partner APK, open **Profile**, enter the deployment URL and select **Connect to test server**.

The hosted API is for synthetic testing only. It has no account access controls or real payment integration. Do not enter personal, banking or payment information. The database is shared by all testers and is writable through the API. Account isolation and production services remain unfinished.

Without `DATABASE_URL`, Vercel publishes the browser-local demo. Add the database variable and redeploy to enable shared data and Android connections.
