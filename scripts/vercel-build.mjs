import { spawnSync } from 'node:child_process';
const npm = process.platform === 'win32' ? 'npm.cmd' : 'npm';
function run(command, args, env = process.env) {
  const result = spawnSync(command, args, { stdio: 'inherit', env, shell: process.platform === 'win32' });
  if (result.status !== 0) process.exit(result.status || 1);
}
run(npm, ['--prefix', 'backend', 'run', 'build']);
if (process.env.DATABASE_URL) {
  run(process.execPath, ['backend/dist/migrate.js']);
} else {
  console.log('No database configured. Publishing the local-data demo workspace.');
}
run(npm, ['--prefix', 'web', 'run', 'build'], {
  ...process.env, VITE_API_MODE: process.env.DATABASE_URL ? 'true' : 'false'
});
