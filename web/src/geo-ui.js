// Location suggestions are selected explicitly so every booking has coordinates.
let timer;
let routeVersion = 0;
const points = new WeakMap();
const searches = new WeakMap();
export function selectedPoints(form) {
  const names = ['pickup', ...Array.from({length:Number(form.elements.stops?.value || 0)},(_,i)=>'stop-'+i), 'drop'];
  const values = names.map(name => points.get(form.elements.namedItem(name)));
  return values.every(Boolean) ? values : null;
}
async function refreshRoute(form) {
  const version = ++routeVersion;
  const distance = form.elements.distance;
  if (!distance) return;
  distance.value = '';
  const selected = selectedPoints(form);
  if (!selected) { distance.dispatchEvent(new Event('change',{bubbles:true})); return; }
  try {
    const encoded = selected.map(p=>p.lng+','+p.lat).join(';');
    const response = await fetch('/api/v1/geo/route?points='+encodeURIComponent(encoded));
    if (!response.ok) throw new Error();
    const route = await response.json();
    if (version !== routeVersion || !form.isConnected) return;
    distance.value = String(Math.round(route.distanceKm*10)/10);
    distance.dispatchEvent(new Event('change',{bubbles:true}));
  } catch {
    if (version === routeVersion && form.isConnected) {
      const message = form.querySelector('#fare-preview');
      if (message) message.textContent = 'Driving route unavailable. Choose the locations again to retry.';
    }
  }
}
async function search(input, submitted=false) {
  const q = input.value.trim();
  const holder = input.parentElement;
  holder.querySelector('.geo-results')?.remove();
  if (q.length < 3) return;
  const serial = (searches.get(input)||0)+1; searches.set(input,serial);
  const results = document.createElement('div'); results.className='geo-results';
  results.textContent='Searching…'; holder.append(results);
  try {
    const response = await fetch('/api/v1/geo/search?q='+encodeURIComponent(q)+(submitted?'&submitted=1':''));
    if (!response.ok) throw new Error();
    const rows = await response.json();
    if (!input.isConnected || searches.get(input)!==serial || input.value.trim()!==q) return;
    results.replaceChildren();
    rows.forEach(place=>{
      const button=document.createElement('button'); button.type='button';
      const title=document.createElement('strong'); title.textContent=place.name;
      const subtitle=document.createElement('small'); subtitle.textContent=place.address;
      button.append(title,subtitle);
      button.onclick=()=>{
        points.set(input,{lat:place.lat,lng:place.lng});
        input.value=place.address || place.name;
        results.remove();
        refreshRoute(input.form);
      };
      results.append(button);
    });
    if (!rows.length) results.append(document.createTextNode('No places found. '));
    if (!submitted) {
      const fallback=document.createElement('button'); fallback.type='button';
      fallback.textContent='Search more places'; fallback.onclick=()=>search(input,true); results.append(fallback);
    }
  } catch {
    if (!input.isConnected || searches.get(input)!==serial) return;
    results.textContent='Search unavailable. ';
    const retry=document.createElement('button'); retry.type='button'; retry.textContent='Retry';
    retry.onclick=()=>search(input,submitted); results.append(retry);
    if (!submitted) {
      const fallback=document.createElement('button'); fallback.type='button'; fallback.textContent='Search more places';
      fallback.onclick=()=>search(input,true); results.append(fallback);
    }
  }
}
document.addEventListener('input',event=>{
  const input=event.target;
  if (!(input instanceof HTMLInputElement) || !input.matches('[data-geo]')) return;
  points.delete(input); searches.set(input,(searches.get(input)||0)+1);
  input.parentElement.querySelector('.geo-results')?.remove();
  refreshRoute(input.form);
  clearTimeout(timer); timer=setTimeout(()=>search(input),300);
});
document.addEventListener('change',event=>{
  if (event.target.matches('#booking-form [name="stops"]')) {
    const form=event.target.form;
    setTimeout(()=>refreshRoute(form),0);
  }
});

