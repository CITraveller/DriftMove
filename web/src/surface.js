import { selectedPoints } from './geo-ui.js';
import { mountDispatchMap, clearDispatchMap } from './dispatch-map.js';
const paths = {
  grid:'<rect x="3" y="3" width="8" height="8" rx="2"/><rect x="14" y="3" width="7" height="8" rx="2"/><rect x="3" y="14" width="8" height="7" rx="2"/><rect x="14" y="14" width="7" height="7" rx="2"/>',
  truck:'<path d="M3 6h12v11H3zM15 10h4l3 4v3h-7"/><circle cx="7" cy="18" r="2"/><circle cx="18" cy="18" r="2"/>',
  box:'<path d="m12 3 9 5-9 5-9-5 9-5zM3 8v9l9 5 9-5V8M12 13v9M7.5 5.5l9 5"/>',
  users:'<circle cx="9" cy="8" r="3"/><path d="M3 20v-2a6 6 0 0 1 12 0v2M16 5a3 3 0 0 1 0 6M18 14a5 5 0 0 1 3 5v1"/>',
  shield:'<path d="M12 22s8-4 8-11V5l-8-3-8 3v6c0 7 8 11 8 11z"/><path d="m9 12 2 2 4-5"/>',
  route:'<circle cx="5" cy="5" r="2"/><circle cx="19" cy="19" r="2"/><path d="M7 5h9a4 4 0 0 1 0 8H8a3 3 0 0 0 0 6h9"/>',
  wallet:'<path d="M20 8V5H5a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h15V8H5a1.5 1.5 0 0 1 0-3"/><path d="M20 12h-5a2 2 0 0 0 0 4h5"/><path d="M15 14h.1"/>',
  settings:'<circle cx="12" cy="12" r="4"/><path d="m9 3-1 3-3 1-2 4 2 2v3l4 3 3-1 3 1 4-3v-3l2-2-2-4-3-1-1-3z"/>',
  bell:'<path d="M18 8a6 6 0 0 0-12 0c0 7-3 8-3 9h18c0-1-3-2-3-9M10 20a2 2 0 0 0 4 0"/>',
  plus:'<path d="M12 5v14M5 12h14"/>', chevron:'<path d="m9 18 6-6-6-6"/>',
  down:'<path d="m6 9 6 6 6-6"/>', chart:'<path d="M3 20h18M6 16v-5M12 16V5M18 16V8"/>',
  pin:'<path d="M20 10c0 5-8 12-8 12S4 15 4 10a8 8 0 1 1 16 0z"/><circle cx="12" cy="10" r="2.5"/>',
  download:'<path d="M12 3v12m-5-5 5 5 5-5M4 17v4h16v-4"/>',
  phone:'<rect x="6" y="2" width="12" height="20" rx="3"/><path d="M10 18h4"/>',
  menu:'<path d="M3 6h18M3 12h18M3 18h18"/>', close:'<path d="m6 6 12 12M18 6 6 18"/>',
  clock:'<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
  arrow:'<path d="M4 12h16m-6-6 6 6-6 6"/>',
  rupee:'<path d="M5 5h14M5 9h14M8 5c8 0 8 9 0 9H5l10 7"/>',
  calendar:'<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M7 3v4M17 3v4M3 10h18"/>',
  star:'<path d="m12 3 3 6 7 1-5 5 1 7-6-3-6 3 1-7-5-5 7-1z"/>'
};
const icon = name => `<svg class="icon" viewBox="0 0 24 24" aria-hidden="true">${paths[name] || paths.grid}</svg>`;
const escapeHtml = value => String(value ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const money = n => '₹' + Number(n).toLocaleString('en-IN', {maximumFractionDigits:0});
const vehicles = [];
const apiMode = true;
let apiError = '';
const statusNames = {PENDING:'Pending',ASSIGNED:'Assigned',IN_TRANSIT:'In transit',COMPLETED:'Completed',CANCELLED:'Cancelled',UNDER_REVIEW:'Under review',APPROVED:'Approved',REJECTED:'Rejected'};
async function request(path, method='GET', body) {
  const response=await fetch('/api/v1'+path,{method,headers:{'Content-Type':'application/json'},...(body?{body:JSON.stringify(body)}:{})});
  const data=await response.json();
  if(!response.ok)throw new Error(data.error||'Request failed');
  return data;
}
async function loadApi() {
  const [tripRows,partnerRows,vehicleRows,walletRows,userRows,report]=await Promise.all([
    request('/trips?limit=100'),request('/partners'),request('/vehicles'),request('/wallets'),request('/users'),request('/reports/overview')
  ]);
  state.report=report;
  vehicles.splice(0,vehicles.length,...vehicleRows.map(v=>({id:Number(v.id),name:v.name,capacity:v.capacity_kg,size:v.dimensions,base:v.base_fare,rate:v.per_km_rate})));
  state.bookings=tripRows.map(t=>({id:Number(t.id),pickup:t.stops?.[0]||'',drop:t.stops?.at(-1)||'',stops:t.stops?.slice(1,-1)||[],time:t.pickup_time||'ASAP',vehicle:t.vehicle,partner:t.partner||'Unassigned',fare:t.fare,distance:Number(t.distance_km),status:statusNames[t.status]}));
  state.partners=partnerRows.map(p=>({id:Number(p.id),userId:Number(p.user_id),name:p.name,vehicle:vehicles.find(v=>v.id===Number(p.vehicle_type_id))?.name||'',number:p.vehicle_number,status:statusNames[p.kyc_status]||'Pending',online:p.is_online}));
  state.wallets=walletRows.rows;state.testWalletEnabled=walletRows.testEnabled;
  state.customerWallet=state.wallets.find(w=>Number(w.user_id)===selectedCustomer)?.balance||0;
  state.partnerWallet=state.wallets.find(w=>Number(w.user_id)===state.partners.find(p=>p.id===selectedPartner)?.userId)?.balance||0;
  const roleLabels={SUPER_ADMIN:'Super Admin',ADMIN:'Admin',ONBOARDING_EXEC:'Onboarding Executive',CUSTOMER:'Customer',PARTNER:'Partner'};
  state.users=userRows.map(u=>({id:Number(u.id),name:u.name,role:roleLabels[u.role]||u.role}));
  apiError='';
}
async function apiChange(path,method,body,message) {
  try {await request(path,method,body);await loadApi();pageKey='';render();toast(message);return true;}
  catch(error){toast(error.message||'Could not reach the API');return false;}
}
const initial = {bookings:[],partners:[],users:[],customerWallet:0,partnerWallet:0,nearby:false,duty:false,theme:'light',report:null};
let state=structuredClone(initial);
try { state.theme=localStorage.getItem('driftmove-theme') || 'light'; } catch {}
let view='Overview', workspace='Operations', filter='All', search='', modal=null, toastTimer;
let pageOffset=0, pageRows=[], pageTotal=0, pageKey='', pageTimer;
let selectedPartner=0;
let selectedCustomer=0;
function walletForWorkspace() {
  const userId=workspace==='Partner' ? state.partners.find(p=>p.id===selectedPartner)?.userId : selectedCustomer;
  return state.wallets?.find(w=>Number(w.user_id)===userId);
}
const pageSize=20;
const statusValues={'Pending':'PENDING','Assigned':'ASSIGNED','In transit':'IN_TRANSIT','Completed':'COMPLETED','Cancelled':'CANCELLED'};
function mapTrip(t) {
  return {id:Number(t.id),pickup:t.stops?.[0]||'',drop:t.stops?.at(-1)||'',stops:t.stops?.slice(1,-1)||[],
    time:t.pickup_time||'ASAP',vehicle:t.vehicle,partner:t.partner||'Unassigned',fare:t.fare,
    distance:Number(t.distance_km),status:statusNames[t.status]};
}
function pageMarkup() {
  return bookingTable(pageRows)+`<div class="page-controls"><span>${pageTotal ? pageOffset+1 : 0}–${Math.min(pageOffset+pageSize,pageTotal)} of ${pageTotal}</span>
    <button class="secondary" data-page="prev" ${pageOffset===0?'disabled':''}>Previous</button>
    <button class="secondary" data-page="next" ${pageOffset+pageSize>=pageTotal?'disabled':''}>Next</button></div>`;
}
async function loadBookingPage() {
  const key=JSON.stringify([filter,search,pageOffset]);
  if(key===pageKey)return;
  pageKey=key;
  const params=new URLSearchParams({limit:String(pageSize),offset:String(pageOffset),q:search,status:statusValues[filter]||''});
  try {
    const data=await request('/trips/page?'+params);
    if(key!==pageKey)return;
    pageRows=data.rows.map(mapTrip);pageTotal=data.total;
    const target=document.getElementById('booking-page');
    if(target)target.innerHTML=pageMarkup();
  } catch {
    if(key===pageKey) {pageKey='';const target=document.getElementById('booking-page');if(target)target.textContent='Bookings unavailable. Retry connection.';}
  }
}
const save = () => { try {localStorage.setItem('driftmove-theme',state.theme);} catch {} };
const nav = [
  ['Overview','grid'],['Bookings','box'],['Partners','truck'],['KYC approvals','shield'],['Dispatch','route'],
  ['Wallet & revenue','wallet'],['Users','users'],['Settings','settings']
];
const chip = status => {
  const color = {'Completed':'green','Approved':'green','In transit':'blue','Assigned':'blue','Cancelled':'red','Rejected':'red','Unassigned':'gray'}[status] || '';
  return `<span class="chip ${color}">${escapeHtml(status)}</span>`;
};
const btn = (label, action, kind='primary', glyph='') => `<button class="${kind}" data-action="${action}">${glyph ? icon(glyph) : ''}${label}</button>`;
function shell(body) {
  const review=state.partners.filter(p=>p.status==='Under review').length;
  const links = workspace==='Operations' ? nav : workspace==='Customer' ? [['Book','pin'],['Trips','box'],['Wallet','wallet'],['Profile','users']] : [['Pickup','truck'],['Record','box'],['Wallet','wallet'],['Mission','star'],['Profile','users']];
  return `<div class="shell">
    <aside class="sidebar" id="sidebar">
      <div class="brand"><img src="/assets/logo.png" alt="DriftMove"></div>
      <div class="side-label">${workspace==='Operations'?'WORKSPACE':workspace.toUpperCase()+' APP'}</div>
      ${links.map(([name,glyph])=>`<button class="nav-item ${view===name?'active':''}" data-view="${name}">${icon(glyph)}<span>${name}</span>${name==='KYC approvals'&&review?`<span class="nav-count">${review}</span>`:''}</button>`).join('')}
      <div class="side-label">SWITCH WORKSPACE</div>
      ${[['Operations','grid'],['Customer','phone'],['Partner','truck']].map(([name,glyph])=>`<button class="nav-item ${workspace===name&&name!=='Operations'?'active':''}" data-workspace="${name}">${icon(glyph)}<span>${name}</span></button>`).join('')}
      <div class="side-foot"><strong><span class="online-dot"></span>DriftMove workspace</strong><small>Shared workspace</small></div>
    </aside>
    <div class="workspace">
      <header class="topbar">
        <button class="icon-btn menu-btn" data-action="menu" aria-label="Open navigation">${icon('menu')}</button>
        <div class="crumb"><span class="parent">${workspace}</span><span class="chev">${icon('chevron')}</span><b>${escapeHtml(view)}</b></div>
        <div class="top-actions">
          <button class="icon-btn" data-action="command" aria-label="Search navigation">${icon('grid')}</button>
          <button class="icon-btn" data-action="notifications" aria-label="Notifications">${icon('bell')}${review?'<i class="notice-dot"></i>':''}</button>
          <button class="account" data-action="account"><span class="avatar">${workspace==='Operations'?'OP':workspace==='Customer'?'CU':'PK'}</span><span class="account-text"><strong>${workspace} workspace</strong><small>DriftMove</small></span>${icon('down')}</button>
        </div>
      </header>
      <main class="content">${apiError?`<div class="panel feature-card"><h3>API unavailable</h3><p class="sub">The workspace could not connect to the API.</p><button class="secondary" data-action="retry">Retry connection</button></div>`:''}${body}</main>
    </div></div><div id="modal-root"></div><div id="toast-root"></div>`;
}
function heading(title,subtitle,action='') {
  return `<div class="page-head"><div><div class="eyebrow">DriftMove ${workspace==='Operations'?'operations':workspace.toLowerCase()}</div><h1>${title}</h1><p class="sub">${subtitle}</p></div>${action}</div>`;
}
function metric(label,value,glyph,color,note,trend='') {
  return `<div class="metric"><div class="metric-top"><span class="metric-icon ${color}">${icon(glyph)}</span>${trend?`<span class="trend">${trend}</span>`:''}</div><div class="metric-label">${label}</div><div class="metric-value">${value}</div><div class="metric-note">${note}</div></div>`;
}
function chart() {
  const days=state.report?.days || [];
  const max=Math.max(1,...days.map(d=>d.bookings));
  const points=days.map((d,i)=>[30+i*468/Math.max(1,days.length-1),120-100*d.bookings/max]);
  const line=points.map(([x,y],i)=>(i?'L':'M')+x+' '+y).join(' ');
  return `<svg class="chart" viewBox="0 0 500 150" preserveAspectRatio="none" role="img" aria-label="Booking activity over seven days">
    <defs><linearGradient id="area" x1="0" y1="0" x2="0" y2="1"><stop stop-color="#f26b21" stop-opacity=".28"/><stop offset="1" stop-color="#f26b21" stop-opacity=".015"/></linearGradient></defs>
    ${[20,53,86,120].map((y,i)=>`<line x1="29" x2="499" y1="${y}" y2="${y}" stroke="#bfc4cd" stroke-opacity=".45" stroke-dasharray="4 4"/><text x="0" y="${y+4}" font-size="10" fill="#828894">${Math.round(max*(3-i)/3)}</text>`).join('')}
    ${points.length?`<path d="${line} L498 120 L30 120 Z" fill="url(#area)"/><path d="${line}" stroke="#f26b21" stroke-width="3" vector-effect="non-scaling-stroke" fill="none"/>`:''}
  </svg><div class="chart-labels">${days.map(d=>`<span>${new Date(d.day+'T12:00:00').toLocaleDateString('en-IN',{weekday:'short'})}</span>`).join('')}</div>`;
}
function bookingTable(list, compact=false) {
  if(!list.length) return '<div class="empty">No orders yet.</div>';
  return `<div class="table-wrap"><table><thead><tr><th>Booking ID</th><th>Route</th><th>Vehicle</th><th>${compact?'Fare':'Partner'}</th><th>Status</th>${compact?'':'<th>Action</th>'}</tr></thead><tbody>
    ${list.map(b=>`<tr><td class="trip-id">#DM-${b.id}</td><td><div class="route-line">${escapeHtml(b.pickup)} ${icon('arrow')} ${escapeHtml(b.drop)}</div></td><td>${escapeHtml(b.vehicle)}</td><td>${compact?money(b.fare):escapeHtml(b.partner)}</td><td>${chip(b.status)}</td>${compact?'':`<td><button class="text-btn" data-booking="${b.id}">Details ${icon('chevron')}</button></td>`}</tr>`).join('')}
    </tbody></table></div>`;
}
function overview() {
  const pending=state.partners.filter(p=>p.status==='Under review').length;
  return heading('Operations overview','Monitor your bookings, partners and fleet in one place.',btn('Create booking','create','primary','plus'))+
      `<section class="hero"><div class="hero-copy"><div class="hero-kicker">${icon('truck')} Fleet overview</div><h2>Every move, in view.</h2><p>Manage your logistics network and keep every delivery moving.</p></div><img class="hero-art" src="/fleet-art.svg" alt=""></section>
    <section class="metrics">
      ${metric('Total bookings',state.report?.total ?? 0,'box','','All recorded bookings')}
      ${metric('Active trips',state.report?.active ?? 0,'route','blue','Currently assigned or in transit')}
      ${metric('Approved partners',state.report?.fleet.approved ?? 0,'users','green','Verified fleet partners')}
      ${metric('Pending KYC',pending,'shield','purple','Awaiting review')}
    </section>
    <div class="chart-grid">
      <section class="panel"><div class="panel-head"><div><h2>Booking activity</h2><p class="sub">Last seven days</p></div><span class="chart-key"><i class="key-dot"></i>Bookings</span></div><div class="chart-wrap">${chart()}</div></section>
      <section class="panel"><div class="panel-head"><div><h2>Fleet status</h2><p class="sub">Partner verification</p></div></div>
      <div class="fleet-body"><div class="donut" style="background:conic-gradient(#f26b21 0 ${state.partners.length?100*state.partners.filter(p=>p.status==='Approved').length/state.partners.length:0}%,#5c8ed8 0 100%)"><div class="donut-center"><b>${state.partners.length}</b><small>Partners</small></div></div>
      <div class="legend"><div><i></i>Approved <b>${state.partners.filter(p=>p.status==='Approved').length}</b></div><div><i class="blue"></i>In review <b>${pending}</b></div><div><i class="gray"></i>Rejected <b>${state.partners.filter(p=>p.status==='Rejected').length}</b></div></div></div></section>
    </div>
    <section class="panel"><div class="panel-head"><div><h2>Recent bookings</h2><p class="sub">Latest activity across your network</p></div><button class="text-btn" data-view="Bookings">View all ${icon('arrow')}</button></div>${bookingTable(state.bookings.slice(0,5),true)}</section>`;
}
function operationsView() {
  if(view==='Overview') return overview();
  if(view==='Bookings'||view==='Dispatch') {
    const list=state.bookings.filter(b=>(filter==='All'||b.status===filter)&&[b.id,b.pickup,b.drop,b.vehicle,b.partner].join(' ').toLowerCase().includes(search.toLowerCase()));
    return heading(view==='Dispatch'?'Trip dispatch':'Bookings',view==='Dispatch'?'Assign and manage trips across your fleet.':'Review and manage all customer bookings.',btn('Create booking','create','primary','plus'))+
      `<div class="toolbar"><input id="search" placeholder="Search bookings or routes" value="${escapeHtml(search)}"><select id="filter" aria-label="Filter status">${['All','Pending','Assigned','In transit','Completed','Cancelled'].map(s=>`<option ${s===filter?'selected':''}>${s}</option>`).join('')}</select>${btn('Export CSV','export','secondary','download')}</div>
      ${view==='Dispatch'?'<section class="panel feature-card"><h2>Active trip locations</h2><p class="sub">Last reported positions and pickup locations</p><div id="dispatch-map" class="dispatch-map"></div></section>':''}
      <section class="panel" id="booking-page">${pageMarkup()}</section>`;
  }
  if(view==='Partners'||view==='KYC approvals') {
    const list=state.partners.filter(p=>view!=='KYC approvals'||p.status==='Under review');
    return heading(view,view==='Partners'?'Manage your fleet partners and verification status.':'Review partner applications and update their status.',view==='Partners'?btn('Onboard partner','onboard','primary','plus'):'')+
      `<section class="panel"><div class="table-wrap"><table><thead><tr><th>Partner</th><th>Vehicle</th><th>Registration</th><th>Verification</th><th>Action</th></tr></thead><tbody>
      ${list.map(p=>`<tr><td class="trip-id">${escapeHtml(p.name)}</td><td>${escapeHtml(p.vehicle)}</td><td>${escapeHtml(p.number)}</td><td>${chip(p.status)}</td><td>${p.status==='Under review'?`<button class="text-btn" data-review="${state.partners.indexOf(p)}">Review ${icon('chevron')}</button>`:'<span class="muted">—</span>'}</td></tr>`).join('')}
      </tbody></table></div>${list.length?'':'<div class="empty">No applications awaiting review.</div>'}</section>`;
  }
  if(view==='Wallet & revenue') return heading('Wallet & revenue','Review recorded wallet balances and completed trip fares.')+
    `<div class="metrics">${metric('Completed trip value',money(state.bookings.filter(b=>b.status==='Completed').reduce((s,b)=>s+b.fare,0)),'rupee','','Completed bookings')}${metric('Customer wallet',money(state.customerWallet),'wallet','blue','Demo balance')}${metric('Partner wallet',money(state.partnerWallet),'wallet','green','Demo balance')}</div>
    <section class="panel"><div class="panel-head"><h2>Completed trips</h2></div>${bookingTable(state.bookings.filter(b=>b.status==='Completed'),true)}</section>`;
  if(view==='Users') return heading('User management','Manage workspace accounts.',btn('Add user','user','primary','plus'))+
    `<section class="panel"><div class="table-wrap"><table><thead><tr><th>Name</th><th>Role</th></tr></thead><tbody>${state.users.map(u=>`<tr><td>${escapeHtml(u.name)}</td><td>${escapeHtml(u.role)}</td></tr>`).join('')}</tbody></table></div></section>`;
  return heading('Settings','Customize your DriftMove workspace.')+
    `<section class="panel feature-card"><h2>Appearance</h2><p class="sub">Choose a workspace theme.</p><div class="tabs-inline">${btn('Light','light',state.theme==='light'?'primary':'secondary')}${btn('Dark','dark',state.theme==='dark'?'primary':'secondary')}</div></section>`;
}
function customerView() {
  const picker=`<div class="toolbar"><label>Customer account <select id="customer-select"><option value="">Select account</option>${state.users.filter(u=>u.role==='Customer').map(u=>`<option value="${u.id}" ${u.id===selectedCustomer?'selected':''}>${escapeHtml(u.name)}</option>`).join('')}</select></label></div>`;
  if(view==='Book') return heading('Book a trip','Choose a pickup and drop to plan your delivery.',btn('New booking','create','primary','plus'))+picker+
    `<section class="hero"><div class="hero-copy"><div class="hero-kicker">${icon('pin')} Delivery booking</div><h2>Where are we moving?</h2><p>Book a vehicle for your next delivery.</p></div><img class="hero-art" src="/fleet-art.svg" alt=""></section>
    <section class="panel feature-card"><h2>Available vehicles</h2><p class="sub">Select a vehicle to start your booking.</p><img class="vehicle-photo" src="/assets/vehicles.png" alt="DriftMove delivery vehicles"><div class="cards-grid" style="margin-top:15px">${vehicles.map((v,i)=>`<div class="metric"><h3>${v.name}</h3><p class="sub">${v.capacity} kg · ${v.size}</p><button class="text-btn" data-vehicle="${i}">Book vehicle ${icon('arrow')}</button></div>`).join('')}</div></section>`;
  if(view==='Trips') return heading('My trips','Track and review your bookings.')+`<section class="panel">${bookingTable(state.bookings)}</section>`;
  if(view==='Wallet') return heading('My wallet','Manage your booking balance.')+
    `<section class="hero"><div class="hero-copy"><div class="hero-kicker">${icon('wallet')} Available balance</div><h2>${money(state.customerWallet)}</h2><p>Customer wallet</p></div></section><section class="panel feature-card"><h2>Wallet actions</h2><p class="sub">Add demo balance for bookings. Customer withdrawals are unavailable.</p>${btn('Add money','topup','primary','plus')}</section>`;
  return heading('Customer profile','Your DriftMove account overview.')+picker;
}
function partnerView() {
  const selected=state.partners.find(p=>p.id===selectedPartner);
  if(view==='Pickup') return heading('Available pickups','Review your assigned workspace and duty status.')+
    `<div class="toolbar"><label>Partner <select id="partner-select"><option value="">Select partner</option>${state.partners.map(p=>`<option value="${p.id}" ${p.id===selectedPartner?'selected':''}>${escapeHtml(p.name)}</option>`).join('')}</select></label>
    <button class="secondary" data-action="duty" ${selected?'':'disabled'}>${selected?.online?'Go off duty':'Go on duty'}</button></div>
    <section class="panel feature-card"><p class="sub">${selected?'Nearby pickups are managed in the partner app.':'Select a partner to continue.'}</p></section>`;
  if(view==='Record') return heading('Trip record','Review ongoing and completed trips.')+
    `<section class="panel">${bookingTable(selected?state.bookings.filter(b=>b.partner===selected.name):[])}</section>`;
  if(view==='Wallet') return heading('Partner wallet','Review your wallet balance.')+
    `<section class="panel feature-card"><p class="sub">Wallet actions are available in the partner app after selecting an account.</p></section>`;
  if(view==='Mission') return heading('Missions','Partner milestones.')+
    `<section class="panel feature-card"><p class="sub">Select a partner in the Android app to view milestones.</p></section>`;
  return heading('Partner profile','Verification and vehicle information.')+
    `<section class="panel feature-card"><h2>Partner workspace</h2><p class="sub">Select a partner from Pickup to view their trip record.</p></section>`;
}
let mount = html => {document.getElementById('app').innerHTML=html;};
function render() {
  clearDispatchMap();
  const existingModal=document.getElementById('modal-root');
  if(existingModal)existingModal.innerHTML='';
  document.documentElement.dataset.theme=state.theme;
  mount(shell(workspace==='Operations'?operationsView():workspace==='Customer'?customerView():partnerView()));
  if(workspace==='Operations' && ['Bookings','Dispatch'].includes(view)) {
    loadBookingPage();
    if(view==='Dispatch') mountDispatchMap();
  }
}
function toast(message) {
  const root=document.getElementById('toast-root');
  if(!root) return;
  root.innerHTML=`<div class="toast" role="status">${escapeHtml(message)}</div>`;
  clearTimeout(toastTimer); toastTimer=setTimeout(()=>{root.innerHTML='';},2800);
}
function dialog(title,body,actions='') {
  const root=document.getElementById('modal-root');
  root.innerHTML=`<div class="overlay"><section class="dialog" role="dialog" aria-modal="true" aria-label="${escapeHtml(title)}"><div class="dialog-head"><h2>${escapeHtml(title)}</h2><button class="icon-btn" data-action="close" aria-label="Close">${icon('close')}</button></div>${body}${actions? `<div class="dialog-actions">${actions}</div>`:''}</section></div>`;
  root.querySelector('input,select,button')?.focus();
}
function createBooking(index=2) {
  dialog('Create booking',`<form id="booking-form" class="form-grid">
    <label>Customer account<select name="customer" ${workspace==='Customer'?'required':''}><option value="">Select account</option>${state.users.filter(u=>u.role==='Customer').map(u=>`<option value="${u.id}" ${u.id===selectedCustomer?'selected':''}>${escapeHtml(u.name)}</option>`).join('')}</select></label>
    <label>Pickup address<input name="pickup" data-geo autocomplete="off" required placeholder="Search pickup"></label>
    <label>Drop address<input name="drop" data-geo autocomplete="off" required placeholder="Search drop"></label>
    <label>Vehicle<select name="vehicle">${vehicles.map((v,i)=>`<option value="${i}" ${i===index?'selected':''}>${v.name} · ${v.capacity} kg</option>`).join('')}</select></label>
    <label>Driving distance (km)<input name="distance" type="number" value="" readonly placeholder="Select locations"></label>
    <label>Pickup time<select name="time"><option>ASAP</option><option>Scheduled</option></select></label>
    <div id="schedule-field" hidden><label>Scheduled pickup<input name="scheduled" type="datetime-local"></label></div>
    <label>Additional stops<input name="stops" type="number" min="0" max="5" value="0"></label>
    <div id="stop-fields" class="form-grid"></div>
    <p class="sub" id="fare-preview">Estimated fare ${money(545)}</p>
    <button class="primary" type="submit">${workspace==='Customer'?'Confirm & pay from wallet':'Create booking'}</button></form>`);
  updateFare();
}
function fareFor(v,d,stops=0) {return v.base+Math.max(0,d-5)*v.rate+stops*60;}
function updateFare() {
  const form=document.getElementById('booking-form'); if(!form)return;
  const f=new FormData(form),v=vehicles[Number(f.get('vehicle'))];
  document.getElementById('fare-preview').textContent=f.get('distance')?'Estimated fare '+money(fareFor(v,Number(f.get('distance')),Number(f.get('stops')))):'Select locations to calculate fare';
}
function updateBookingFields() {
  const form=document.getElementById('booking-form');if(!form)return;
  const schedule=form.querySelector('[name="time"]').value==='Scheduled';
  document.getElementById('schedule-field').hidden=!schedule;
  form.querySelector('[name="scheduled"]').required=schedule;
  const count=Math.min(5,Math.max(0,Number(form.querySelector('[name="stops"]').value)||0));
  const fields=document.getElementById('stop-fields');
  if(fields.children.length!==count){
    const previous=[...fields.querySelectorAll('input')].map(x=>x.value);
    fields.innerHTML=Array.from({length:count},(_,i)=>`<label>Stop ${i+1} address<input name="stop-${i}" data-geo autocomplete="off" required value="${escapeHtml(previous[i]||'')}"></label>`).join('');
  }
}
function changeWorkspace(name) {
  workspace=name;view=name==='Operations'?'Overview':name==='Customer'?'Book':'Pickup';filter='All';search='';render();
}
function changeView(name) {view=name;filter='All';search='';pageOffset=0;pageKey='';render();}
function persistRender(message) {save();render();if(message)toast(message);}
async function exportBookings() {
  const bookings=[];
  try {
    let offset=0, total=1;
    while(offset<total) {
      const params=new URLSearchParams({limit:'100',offset:String(offset),q:search,status:statusValues[filter]||''});
      const page=await request('/trips/page?'+params);
      total=page.total;bookings.push(...page.rows.map(mapTrip));
      if(!page.rows.length)break;
      offset+=page.rows.length;
    }
  } catch {toast('Export unavailable');return;}
  const rows=[['ID','Pickup','Drop','Vehicle','Partner','Fare','Status'],...bookings.map(b=>[b.id,b.pickup,b.drop,b.vehicle,b.partner,b.fare,b.status])];
  const csv=rows.map(r=>r.map(v=>'"'+String(v).replaceAll('"','""')+'"').join(',')).join('\n');
  const url=URL.createObjectURL(new Blob([csv],{type:'text/csv'}));const a=document.createElement('a');a.href=url;a.download='driftmove-bookings.csv';a.click();URL.revokeObjectURL(url);
}
function bookingDetails(id) {
  const b=state.bookings.find(x=>x.id===id);if(!b)return;
  const approved=state.partners.filter(p=>p.status==='Approved');
  dialog('Booking #DM-'+b.id,`<div class="form-grid"><p><b>Route</b> · ${escapeHtml(b.pickup)} → ${escapeHtml(b.drop)}</p>
    ${Array.isArray(b.stops)&&b.stops.length?`<p><b>Stops</b> · ${b.stops.map(escapeHtml).join(' → ')}</p>`:''}
    <p><b>Vehicle</b> · ${escapeHtml(b.vehicle)}</p><p><b>Fare</b> · ${money(b.fare)}</p><p>${chip(b.status)}</p>
    ${['Pending','Assigned','In transit'].includes(b.status)?`<label>Assign partner<select id="assign-partner">${approved.map(p=>`<option>${escapeHtml(p.name)}</option>`).join('')}</select></label>`:''}</div>`,
    `${workspace==='Operations'&&['Pending','Assigned','In transit'].includes(b.status)?`<button class="secondary" data-update="${id}" data-status="Cancelled">Cancel trip</button>`:''}
    ${workspace==='Operations'&&b.status==='Pending'? `<button class="primary" data-assign="${id}">Assign</button>`:''}
    ${workspace==='Operations'&&b.status==='Assigned'? `<button class="primary" data-update="${id}" data-status="In transit">Start trip</button>`:''}
    ${workspace==='Operations'&&b.status==='In transit'? `<button class="primary" data-update="${id}" data-status="Completed">Complete trip</button>`:''}`);
  if (workspace==='Operations' && b.status==='Pending') {
    request('/trips/'+id+'/suggested-partners').then(rows=>{
      const select=document.getElementById('assign-partner');
      if(!select)return;
      select.replaceChildren();
      rows.forEach(p=>{
        const option=document.createElement('option');option.value=p.name;
        option.textContent=p.name+(p.distanceKm==null?' · location unavailable':' · '+p.distanceKm+' km away');
        select.append(option);
      });
      if(!rows.length) {const option=document.createElement('option');option.textContent='No online partners available';select.append(option);}
    }).catch(()=>{});
  }
}
document.addEventListener('click',async e=>{
  const el=e.target.closest('button');if(!el)return;
  const d=el.dataset;
  if(d.page){pageOffset=Math.max(0,pageOffset+(d.page==='next'?pageSize:-pageSize));loadBookingPage();return;}
  if(d.workspace){changeWorkspace(d.workspace);return;}
  if(d.view){if(el.closest('#command-results'))workspace='Operations';pageOffset=0;pageKey='';changeView(d.view);return;}
  if(d.vehicle!==undefined){createBooking(Number(d.vehicle));return;}
  if(d.booking){bookingDetails(Number(d.booking));return;}
  if(d.review!==undefined){
    const p=state.partners[Number(d.review)];
    dialog('Review application',`<div class="form-grid"><p><b>Partner</b> · ${escapeHtml(p.name)}</p><p><b>Vehicle</b> · ${escapeHtml(p.vehicle)}</p><p><b>Registration</b> · ${escapeHtml(p.number)}</p><p>${chip(p.status)}</p></div>`,
      `<button class="danger" data-decision="Rejected" data-index="${d.review}">Reject</button><button class="primary" data-decision="Approved" data-index="${d.review}">Approve</button>`);return;
  }
  if(d.decision){
    const p=state.partners[Number(d.index)];
    if(apiMode){await apiChange('/partners/'+p.id+'/review','PATCH',{status:d.decision.toUpperCase()},'Application updated');return;}
    p.status=d.decision;persistRender('Application '+d.decision.toLowerCase());return;
  }
  if(d.accept||d.assign||d.update){
    const b=state.bookings.find(x=>x.id===Number(d.accept||d.assign||d.update));if(!b)return;
    if(apiMode){
      if(d.update){
        const status=Object.entries(statusNames).find(([,name])=>name===d.status)?.[0];
        await apiChange('/trips/'+b.id+'/status','PATCH',{status},'Booking updated');
      } else {
        const name=d.assign?document.getElementById('assign-partner').value:'';
        const partner=state.partners.find(p=>p.name===name);
        if(!partner){toast('Select an approved partner');return;}
        await apiChange('/trips/'+b.id+'/assign','POST',{partnerId:partner.id},'Booking assigned');
      }
      return;
    }
    if(d.accept){b.status='Assigned';}
    if(d.assign){b.partner=document.getElementById('assign-partner').value;b.status='Assigned';}
    if(d.update){b.status=d.status;}
    persistRender('Booking updated');return;
  }
  switch(d.action){
    case 'menu':document.getElementById('sidebar').classList.toggle('open');break;
    case 'retry':
      try {await loadApi();render();toast('Connected to API');}
      catch {apiError='Unavailable';render();}
      break;
    case 'close':document.getElementById('modal-root').innerHTML='';break;
    case 'create':createBooking();break;
    case 'command':dialog('Search navigation',`<div class="form-grid"><input id="command-search" placeholder="Find a page"><div id="command-results" class="form-grid">${nav.map(([name,glyph])=>`<button class="secondary" data-view="${name}">${icon(glyph)} ${name}</button>`).join('')}</div></div>`);break;
    case 'export':await exportBookings();break;
    case 'notifications':dialog('Notifications',`<p class="sub">${state.partners.filter(p=>p.status==='Under review').length} partner applications await review.</p>`,btn('View approvals','review-page'));break;
    case 'review-page':changeWorkspace('Operations');changeView('KYC approvals');break;
    case 'account':dialog('Workspace',`<div class="form-grid">${['Operations','Customer','Partner'].map(n=>`<button class="secondary" data-workspace="${n}">${n} workspace</button>`).join('')}</div>`);break;
    case 'onboard':dialog('Onboard partner',`<form id="partner-form" class="form-grid"><label>Full name<input name="name" required></label><label>Vehicle<select name="vehicle">${vehicles.map(v=>`<option>${v.name}</option>`).join('')}</select></label><label>Registration number<input name="number" required></label><button class="primary">Submit for review</button></form>`);break;
    case 'user':dialog('Add user',`<form id="user-form" class="form-grid"><label>Name<input name="name" required></label><label>Role<select name="role"><option>Admin</option><option>Onboarding Executive</option><option>Customer</option><option>Partner</option></select></label><button class="primary">Add user</button></form>`);break;
    case 'duty':{
      const partner=state.partners.find(p=>p.id===selectedPartner);
      if(partner)await apiChange('/partners/'+partner.id+'/availability','PATCH',{online:!partner.online},'Duty status updated');
      break;
    }
    case 'topup':dialog('Add demo balance',`<form id="topup-form" class="form-grid"><label>Amount (₹)<input name="amount" type="number" min="1" max="100000" required value="500"></label><button class="primary">Add balance</button></form>`);break;
    case 'cashout':dialog('Cashout',`<form id="cashout-form" class="form-grid"><p class="sub">Available above minimum · ${money(Math.max(0,state.partnerWallet-250))}</p><label>Amount (₹)<input name="amount" type="number" min="1" max="${Math.max(0,state.partnerWallet-250)}" required></label><button class="primary">Request demo cashout</button></form>`);break;
    case 'light':case 'dark':state.theme=d.action;persistRender('Theme updated');break;
    case 'reset':dialog('Reset local data?','<p class="sub">This removes changes made in this browser.</p>',btn('Reset','confirm-reset','danger'));break;
    case 'confirm-reset':state=structuredClone(initial);persistRender('Demo data restored');break;
  }
});
document.addEventListener('input',e=>{
  if(e.target.id==='command-search'){
    document.querySelectorAll('#command-results button').forEach(b=>b.hidden=!b.textContent.toLowerCase().includes(e.target.value.toLowerCase()));
  }
  if(e.target.closest('#booking-form')){updateBookingFields();updateFare();}
  if(e.target.id==='search'){
    search=e.target.value;pageOffset=0;
    clearTimeout(pageTimer);pageTimer=setTimeout(loadBookingPage,300);
  }
});
document.addEventListener('change',e=>{
  if(e.target.id==='customer-select'){selectedCustomer=Number(e.target.value);loadApi().then(render).catch(()=>toast('Account unavailable'));}
  if(e.target.id==='partner-select'){selectedPartner=Number(e.target.value);render();}
  if(e.target.id==='filter'){filter=e.target.value;pageOffset=0;render();}
  if(e.target.id==='nearby'){state.nearby=e.target.checked;save();toast('Nearby preference saved');}
  if(e.target.closest('#booking-form')){updateBookingFields();updateFare();}
});
document.addEventListener('submit',async e=>{
  const form=e.target;if(!(form instanceof HTMLFormElement))return;
  e.preventDefault();const f=new FormData(form);
  if(form.id==='booking-form'){
    const v=vehicles[Number(f.get('vehicle'))],distance=Number(f.get('distance')),stops=Number(f.get('stops'));
    const pickup=String(f.get('pickup')).trim(),drop=String(f.get('drop')).trim(),fare=fareFor(v,distance,stops);
    const addresses=[pickup,...Array.from({length:stops},(_,i)=>String(f.get('stop-'+i)||'').trim()),drop];
    if(!pickup||!drop){toast('Enter both addresses');return;}
    if(workspace==='Customer'&&!state.testWalletEnabled){toast('Test wallet payments are unavailable');return;}
    if(workspace==='Customer'&&state.customerWallet<fare){toast('Add wallet balance before booking');return;}
    if(apiMode){
      const points=selectedPoints(form);
      if(!points || !distance){toast('Select each location and wait for the driving route');return;}
      const ok=await apiChange('/trips','POST',{vehicleTypeId:v.id,points,stops:addresses,customerId:Number(f.get('customer'))||undefined,payFromWallet:workspace==='Customer',...(f.get('scheduled')?{pickupTime:new Date(String(f.get('scheduled'))).toISOString()}:{})},'Booking created');
      if(ok&&workspace==='Customer'){save();changeView('Trips');}
      return;
    }
    if(workspace==='Customer')state.customerWallet-=fare;
    state.bookings.unshift({id:Math.max(1048,...state.bookings.map(b=>b.id))+1,pickup,drop,vehicle:v.name,distance,stops:addresses.slice(1,-1),time:f.get('scheduled')||f.get('time'),fare,partner:'Unassigned',status:'Pending'});
    persistRender('Booking created');if(workspace==='Customer')changeView('Trips');
  } else if(form.id==='partner-form'){
    if(apiMode){
      const v=vehicles.find(v=>v.name===f.get('vehicle'));
      await apiChange('/partners','POST',{name:f.get('name'),vehicleTypeId:v?.id,vehicleNumber:f.get('number')},'Partner submitted for review');return;
    }
    state.partners.push({name:String(f.get('name')).trim(),vehicle:f.get('vehicle'),number:String(f.get('number')).trim(),status:'Under review'});persistRender('Partner submitted for review');
  } else if(form.id==='user-form'){
    if(apiMode){
      const roles={'Admin':'ADMIN','Onboarding Executive':'ONBOARDING_EXEC','Customer':'CUSTOMER','Partner':'PARTNER'};
      await apiChange('/users','POST',{name:f.get('name'),role:roles[f.get('role')]},'User added');return;
    }
    state.users.push({name:String(f.get('name')).trim(),role:f.get('role')});persistRender('User added');
  } else if(form.id==='topup-form'){
    if(apiMode){const wallet=walletForWorkspace();if(!wallet){toast('Select an account first');return;} await apiChange('/wallets/'+wallet.id+'/test-transaction','POST',{amount:Number(f.get('amount')),type:'TOPUP'},'Test balance added');return;}
    const key=workspace==='Partner'?'partnerWallet':'customerWallet';state[key]+=Number(f.get('amount'));persistRender('Demo balance added');
  } else if(form.id==='cashout-form'){
    const amount=Number(f.get('amount'));if(amount>state.partnerWallet-250)return;
    if(apiMode){const wallet=walletForWorkspace();if(!wallet){toast('Select an account first');return;} await apiChange('/wallets/'+wallet.id+'/test-transaction','POST',{amount,type:'WITHDRAWAL'},'Test cashout recorded');return;}
    state.partnerWallet-=amount;persistRender('Demo cashout recorded');
  }
});
document.addEventListener('keydown',e=>{
  if((e.ctrlKey||e.metaKey)&&e.key.toLowerCase()==='k'){e.preventDefault();document.querySelector('[data-action="command"]')?.click();}
  if(e.key==='Escape'){const root=document.getElementById('modal-root');if(root)root.innerHTML='';document.getElementById('sidebar')?.classList.remove('open');}
});
export function start(renderSurface) {
  mount=renderSurface;
  if(apiMode){state.bookings=[];state.partners=[];}
  render();
  if(apiMode){
    loadApi().then(render).catch(()=>{apiError='Unavailable';render();});
    setInterval(async()=>{
      if(document.hidden||document.querySelector('#modal-root .overlay')||document.activeElement?.matches('input,select,textarea'))return;
      const before=JSON.stringify([state.bookings,state.partners,state.users,state.customerWallet,state.partnerWallet,apiError]);
      try {
        await loadApi();
        if(before!==JSON.stringify([state.bookings,state.partners,state.users,state.customerWallet,state.partnerWallet,apiError]))render();
      } catch {if(!apiError){apiError='Unavailable';render();}}
    },15000);
  }
}




