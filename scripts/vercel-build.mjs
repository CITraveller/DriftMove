import { spawnSync } from 'node:child_process';
const npm = process.platform === 'win32' ? 'npm.cmd' : 'npm';
function run(command, args, env = process.env) {
  const result = spawnSync(command, args, { stdio: 'inherit', env, shell: process.platform === 'win32' });
  if (result.status !== 0) process.exit(result.status || 1);
}
if (!process.env.DATABASE_URL) {
  console.error('DATABASE_URL is required for deployment.');
  process.exit(1);
}
run(npm, ['--prefix', 'backend', 'run', 'build']);
if (process.env.RUN_MIGRATIONS === 'true') run(process.execPath, ['backend/dist/migrate.js']);
else {
  console.error('RUN_MIGRATIONS=true is required for a deployment with a prepared database.');
  process.exit(1);
}
run(npm, ['--prefix', 'web', 'run', 'build'], {
  ...process.env, VITE_API_MODE: 'true'
});
