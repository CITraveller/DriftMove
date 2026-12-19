# Location search and routing

DriftMove uses a GeoProvider interface in the API and Android client. The current implementation uses Photon for search and reverse lookup, with a user-initiated Nominatim search and reverse fallback. OSRM supplies driving distance, duration and geometry. Booking fares are recalculated on the server from the route.

## Configuration

| Variable | Purpose |
| --- | --- |
| GEO_PROVIDER | Provider implementation, currently `openstreet` |
| PHOTON_BASE_URL | Photon service base URL |
| NOMINATIM_BASE_URL | Nominatim service base URL |
| OSRM_BASE_URL | OSRM service base URL |
| GEO_USER_AGENT | Identifying application user agent for provider requests |

Android builds accept `-PmapStyle=https://your-tile-provider/style.json`. With no style set, the map uses OpenStreetMap raster tiles for development. Keep map attribution visible.

Search results and route responses are cached in PostgreSQL for 24 hours. The Nominatim fallback runs only after an explicit search action, with requests serialized across instances and at least one second between calls. Public Nominatim forbids autocomplete. Review its [usage policy](https://operations.osmfoundation.org/policies/nominatim/) before deployment. Do not send private or confidential addresses to public services.

## Deployment limits

The public [Photon demo](https://github.com/komoot/photon#demo-server), [OSRM demo](https://github.com/Project-OSRM/osrm-backend/wiki/Api-usage-policy) and [OSM tile service](https://operations.osmfoundation.org/policies/tiles/) have usage limits and no service guarantee. For commercial or sustained traffic, provision suitable hosted or self-hosted services and configure their URLs. Public tiles are for development only. If a provider fails, the app offers retry or explicit search. Local address coverage in India varies and may be less complete than commercial maps. Driving estimates do not include live traffic.

A production provider can implement GeoProvider and be registered in the provider factory. Google, Ola Maps and MapmyIndia adapters are not included. The current implementation cannot switch to those services by changing an environment variable alone.

