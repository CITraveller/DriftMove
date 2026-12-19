import * as L from 'leaflet';
import 'leaflet/dist/leaflet.css';
let map;
export function clearDispatchMap() {
  if (map) { map.remove(); map = undefined; }
}
export async function mountDispatchMap() {
  const element = document.getElementById('dispatch-map');
  if (!element) return;
  try {
    const response = await fetch('/api/v1/reports/active-locations');
    if (!response.ok) throw new Error();
    const trips = await response.json();
    if (!element.isConnected) return;
    map = L.map(element).setView([18.52,73.86],10);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom:19, attribution:'&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
    }).addTo(map);
    const bounds = [];
    trips.forEach(trip => {
      const hasLocation = trip.last_lat != null && trip.last_lng != null;
      const p = hasLocation ? [trip.last_lat,trip.last_lng] : [trip.pickup?.lat,trip.pickup?.lng];
      if (!p.every(Number.isFinite)) return;
      bounds.push(p);
      const label = document.createElement('span');
      label.textContent = '#DM-'+trip.id+' · '+(trip.partner || 'Unassigned')+' · '+
        (hasLocation ? 'Last reported '+(trip.location_updated_at ? new Date(trip.location_updated_at).toLocaleString() : '') : 'Pickup location');
      L.circleMarker(p,{radius:8,color:'#fff',weight:2,fillColor:hasLocation?'#f26b21':'#64748b',fillOpacity:1})
        .addTo(map).bindTooltip(label);
    });
    if (bounds.length) map.fitBounds(bounds,{padding:[30,30],maxZoom:14});
  } catch {
    if (element.isConnected) element.textContent='Map locations are temporarily unavailable.';
  }
}

