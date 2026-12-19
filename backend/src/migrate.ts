import { readFile, readdir } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { pool } from './db.js';
const dir = fileURLToPath(new URL('../migrations/', import.meta.url));
try {
  await pool.query('CREATE TABLE IF NOT EXISTS schema_migrations (name text PRIMARY KEY, applied_at timestamptz DEFAULT now())');
  for (const name of (await readdir(dir)).filter(n => n.endsWith('.sql')).sort()) {
    if (name === '002_test_data.sql' && (process.env.VERCEL || process.env.INCLUDE_LOCAL_TEST_SEED !== 'true')) continue;
    const client = await pool.connect();
    try {
      await client.query('BEGIN');
      const exists = await client.query('SELECT name FROM schema_migrations WHERE name=$1', [name]);
      if (!exists.rowCount) {
        await client.query(await readFile(new URL('../migrations/' + name, import.meta.url), 'utf8'));
        await client.query('INSERT INTO schema_migrations(name) VALUES ($1)', [name]);
        console.log('Applied', name);
      }
      await client.query('COMMIT');
    } catch (error) {
      await client.query('ROLLBACK');
      throw error;
    } finally { client.release(); }
  }
} finally { await pool.end(); }
