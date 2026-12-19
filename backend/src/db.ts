import 'dotenv/config';
import pg from 'pg';
if (!process.env.DATABASE_URL) throw new Error('Set DATABASE_URL before starting the API.');
export const pool = new pg.Pool({ connectionString: process.env.DATABASE_URL });
