import express, { type Request, type Response, type NextFunction } from 'express';
import { createServer } from 'node:http';
import { fileURLToPath } from 'node:url';
import { Server } from 'socket.io';
import { z } from 'zod';
import { pool } from './db.js';
import { calculateFare } from './domain.js';
import { geo, submittedSearch, validPoint, type Point } from './geo.js';
import { distanceKm } from './geo-core.js';

const app = express();
const server = createServer(app);
const io = process.env.VERCEL ? null : new Server(server);
app.use(express.json());
const api = express.Router();
app.use('/api/v1', api);
api.get('/health', (_req, res) => res.json({ status: 'ok' }));
const pointSchema = z.object({ lat: z.number().min(-90).max(90), lng: z.number().min(-180).max(180) });
function queryPoint(lat: unknown, lng: unknown): Point | undefined {
  if (lat === undefined && lng === undefined) return undefined;
  if (lat === '' || lng === '' || lat === undefined || lng === undefined) throw new Error('Invalid coordinates');
  const point = { lat: Number(lat), lng: Number(lng) };
  if (!validPoint(point)) throw new Error('Invalid coordinates');
  return point;
}
api.get('/geo/search', async (req, res) => {
  const q = typeof req.query.q === 'string' ? req.query.q.trim() : '';
  if (q.length < 3 || q.length > 200) { res.status(400).json({ error: 'Enter 3 to 200 characters.' }); return; }
  try {
    const bias = queryPoint(req.query.lat, req.query.lng);
    const rows = req.query.submitted === '1' ? await submittedSearch(q,bias) : await geo.search(q,bias);
    res.json(rows);
  } catch { res.status(503).json({ error: 'Location search is temporarily unavailable. Please retry.' }); }
});
api.get('/geo/reverse', async (req, res) => {
  try {
    const point = queryPoint(req.query.lat, req.query.lng);
    if (!point) { res.status(400).json({ error: 'Coordinates are required.' }); return; }
    res.json(await geo.reverse(point));
  } catch { res.status(503).json({ error: 'Address lookup is temporarily unavailable.' }); }
});
api.get('/geo/route', async (req, res) => {
  try {
    const points = String(req.query.points || '').split(';').map(pair => {
      const [lng,lat] = pair.split(',');
      return queryPoint(lat,lng);
    });
    if (points.length < 2 || points.length > 7 || points.some(p => !p)) {
      res.status(400).json({ error: 'Provide two to seven coordinates.' }); return;
    }
    res.json(await geo.route(points as Point[]));
  } catch { res.status(503).json({ error: 'Driving route unavailable. Please check the addresses and retry.' }); }
});
api.get('/reports/overview', async (_req, res, next) => {
  try {
    const [totals, fleet, days] = await Promise.all([
      pool.query("SELECT count(*)::int AS total, count(*) FILTER (WHERE status IN ('ASSIGNED','IN_TRANSIT'))::int AS active, COALESCE(sum(fare) FILTER (WHERE status='COMPLETED'),0)::bigint AS revenue FROM trips"),
      pool.query("SELECT count(*)::int AS total, count(*) FILTER (WHERE kyc_status='APPROVED')::int AS approved, count(*) FILTER (WHERE kyc_status='UNDER_REVIEW')::int AS review, count(*) FILTER (WHERE kyc_status='REJECTED')::int AS rejected, count(*) FILTER (WHERE is_online)::int AS online FROM partners"),
      pool.query("SELECT d::date::text AS day, count(t.id)::int AS bookings FROM generate_series((now() AT TIME ZONE 'Asia/Kolkata')::date - 6, (now() AT TIME ZONE 'Asia/Kolkata')::date, interval '1 day') d LEFT JOIN trips t ON (t.created_at AT TIME ZONE 'Asia/Kolkata')::date=d::date GROUP BY d ORDER BY d")
    ]);
    res.json({ ...totals.rows[0], ...{ fleet: fleet.rows[0], days: days.rows } });
  } catch (e) { next(e); }
});
api.get('/trips/page', async (req, res, next) => {
  const status = typeof req.query.status === 'string' && ['PENDING','ASSIGNED','IN_TRANSIT','COMPLETED','CANCELLED'].includes(req.query.status) ? req.query.status : null;
  const q = typeof req.query.q === 'string' ? req.query.q.trim().slice(0,100) : '';
  const limit = Math.min(100,Math.max(1,Math.floor(Number(req.query.limit) || 20)));
  const offset = Math.max(0,Math.floor(Number(req.query.offset) || 0));
  const where = "($1::text IS NULL OR t.status=$1) AND ($2='' OR t.id::text ILIKE '%'||$2||'%' OR v.name ILIKE '%'||$2||'%' OR COALESCE(p.name,'') ILIKE '%'||$2||'%' OR EXISTS (SELECT 1 FROM trip_stops s WHERE s.trip_id=t.id AND s.address ILIKE '%'||$2||'%'))";
  const joins = ' FROM trips t JOIN vehicle_types v ON v.id=t.vehicle_type_id LEFT JOIN partners p ON p.id=t.partner_id ';
  try {
    const count = await pool.query('SELECT count(*)::int AS total'+joins+'WHERE '+where,[status,q]);
    const rows = await pool.query("SELECT t.*,v.name AS vehicle,p.name AS partner,(SELECT json_agg(s.address ORDER BY s.sequence) FROM trip_stops s WHERE s.trip_id=t.id) AS stops"+joins+"WHERE "+where+' ORDER BY t.id DESC LIMIT $3 OFFSET $4',[status,q,limit,offset]);
    res.json({ total:count.rows[0].total, rows:rows.rows });
  } catch (e) { next(e); }
});
api.get('/reports/active-locations', async (_req, res, next) => {
  try {
    const result = await pool.query("SELECT t.id,t.status,p.name AS partner,p.last_lat,p.last_lng,p.location_updated_at,(SELECT json_build_object('lat',s.lat,'lng',s.lng) FROM trip_stops s WHERE s.trip_id=t.id ORDER BY s.sequence LIMIT 1) AS pickup FROM trips t LEFT JOIN partners p ON p.id=t.partner_id WHERE t.status IN ('ASSIGNED','IN_TRANSIT') ORDER BY t.id DESC");
    res.json(result.rows);
  } catch (e) { next(e); }
});
api.get('/trips/:id/suggested-partners', async (req, res, next) => {
  try {
    const pickup = (await pool.query('SELECT lat,lng FROM trip_stops WHERE trip_id=$1 ORDER BY sequence LIMIT 1',[req.params.id])).rows[0];
    const trip = (await pool.query('SELECT vehicle_type_id FROM trips WHERE id=$1',[req.params.id])).rows[0];
    if (!trip) { res.status(404).json({ error: 'Trip not found.' }); return; }
    const partners = (await pool.query("SELECT id,name,last_lat,last_lng,location_updated_at FROM partners WHERE kyc_status='APPROVED' AND is_online AND vehicle_type_id=$1",[trip.vehicle_type_id])).rows;
    const rows = partners.map(p => ({
      id:p.id, name:p.name, locationUpdatedAt:p.location_updated_at,
      distanceKm: pickup?.lat != null && pickup?.lng != null && p.last_lat != null && p.last_lng != null
        ? Math.round(distanceKm(pickup,{lat:p.last_lat,lng:p.last_lng})*10)/10 : null
    })).sort((a,b) => (a.distanceKm ?? Infinity) - (b.distanceKm ?? Infinity));
    res.json(rows);
  } catch (e) { next(e); }
});
api.get('/vehicles', async (_req, res, next) => {
  try { res.json((await pool.query('SELECT * FROM vehicle_types WHERE active ORDER BY base_fare')).rows); }
  catch (e) { next(e); }
});
api.get('/trips', async (req, res, next) => {
  try {
    const limit = Math.min(100, Math.max(1, Number(req.query.limit) || 30));
    const offset = Math.max(0, Number(req.query.offset) || 0);
    const result = await pool.query(
      'SELECT t.*, v.name AS vehicle, p.name AS partner, (SELECT json_agg(s.address ORDER BY s.sequence) FROM trip_stops s WHERE s.trip_id=t.id) AS stops FROM trips t JOIN vehicle_types v ON v.id=t.vehicle_type_id LEFT JOIN partners p ON p.id=t.partner_id ORDER BY t.id DESC LIMIT $1 OFFSET $2',
      [Math.floor(limit), Math.floor(offset)]);
    res.json(result.rows);
  } catch (e) { next(e); }
});
const tripInput = z.object({
  vehicleTypeId: z.coerce.number().int().positive(),
  points: z.array(pointSchema).min(2).max(7),
  stops: z.array(z.string().trim().min(1).max(300)).min(2).max(7),
  goodsType: z.string().trim().max(100).optional(),
  pickupTime: z.string().datetime().optional(),
  customerId: z.coerce.number().int().positive().optional(),
  payFromWallet: z.boolean().optional()
});
api.post('/trips', async (req, res, next) => {
  const parsed = tripInput.safeParse(req.body);
  if (!parsed.success) { res.status(400).json({ error: 'Enter a vehicle, distance and two to seven addresses.' }); return; }
  const input = parsed.data;
  if (input.points.length !== input.stops.length) { res.status(400).json({ error: 'Each stop needs coordinates.' }); return; }
  let route;
  try { route = await geo.route(input.points); }
  catch { res.status(503).json({ error: 'Driving route unavailable. Please retry.' }); return; }
  if (route.distanceKm <= 0 || route.distanceKm > 2000) { res.status(400).json({ error: 'Route distance is outside the supported range.' }); return; }
  const client = await pool.connect().catch(e => { next(e); return null; });
  if (!client) return;
  try {
    await client.query('BEGIN');
    const vehicle = (await client.query('SELECT * FROM vehicle_types WHERE id=$1 AND active', [input.vehicleTypeId])).rows[0];
    if (!vehicle) { await client.query('ROLLBACK'); res.status(404).json({ error: 'Vehicle not found' }); return; }
    const fare = calculateFare(vehicle.base_fare, vehicle.base_km, vehicle.per_km_rate, route.distanceKm, input.stops.length - 2);
    let customerId: string | null = null;
    let walletId: string | null = null;
    let balanceAfter = 0;
    if (input.customerId) {
      const customer = await client.query("SELECT id FROM users WHERE id=$1 AND role='CUSTOMER'",[input.customerId]);
      if (!customer.rowCount) { await client.query('ROLLBACK'); res.status(400).json({ error: 'Customer not found.' }); return; }
      customerId = String(input.customerId);
    }
    if (input.payFromWallet) {
      if (process.env.ENABLE_TEST_WALLET !== 'true' || !customerId) {
        await client.query('ROLLBACK'); res.status(409).json({ error: 'Test wallet payments are unavailable.' }); return;
      }
      const wallet = (await client.query("SELECT w.* FROM wallets w WHERE w.user_id=$1 FOR UPDATE",[customerId])).rows[0];
      if (!wallet || wallet.balance < fare) {
        await client.query('ROLLBACK'); res.status(409).json({ error: 'Insufficient test wallet balance.' }); return;
      }
      customerId = wallet.user_id; walletId = wallet.id; balanceAfter = wallet.balance - fare;
      await client.query('UPDATE wallets SET balance=$1 WHERE id=$2', [balanceAfter, walletId]);
    }
    const trip = (await client.query(
      'INSERT INTO trips(vehicle_type_id,distance_km,fare,pickup_time,customer_id,goods_type) VALUES ($1,$2,$3,$4,$5,$6) RETURNING *',
      [input.vehicleTypeId, route.distanceKm, fare, input.pickupTime ?? null, customerId, input.goodsType || null])).rows[0];
    if (walletId) await client.query(
        "INSERT INTO wallet_transactions(wallet_id,type,amount,balance_after,reference) VALUES ($1,'TRIP_DEBIT',$2,$3,$4)",
      [walletId, -fare, balanceAfter, 'trip:' + trip.id]);
    for (let i = 0; i < input.stops.length; i++) {
      await client.query('INSERT INTO trip_stops(trip_id,sequence,address,lat,lng) VALUES ($1,$2,$3,$4,$5)', [trip.id, i, input.stops[i], input.points[i].lat, input.points[i].lng]);
    }
    await client.query('INSERT INTO audit_logs(action,entity,entity_id) VALUES ($1,$2,$3)', ['CREATE','TRIP',trip.id]);
    await client.query('COMMIT');
    io?.emit('trip:new', trip);
    res.status(201).json(trip);
  } catch (e) { await client.query('ROLLBACK'); next(e); }
  finally { client.release(); }
});
api.get('/partners', async (_req, res, next) => {
  try { res.json((await pool.query('SELECT * FROM partners ORDER BY id DESC')).rows); }
  catch (e) { next(e); }
});
api.post('/partners', async (req, res, next) => {
  const parsed = z.object({ name: z.string().trim().min(1).max(150), vehicleTypeId: z.coerce.number().int().positive(), vehicleNumber: z.string().trim().min(1).max(40), userId: z.coerce.number().int().positive().optional() }).safeParse(req.body);
  if (!parsed.success) { res.status(400).json({ error: 'Enter partner and vehicle details.' }); return; }
  try {
    const p = parsed.data;
    const result = await pool.query("INSERT INTO partners(name,vehicle_type_id,vehicle_number,kyc_status,user_id) VALUES ($1,$2,$3,'UNDER_REVIEW',$4) RETURNING *", [p.name,p.vehicleTypeId,p.vehicleNumber,p.userId ?? null]);
    res.status(201).json(result.rows[0]);
  } catch (e) { next(e); }
});
api.patch('/partners/:id/review', async (req, res, next) => {
  const parsed = z.object({ status: z.enum(['APPROVED','REJECTED']), reason: z.string().max(500).optional() }).safeParse(req.body);
  if (!parsed.success) { res.status(400).json({ error: 'Invalid review decision' }); return; }
  try {
    const r = await pool.query("UPDATE partners SET kyc_status=$1,reject_reason=$2 WHERE id=$3 AND kyc_status='UNDER_REVIEW' RETURNING *", [parsed.data.status,parsed.data.reason ?? null,req.params.id]);
    if (!r.rowCount) { res.status(404).json({ error: 'Review not found' }); return; }
    res.json(r.rows[0]);
  } catch (e) { next(e); }
});
api.patch('/partners/:id/availability', async (req, res, next) => {
  const input = z.object({
    online: z.boolean().optional(), nearby: z.boolean().optional(),
    radiusKm: z.union([z.literal(3),z.literal(5),z.literal(10)]).optional(),
    point: pointSchema.optional()
  }).safeParse(req.body);
  if (!input.success) { res.status(400).json({ error: 'Invalid availability.' }); return; }
  const v = input.data;
  try {
    const result = await pool.query(
      'UPDATE partners SET is_online=COALESCE($1,is_online), nearby_only=COALESCE($2,nearby_only), nearby_radius_km=COALESCE($3,nearby_radius_km), last_lat=COALESCE($4,last_lat), last_lng=COALESCE($5,last_lng), location_updated_at=CASE WHEN $4::double precision IS NULL THEN location_updated_at ELSE now() END WHERE id=$6 RETURNING *',
      [v.online ?? null,v.nearby ?? null,v.radiusKm ?? null,v.point?.lat ?? null,v.point?.lng ?? null,req.params.id]);
    if (!result.rowCount) { res.status(404).json({ error: 'Partner not found.' }); return; }
    res.json(result.rows[0]);
  } catch (e) { next(e); }
});
api.get('/partners/:id/pickups', async (req, res, next) => {
  try {
    const partner = (await pool.query('SELECT * FROM partners WHERE id=$1',[req.params.id])).rows[0];
    if (!partner || !partner.is_online || partner.kyc_status !== 'APPROVED') { res.json([]); return; }
    const rows = (await pool.query(
      "SELECT t.*, v.name AS vehicle, (SELECT json_agg(s.address ORDER BY s.sequence) FROM trip_stops s WHERE s.trip_id=t.id) AS stops, (SELECT json_build_object('lat',s.lat,'lng',s.lng) FROM trip_stops s WHERE s.trip_id=t.id ORDER BY s.sequence LIMIT 1) AS pickup_point FROM trips t JOIN vehicle_types v ON v.id=t.vehicle_type_id WHERE t.status='PENDING' AND t.vehicle_type_id=$1 ORDER BY t.id DESC LIMIT 100",
      [partner.vehicle_type_id])).rows;
    if (!partner.nearby_only) { res.json(rows); return; }
    if (partner.last_lat == null || partner.last_lng == null) { res.json([]); return; }
    res.json(rows.filter(t => t.pickup_point?.lat != null && t.pickup_point?.lng != null &&
      distanceKm({lat:partner.last_lat,lng:partner.last_lng},t.pickup_point) <= partner.nearby_radius_km));
  } catch (e) { next(e); }
});
api.post('/trips/:id/assign', async (req, res, next) => {
  const partnerId = Number(req.body.partnerId);
  if (!Number.isInteger(partnerId) || partnerId < 1) { res.status(400).json({ error: 'Choose a partner' }); return; }
  try {
    const r = await pool.query("UPDATE trips SET partner_id=$1,status='ASSIGNED' WHERE id=$2 AND status='PENDING' AND EXISTS (SELECT 1 FROM partners WHERE id=$1 AND kyc_status='APPROVED') RETURNING *", [partnerId,req.params.id]);
    if (!r.rowCount) { res.status(409).json({ error: 'Trip or partner unavailable' }); return; }
    io?.emit('trip:assigned', r.rows[0]); res.json(r.rows[0]);
  } catch (e) { next(e); }
});
api.patch('/trips/:id/status', async (req, res, next) => {
  const target = z.enum(['IN_TRANSIT','COMPLETED','CANCELLED']).safeParse(req.body.status);
  if (!target.success) { res.status(400).json({ error: 'Invalid trip status' }); return; }
  const allowed = target.data === 'IN_TRANSIT' ? ['ASSIGNED'] :
    target.data === 'COMPLETED' ? ['IN_TRANSIT'] : ['PENDING','ASSIGNED','IN_TRANSIT'];
  try {
    const r = await pool.query('UPDATE trips SET status=$1 WHERE id=$2 AND status=ANY($3::text[]) RETURNING *',
      [target.data, req.params.id, allowed]);
    if (!r.rowCount) { res.status(409).json({ error: 'Trip status cannot be changed' }); return; }
    io?.emit('trip:status', r.rows[0]); res.json(r.rows[0]);
  } catch (e) { next(e); }
});
api.get('/wallets', async (_req, res, next) => {
  try {
    const rows = (await pool.query('SELECT w.id,w.user_id,u.name,u.role,w.balance,w.locked_min FROM wallets w JOIN users u ON u.id=w.user_id ORDER BY w.id')).rows;
    res.json({ testEnabled: process.env.ENABLE_TEST_WALLET === 'true', rows });
  } catch (e) { next(e); }
});
api.post('/wallets/:id/test-transaction', async (req, res, next) => {
  if (process.env.ENABLE_TEST_WALLET !== 'true') { res.status(409).json({ error:'Test wallet actions are disabled.' }); return; }
  const parsed = z.object({amount:z.number().int().positive().max(100000),type:z.enum(['TOPUP','WITHDRAWAL'])}).safeParse(req.body);
  if (!parsed.success) { res.status(400).json({error:'Invalid transaction.'}); return; }
  const client = await pool.connect().catch(e => { next(e); return null; });
  if (!client) return;
  try {
    await client.query('BEGIN');
    const wallet = (await client.query('SELECT w.*,u.role FROM wallets w JOIN users u ON u.id=w.user_id WHERE w.id=$1 FOR UPDATE OF w',[req.params.id])).rows[0];
    if (!wallet || (parsed.data.type === 'WITHDRAWAL' && wallet.role !== 'PARTNER')) {
      await client.query('ROLLBACK'); res.status(404).json({error:'Wallet unavailable.'}); return;
    }
    const amount = parsed.data.type === 'TOPUP' ? parsed.data.amount : -parsed.data.amount;
    const balance = wallet.balance + amount;
    if (balance < wallet.locked_min) { await client.query('ROLLBACK'); res.status(409).json({error:'Insufficient available balance.'}); return; }
    await client.query('UPDATE wallets SET balance=$1 WHERE id=$2',[balance,wallet.id]);
    await client.query('INSERT INTO wallet_transactions(wallet_id,type,amount,balance_after) VALUES ($1,$2,$3,$4)',[wallet.id,parsed.data.type,amount,balance]);
    await client.query('COMMIT'); res.json({balance});
  } catch (e) { await client.query('ROLLBACK'); next(e); }
  finally { client.release(); }
});
api.get('/users', async (_req, res, next) => {
  try { res.json((await pool.query('SELECT id,name,role FROM users ORDER BY id')).rows); }
  catch (e) { next(e); }
});
api.post('/users', async (req, res, next) => {
  const parsed = z.object({ name: z.string().trim().min(1).max(150), role: z.enum(['SUPER_ADMIN','ADMIN','ONBOARDING_EXEC','CUSTOMER','PARTNER']) }).safeParse(req.body);
  if (!parsed.success) { res.status(400).json({ error: 'Invalid user details' }); return; }
  const client = await pool.connect().catch(e => { next(e); return null; });
  if (!client) return;
  try {
    await client.query('BEGIN');
    const user = (await client.query('INSERT INTO users(name,role) VALUES ($1,$2) RETURNING id,name,role', [parsed.data.name,parsed.data.role])).rows[0];
    if (['CUSTOMER','PARTNER'].includes(user.role))
      await client.query('INSERT INTO wallets(user_id,balance,locked_min) VALUES ($1,0,$2)',[user.id,user.role==='PARTNER'?250:0]);
    await client.query('COMMIT'); res.status(201).json(user);
  } catch (e) { await client.query('ROLLBACK'); next(e); }
  finally { client.release(); }
});
if (!process.env.VERCEL) {
  const webDirectory = fileURLToPath(new URL('../../web/dist/', import.meta.url));
  app.use(express.static(webDirectory));
  app.get('/', (_req, res) => res.sendFile(webDirectory + 'index.html'));
}
app.use((error: Error, _req: Request, res: Response, _next: NextFunction) => {
  console.error(error.message);
  res.status(500).json({ error: 'Unable to complete the request' });
});
if (!process.env.VERCEL) {
  server.listen(Number(process.env.PORT || 4000), process.env.HOST || '127.0.0.1', () => console.log('DriftMove API listening'));
}
export default app;

