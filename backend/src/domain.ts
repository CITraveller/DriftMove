export function calculateFare(baseFare: number, baseKm: number, perKm: number, distance: number, stops = 0): number {
  if (![baseFare, baseKm, perKm, distance, stops].every(Number.isFinite) ||
      distance < 0 || stops < 0 || !Number.isInteger(stops)) {
    throw new Error('Invalid fare inputs');
  }
  return Math.round(baseFare + Math.max(0, distance - baseKm) * perKm + stops * 60);
}
