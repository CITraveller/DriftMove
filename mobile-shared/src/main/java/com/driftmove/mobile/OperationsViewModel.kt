package com.driftmove.mobile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MobileState(
    val vehicles: List<Vehicle> = emptyList(),
    val trips: List<Trip> = emptyList(),
    val loading: Boolean = false,
    val message: String = "",
    val duty: Boolean = true,
    val nearby: Boolean = true,
    val balance: Int = 0,
    val demo: Boolean = true,
    val server: String = "",
    val recent: List<GeoPlace> = emptyList(),
    val saved: List<SavedPlace> = emptyList(),
    val bookingCreated: Boolean = false,
    val partnerRecord: PartnerRecord? = null,
    val pickups: List<Trip> = emptyList(),
    val assignedIds: Set<Long> = emptySet(),
    val radiusKm: Int = 5
)
@HiltViewModel
class OperationsViewModel @Inject constructor(
    private val provider: ApiProvider,
    private val database: DriftMoveDatabase,
    private val places: PlaceStore
) : ViewModel() {
    private val demo get() = provider.url.contains("example.invalid")
    private val partner get() = BuildConfig.WORKSPACE == "Partner"
    private val sampleVehicles = listOf(
        Vehicle(1, "3 Wheeler", 500, "1.5 × 1.2 × 1.2 m", 5, 220, 18),
        Vehicle(2, "7ft", 750, "2.1 × 1.3 × 1.5 m", 5, 300, 22),
        Vehicle(3, "8ft", 1000, "2.5 × 1.4 × 1.8 m", 5, 420, 25),
        Vehicle(4, "Pickup/Dost", 1250, "2.2 × 1.4 × 1.8 m", 5, 480, 28),
        Vehicle(5, "Tata 407", 2500, "3.1 × 1.7 × 1.9 m", 5, 650, 34),
        Vehicle(6, "Motorcycle", 20, "0.5 × 0.5 × 0.5 m", 5, 100, 12),
        Vehicle(7, "Mumbai Intercity", 3000, "4.0 × 1.8 × 2.0 m", 5, 1800, 40)
    )
    private val mutable = MutableStateFlow(MobileState())
    val state = mutable.asStateFlow()
    init { mutable.update { it.copy(recent = places.recent(), saved = places.saved()) }; refresh() }
    fun rememberPlace(place: GeoPlace) {
        places.remember(place)
        mutable.update { it.copy(recent = places.recent()) }
    }
    fun savePlace(label: String, place: GeoPlace) {
        if (label.isBlank()) return
        places.save(label.trim(), place)
        mutable.update { it.copy(saved = places.saved()) }
    }
    fun removePlace(label: String) {
        places.remove(label)
        mutable.update { it.copy(saved = places.saved()) }
    }
    fun consumeBooking() { mutable.update { it.copy(bookingCreated = false) } }
    fun refresh() = viewModelScope.launch {
        mutable.update { it.copy(loading = true, message = "", demo = demo, server = if (demo) "" else provider.url) }
        if (demo) {
            database.vehicles().put(sampleVehicles)
            if (database.trips().all().isEmpty()) {
                database.trips().put(listOf(
                    Trip(1048, "8ft", 670, "IN_TRANSIT", "Wadgaon Sheri → Kharadi"),
                    Trip(1047, "3 Wheeler", 400, "PENDING", "Baner → Hinjewadi")
                ))
            }
            val trips = database.trips().all()
            mutable.update { it.copy(vehicles = sampleVehicles, trips = trips, loading = false, message = "Local demo mode", balance = if (partner) 850 else 1200) }
            return@launch
        }
        val cached = database.vehicles().all()
        if (cached.isNotEmpty()) mutable.update { it.copy(vehicles = cached) }
        try {
            val api = provider.api()
            val vehicles = api.vehicles()
            database.vehicles().put(vehicles)
            val wire = api.trips()
            val trips = wire.map { Trip(it.id, it.vehicle, it.fare, it.status, it.stops?.joinToString(" → ") ?: "") }
            val record = if (partner && provider.partnerId > 0) api.partners().find { it.id == provider.partnerId } else null
            val pickups = if (record != null && record.online) api.pickups(record.id).map {
                Trip(it.id, it.vehicle, it.fare, it.status, it.stops?.joinToString(" → ") ?: "")
            } else emptyList()
            val balance = api.wallets().find { it.role == if (partner) "PARTNER" else "CUSTOMER" }?.balance ?: 0
            mutable.update { it.copy(vehicles = vehicles, trips = trips, loading = false, balance = balance,
                partnerRecord = record, pickups = pickups, assignedIds = wire.filter { t -> record != null && t.partnerId == record.id }.map { t -> t.id }.toSet(),
                duty = record?.online ?: false, nearby = record?.nearby ?: true, radiusKm = record?.radiusKm ?: 5) }
        } catch (_: Exception) {
            mutable.update { it.copy(loading = false, message = "Cannot reach the DriftMove API. Check the configured API address.") }
        }
    }
    suspend fun searchPlaces(query: String, submitted: Boolean = false, bias: GeoPoint? = null): List<GeoPlace>? =
        runCatching { RemoteGeoProvider(provider.api()).search(query, submitted, bias) }.getOrNull()
    suspend fun route(points: List<GeoPoint>): GeoRoute? =
        runCatching { RemoteGeoProvider(provider.api()).route(points) }.getOrNull()
    suspend fun reverse(point: GeoPoint): GeoPlace? =
        runCatching { RemoteGeoProvider(provider.api()).reverse(point) }.getOrNull()
    fun book(vehicle: Long, points: List<GeoPoint>, addresses: List<String>, goods: String = "", pickupTime: String? = null) = viewModelScope.launch {
        if (demo) {
            val v = sampleVehicles.find { it.id == vehicle } ?: return@launch
            val distance = points.zipWithNext().sumOf { (a,b) ->
                val dx = (b.lng-a.lng) * 111 * kotlin.math.cos(Math.toRadians(a.lat))
                val dy = (b.lat-a.lat) * 111
                kotlin.math.sqrt(dx*dx + dy*dy)
            }
            val fare = v.baseFare + maxOf(0.0, distance - v.baseKm) * v.perKmRate + (addresses.size - 2) * 60
            val id = (database.trips().all().maxOfOrNull { it.id } ?: 1048L) + 1
            database.trips().put(listOf(Trip(id, v.name, fare.toInt(), "PENDING", addresses.joinToString(" → "))))
            mutable.update { it.copy(bookingCreated = true) }
            refresh()
            return@launch
        }
        try {
            provider.api().create(TripRequest(vehicle, points, addresses, goodsType = goods, pickupTime = pickupTime))
            mutable.update { it.copy(message = "Booking created", bookingCreated = true) }
            refresh()
        } catch (_: Exception) { mutable.update { it.copy(message = "Booking could not be created") } }
    }
    fun accept(trip: Long, partner: Long) = viewModelScope.launch {
        if (demo) {
            val current = database.trips().all().find { it.id == trip && it.status == "PENDING" } ?: return@launch
            database.trips().put(listOf(current.copy(status = "ASSIGNED")))
            refresh()
            return@launch
        }
        try {
            provider.api().accept(trip, Assignment(partner))
            refresh()
        } catch (_: Exception) { mutable.update { it.copy(message = "Trip could not be assigned") } }
    }
    fun duty(value: Boolean) { mutable.update { it.copy(duty = value) } }
    fun nearby(value: Boolean) { mutable.update { it.copy(nearby = value) } }
    fun registerPartner(name: String, vehicle: Long, number: String) = viewModelScope.launch {
        try {
            val record = provider.api().registerPartner(PartnerRegistration(name, vehicle, number))
            provider.partnerId = record.id
            refresh()
        } catch (_: Exception) { mutable.update { it.copy(message = "Partner registration could not be submitted.") } }
    }
    fun availability(change: Availability) = viewModelScope.launch {
        val id = mutable.value.partnerRecord?.id ?: return@launch
        try {
            val record = provider.api().availability(id, change)
            val pickups = if (record.online) provider.api().pickups(id).map {
                Trip(it.id,it.vehicle,it.fare,it.status,it.stops?.joinToString(" → ") ?: "")
            } else emptyList()
            mutable.update { it.copy(partnerRecord = record, duty = record.online, nearby = record.nearby,
                radiusKm = record.radiusKm, pickups = pickups) }
        } catch (_: Exception) { mutable.update { it.copy(message = "Availability could not be updated.") } }
    }
    fun updateTrip(id: Long, status: String) = viewModelScope.launch {
        try { provider.api().status(id, TripStatus(status)); refresh() }
        catch (_: Exception) { mutable.update { it.copy(message = "Trip status could not be updated.") } }
    }
    fun refreshPickups() = viewModelScope.launch {
        val record = mutable.value.partnerRecord ?: return@launch
        if (!record.online) return@launch
        try {
            val rows = provider.api().pickups(record.id).map {
                Trip(it.id,it.vehicle,it.fare,it.status,it.stops?.joinToString(" → ") ?: "")
            }
            mutable.update { it.copy(pickups = rows) }
        } catch (_: Exception) { /* Keep the last successful list. */ }
    }
    fun connect(url: String) {
        if (provider.setUrl(url)) refresh()
        else mutable.update { it.copy(message = "Enter a valid HTTPS server address.") }
    }
    fun localDemo() { provider.useDemo(); refresh() }
    fun walletAction(amount: Int, withdrawal: Boolean) = viewModelScope.launch {
        if (amount <= 0 || (withdrawal && !partner)) return@launch
        if (demo) {
            val balance = mutable.value.balance + if (withdrawal) -amount else amount
            if (balance >= if (partner) 250 else 0) mutable.update { it.copy(balance = balance, message = "Demo balance updated") }
            else mutable.update { it.copy(message = "Insufficient available balance") }
        } else try {
            provider.api().walletAction(if (partner) "partner" else "customer",
                WalletAction(amount, if (withdrawal) "WITHDRAWAL" else "TOPUP"))
            refresh()
        } catch (_: Exception) { mutable.update { it.copy(message = "Wallet action could not be completed") } }
    }
}
