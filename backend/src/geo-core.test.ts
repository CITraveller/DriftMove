import test from 'node:test';
import assert from 'node:assert/strict';
import { distanceKm, validPoint, withFallback } from './geo-core.js';

test('coordinates and distance', () => {
  assert.equal(validPoint({lat: 91,lng: 0}), false);
  assert.equal(validPoint({lat: 18.52,lng: 73.86}), true);
  assert.equal(distanceKm({lat: 0,lng: 0},{lat: 0,lng: 0}), 0);
  assert.ok(Math.abs(distanceKm({lat: 0,lng: 0},{lat: 0,lng: 1}) - 111.2) < 0.2);
});
test('provider fallback is used on failure or an empty result', async () => {
  assert.equal(await withFallback(async () => 'primary', async () => 'secondary'), 'primary');
  assert.equal(await withFallback(async () => null, async () => 'secondary'), 'secondary');
  assert.equal(await withFallback(async () => { throw Error(); }, async () => 'secondary'), 'secondary');
});
