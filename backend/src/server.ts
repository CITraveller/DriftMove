import express, { type Request, type Response, type NextFunction } from 'express';
import { createServer } from 'node:http';
import { fileURLToPath } from 'node:url';
import { Server } from 'socket.io';
import { z } from 'zod';
import { pool } from './db.js';
import { calculateFare } from './domain.js';

const app = express();
const server = createServer(app);
const io = process.env.VERCEL ? null : new Server(server);
app.use(express.json());
const api = express.Router();
app.use('/api/v1', api);
api.get('/health', (_req, res) => res.json({ status: 'ok' }));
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
  distanceKm: z.coerce.number().positive().max(2000),
  stops: z.array(z.string().trim().min(1).max(300)).min(2).max(7),
  pickupTime: z.string().datetime().optional(),
  payFromDemoWallet: z.boolean().optional()
});
api.post('/trips', async (req, res, next) => {
  const parsed = tripInput.safeParse(req.body);
  if (!parsed.success) { res.status(400).json({ error: 'Enter a vehicle, distance and two to seven addresses.' }); return; }
  const input = parsed.data;
  const client = await pool.connect().catch(e => { next(e); return null; });
  if (!client) return;
  try {
    await client.query('BEGIN');
    const vehicle = (await client.query('SELECT * FROM vehicle_types WHERE id=$1 AND active', [input.vehicleTypeId])).rows[0];
    if (!vehicle) { await client.query('ROLLBACK'); res.status(404).json({ error: 'Vehicle not found' }); return; }
    const fare = calculateFare(vehicle.base_fare, vehicle.base_km, vehicle.per_km_rate, input.distanceKm, input.stops.length - 2);
    let customerId: string | null = null;
    let walletId: string | null = null;
    let balanceAfter = 0;
    if (input.payFromDemoWallet) {
      const wallet = (await client.query("SELECT w.* FROM wallets w JOIN users u ON u.id=w.user_id WHERE u.name='Demo Customer' AND u.role='CUSTOMER' FOR UPDATE OF w")).rows[0];
      if (!wallet || wallet.balance < fare) {
        await client.query('ROLLBACK'); res.status(409).json({ error: 'Add demo wallet balance before booking' }); return;
      }
      customerId = wallet.user_id; walletId = wallet.id; balanceAfter = wallet.balance - fare;
      await client.query('UPDATE wallets SET balance=$1 WHERE id=$2', [balanceAfter, walletId]);
    }
    const trip = (await client.query(
      'INSERT INTO trips(vehicle_type_id,distance_km,fare,pickup_time,customer_id) VALUES ($1,$2,$3,$4,$5) RETURNING *',
      [input.vehicleTypeId, input.distanceKm, fare, input.pickupTime ?? null, customerId])).rows[0];
    if (walletId) await client.query(
      "INSERT INTO wallet_transactions(wallet_id,type,amount,balance_after,reference) VALUES ($1,'TRIP_DEBIT',$2,$3,$4)",
      [walletId, -fare, balanceAfter, 'trip:' + trip.id]);
    for (let i = 0; i < input.stops.length; i++) {
      await client.query('INSERT INTO trip_stops(trip_id,sequence,address) VALUES ($1,$2,$3)', [trip.id, i, input.stops[i]]);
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
  const parsed = z.object({ name: z.string().trim().min(1).max(150), vehicleTypeId: z.coerce.number().int().positive(), vehicleNumber: z.string().trim().min(1).max(40) }).safeParse(req.body);
  if (!parsed.success) { res.status(400).json({ error: 'Enter partner and vehicle details.' }); return; }
  try {
    const p = parsed.data;
    const result = await pool.query("INSERT INTO partners(name,vehicle_type_id,vehicle_number,kyc_status) VALUES ($1,$2,$3,'UNDER_REVIEW') RETURNING *", [p.name,p.vehicleTypeId,p.vehicleNumber]);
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
api.get('/demo/wallets', async (_req, res, next) => {
  try {
    const rows = (await pool.query("SELECT u.role,w.balance,w.locked_min FROM wallets w JOIN users u ON u.id=w.user_id WHERE u.name IN ('Demo Customer','Demo Partner')")).rows;
    res.json(rows);
  } catch (e) { next(e); }
});
api.post('/demo/wallets/:role', async (req, res, next) => {
  const parsed = z.object({ amount: z.number().int().positive().max(100000), type: z.enum(['TOPUP','WITHDRAWAL']) }).safeParse(req.body);
  const role = req.params.role;
  if (!parsed.success || !['customer','partner'].includes(role) || (role === 'customer' && parsed.data.type === 'WITHDRAWAL')) {
    res.status(400).json({ error: 'Invalid demo wallet action' }); return;
  }
  const client = await pool.connect().catch(e => { next(e); return null; });
  if (!client) return;
  try {
    await client.query('BEGIN');
    const wallet = (await client.query(
      'SELECT w.* FROM wallets w JOIN users u ON u.id=w.user_id WHERE u.name=$1 FOR UPDATE OF w',
      [role === 'customer' ? 'Demo Customer' : 'Demo Partner'])).rows[0];
    if (!wallet) { await client.query('ROLLBACK'); res.status(404).json({ error: 'Demo wallet not found' }); return; }
    const amount = parsed.data.type === 'TOPUP' ? parsed.data.amount : -parsed.data.amount;
    const balance = wallet.balance + amount;
    if (balance < wallet.locked_min) { await client.query('ROLLBACK'); res.status(409).json({ error: 'Amount exceeds available demo balance' }); return; }
    await client.query('UPDATE wallets SET balance=$1 WHERE id=$2', [balance,wallet.id]);
    await client.query('INSERT INTO wallet_transactions(wallet_id,type,amount,balance_after) VALUES ($1,$2,$3,$4)',
      [wallet.id,parsed.data.type,amount,balance]);
    await client.query('COMMIT'); res.json({ balance });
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
  try { res.status(201).json((await pool.query('INSERT INTO users(name,role) VALUES ($1,$2) RETURNING id,name,role', [parsed.data.name,parsed.data.role])).rows[0]); }
  catch (e) { next(e); }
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
