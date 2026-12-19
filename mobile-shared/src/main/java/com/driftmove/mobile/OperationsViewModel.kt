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
    val server: String = "",
    val recent: List<GeoPlace> = emptyList(),
    val saved: List<SavedPlace> = emptyList(),
    val bookingCreated: Boolean = false,
    val partnerRecord: PartnerRecord? = null,
    val pickups: List<Trip> = emptyList(),
    val assignedIds: Set<Long> = emptySet(),
    val radiusKm: Int = 5,
    val users: List<UserRow> = emptyList(),
    val userId: Long = 0,
    val walletId: Long = 0,
    val testWalletEnabled: Boolean = false
)
@HiltViewModel
class OperationsViewModel @Inject constructor(
    private val provider: ApiProvider,
    private val database: DriftMoveDatabase,
    private val places: PlaceStore
) : ViewModel() {
    private val partner get() = BuildConfig.WORKSPACE == "Partner"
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
        mutable.update { it.copy(loading = true, message = "", server = provider.url) }
        try {
            val api = provider.api()
            val vehicles = api.vehicles()
            database.vehicles().put(vehicles)
            val wire = api.trips()
            val trips = wire.map { Trip(it.id, it.vehicle, it.fare, it.status, it.stops?.joinToString(" → ") ?: "") }
            val users = api.users().filter { it.role == if (partner) "PARTNER" else "CUSTOMER" }
            val record = if (partner && provider.userId > 0) api.partners().find { it.userId == provider.userId } else null
            val pickups = if (record != null && record.online) api.pickups(record.id).map {
                Trip(it.id, it.vehicle, it.fare, it.status, it.stops?.joinToString(" → ") ?: "")
            } else emptyList()
            val wallets = api.wallets()
            val wallet = wallets.rows.find { it.userId == provider.userId }
            val balance = wallet?.balance ?: 0
            mutable.update { it.copy(vehicles = vehicles, trips = trips, loading = false, balance = balance,
                partnerRecord = record, pickups = pickups, assignedIds = wire.filter { t -> record != null && t.partnerId == record.id }.map { t -> t.id }.toSet(),
                duty = record?.online ?: false, nearby = record?.nearby ?: true, radiusKm = record?.radiusKm ?: 5,
                users = users, userId = provider.userId, walletId = wallet?.id ?: 0, testWalletEnabled = wallets.testEnabled) }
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
        try {
            val userId = mutable.value.userId
            if (userId <= 0 || !mutable.value.testWalletEnabled) {
                mutable.update { it.copy(message = "Select a test account with wallet payments enabled in Account.") }
                return@launch
            }
            provider.api().create(TripRequest(vehicle, points, addresses, customerId = userId, payFromWallet = true,
                goodsType = goods, pickupTime = pickupTime))
            mutable.update { it.copy(message = "Booking created", bookingCreated = true) }
            refresh()
        } catch (_: Exception) { mutable.update { it.copy(message = "Booking could not be created") } }
    }
    fun accept(trip: Long, partner: Long) = viewModelScope.launch {
        try {
            provider.api().accept(trip, Assignment(partner))
            refresh()
        } catch (_: Exception) { mutable.update { it.copy(message = "Trip could not be assigned") } }
    }
    fun registerPartner(name: String, vehicle: Long, number: String) = viewModelScope.launch {
        try {
            if (provider.userId <= 0) { mutable.update { it.copy(message = "Select a partner account first.") }; return@launch }
            val record = provider.api().registerPartner(PartnerRegistration(name, vehicle, number, provider.userId))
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
    fun selectUser(id: Long) {
        provider.userId = id
        refresh()
    }
    fun walletAction(amount: Int, withdrawal: Boolean) = viewModelScope.launch {
        if (amount <= 0 || (withdrawal && !partner)) return@launch
        try {
            val wallet = mutable.value.walletId
            if (wallet <= 0 || !mutable.value.testWalletEnabled) {
                mutable.update { it.copy(message = "Test wallet is unavailable.") }; return@launch
            }
            provider.api().walletAction(wallet, WalletAction(amount, if (withdrawal) "WITHDRAWAL" else "TOPUP"))
            refresh()
        } catch (_: Exception) { mutable.update { it.copy(message = "Wallet action could not be completed") } }
    }
}
