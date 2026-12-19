import test from 'node:test';
import assert from 'node:assert/strict';
import { calculateFare } from './domain.js';

test('fare includes the base distance and additional kilometres', () => {
  assert.equal(calculateFare(420, 5, 25, 3), 420);
  assert.equal(calculateFare(420, 5, 25, 15), 670);
  assert.equal(calculateFare(420, 5, 25, 15, 2), 790);
});
test('invalid distance and stops are rejected', () => {
  assert.throws(() => calculateFare(420, 5, 25, -1));
  assert.throws(() => calculateFare(420, 5, 25, 10, 0.5));
});
