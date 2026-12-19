import { spawnSync } from 'node:child_process';
const npm = process.platform === 'win32' ? 'npm.cmd' : 'npm';
function run(command, args, env = process.env) {
  const result = spawnSync(command, args, { stdio: 'inherit', env, shell: process.platform === 'win32' });
  if (result.status !== 0) process.exit(result.status || 1);
}
if (!process.env.DATABASE_URL) {
  console.error('Set DATABASE_URL to the PostgreSQL connection string in Vercel Project Settings before deploying.');
  process.exit(1);
}
run(npm, ['--prefix', 'backend', 'run', 'build']);
run(process.execPath, ['backend/dist/migrate.js']);
run(npm, ['--prefix', 'web', 'run', 'build'], { ...process.env, VITE_API_MODE: 'true' });
