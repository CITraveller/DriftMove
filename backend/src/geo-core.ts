export type Point = { lat: number; lng: number };
export function validPoint(p: Point): boolean {
  return Number.isFinite(p.lat) && Number.isFinite(p.lng) && Math.abs(p.lat) <= 90 && Math.abs(p.lng) <= 180;
}
export function distanceKm(a: Point, b: Point): number {
  const rad = (v: number) => v * Math.PI / 180;
  const x = Math.sin(rad(b.lat-a.lat)/2)**2 + Math.cos(rad(a.lat))*Math.cos(rad(b.lat))*Math.sin(rad(b.lng-a.lng)/2)**2;
  return 6371 * 2 * Math.atan2(Math.sqrt(x), Math.sqrt(Math.max(0,1-x)));
}
export async function withFallback<T>(primary: () => Promise<T | null>, fallback: () => Promise<T | null>): Promise<T | null> {
  try {
    const result = await primary();
    if (result !== null) return result;
  } catch { /* Try the secondary provider. */ }
  return fallback();
}
