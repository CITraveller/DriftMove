import { pool } from './db.js';
import { validPoint, distanceKm, withFallback, type Point } from './geo-core.js';
export { validPoint, distanceKm, type Point } from './geo-core.js';

export type Place = { name: string; address: string; lat: number; lng: number; distanceKm?: number };
export type RouteResult = { distanceKm: number; durationSeconds: number; coordinates: number[][] };
export interface GeoProvider {
  search(query: string, bias?: Point): Promise<Place[]>;
  reverse(point: Point): Promise<Place | null>;
  route(points: Point[]): Promise<RouteResult>;
}
const photon = process.env.PHOTON_BASE_URL || 'https://photon.komoot.io';
const nominatim = process.env.NOMINATIM_BASE_URL || 'https://nominatim.openstreetmap.org';
const osrm = process.env.OSRM_BASE_URL || 'https://router.project-osrm.org';
const agent = process.env.GEO_USER_AGENT || 'DriftMove/0.2 (logistics booking testing)';
async function json(url: URL): Promise<any> {
  const response = await fetch(url, { headers: { 'User-Agent': agent, Accept: 'application/json' }, signal: AbortSignal.timeout(9000) });
  if (!response.ok) throw new Error('Location provider unavailable');
  return response.json();
}
async function cached<T>(key: string, fetchValue: () => Promise<T>): Promise<T> {
  const hit = await pool.query('SELECT value FROM geo_cache WHERE key=$1 AND expires_at>now()', [key]);
  if (hit.rowCount) return hit.rows[0].value as T;
  const value = await fetchValue();
  await pool.query("INSERT INTO geo_cache(key,value,expires_at) VALUES ($1,$2,now()+interval '24 hours') ON CONFLICT(key) DO UPDATE SET value=EXCLUDED.value, expires_at=EXCLUDED.expires_at", [key,JSON.stringify(value)]);
  return value;
}
// The public Nominatim service permits deliberate searches, never autocomplete.
// Serialize requests across server instances using the database.
async function nominatimJson(url: URL): Promise<any> {
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    await client.query('SELECT pg_advisory_xact_lock(7140251)');
    await client.query("SELECT pg_sleep(GREATEST(0, EXTRACT(EPOCH FROM (next_at-now())))) FROM geo_provider_clock WHERE provider='nominatim'");
    try { return await json(url); }
    finally {
      await client.query("INSERT INTO geo_provider_clock(provider,next_at) VALUES ('nominatim',clock_timestamp()+interval '1 second') ON CONFLICT(provider) DO UPDATE SET next_at=EXCLUDED.next_at");
      await client.query('COMMIT');
    }
  } catch (error) {
    await client.query('ROLLBACK').catch(() => {});
    throw error;
  } finally { client.release(); }
}
function photonPlace(feature: any, bias?: Point): Place | null {
  const [lng,lat] = feature.geometry?.coordinates || [];
  if (!validPoint({lat,lng})) return null;
  const p = feature.properties || {};
  const address = [p.street,p.housenumber,p.district,p.city || p.county,p.state,p.country].filter(Boolean).join(', ');
  const name = p.name || p.street || p.city || address;
  if (!name) return null;
  return {name, address, lat, lng, ...(bias ? {distanceKm: Math.round(distanceKm(bias,{lat,lng})*10)/10} : {})};
}
export class OpenStreetGeoProvider implements GeoProvider {
  async search(query: string, bias?: Point): Promise<Place[]> {
    return cached('photon:search:'+JSON.stringify([query.toLowerCase(),bias]), async () => {
      const url = new URL('/api',photon);
      url.search = new URLSearchParams({q:query,limit:'8',bbox:'68,7,98,38', ...(bias ? {lat:String(bias.lat),lon:String(bias.lng)} : {})}).toString();
      const data = await json(url);
      return (data.features || []).map((f: any) => photonPlace(f,bias)).filter(Boolean);
    });
  }
  async reverse(point: Point): Promise<Place | null> {
    return cached('photon:reverse:'+JSON.stringify(point), async () => {
      const url = new URL('/reverse',photon);
      url.search = new URLSearchParams({lat:String(point.lat),lon:String(point.lng),limit:'1'}).toString();
      return withFallback(async () => {
        const data = await json(url);
        return data.features?.[0] ? photonPlace(data.features[0]) : null;
      }, async () => {
        console.warn('Using secondary reverse location provider');
        const fallback = new URL('/reverse',nominatim);
        fallback.search = new URLSearchParams({lat:String(point.lat),lon:String(point.lng),format:'jsonv2'}).toString();
        const row = await nominatimJson(fallback);
        return row.display_name ? {...point,name:row.name || row.display_name,address:row.display_name} : null;
      });
    });
  }
  async route(points: Point[]): Promise<RouteResult> {
    if (points.length < 2 || points.length > 7 || !points.every(validPoint)) throw new Error('Invalid route points');
    return cached('osrm:route:'+JSON.stringify(points), async () => {
      const coords = points.map(p => p.lng+','+p.lat).join(';');
      const url = new URL('/route/v1/driving/'+coords,osrm);
      url.search = new URLSearchParams({overview:'full',geometries:'geojson',steps:'false'}).toString();
      const data = await json(url);
      const route = data.routes?.[0];
      if (data.code !== 'Ok' || !route) throw new Error('No driving route found');
      return {distanceKm:route.distance/1000,durationSeconds:route.duration,coordinates:route.geometry.coordinates};
    });
  }
  async searchSubmitted(query: string, bias?: Point): Promise<Place[]> {
    return cached('nominatim:search:'+JSON.stringify([query.toLowerCase(),bias]), async () => {
      const url = new URL('/search',nominatim);
      url.search = new URLSearchParams({q:query,format:'jsonv2',countrycodes:'in',limit:'6'}).toString();
      const rows = await nominatimJson(url);
      return rows.map((r: any) => {
        const point = {lat:Number(r.lat),lng:Number(r.lon)};
        return {...point,name:r.name || r.display_name,address:r.display_name,...(bias ? {distanceKm:Math.round(distanceKm(bias,point)*10)/10} : {})};
      }).filter(validPoint);
    });
  }
}
function createGeoProvider(): GeoProvider {
  const provider = process.env.GEO_PROVIDER || 'openstreet';
  if (provider !== 'openstreet') throw new Error('Unsupported GEO_PROVIDER');
  return new OpenStreetGeoProvider();
}
export const geo: GeoProvider = createGeoProvider();
export const submittedSearch = (query: string, bias?: Point) => (geo as OpenStreetGeoProvider).searchSubmitted(query,bias);

