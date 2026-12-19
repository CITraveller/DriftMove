package com.driftmove.mobile

import android.content.Context
import androidx.room.*
import com.google.gson.annotations.SerializedName
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PATCH
import retrofit2.http.Path
import retrofit2.http.Query as HttpQuery
import javax.inject.Singleton

@Entity(tableName = "vehicles")
data class Vehicle(
    @PrimaryKey val id: Long,
    val name: String,
    @SerializedName("capacity_kg") val capacityKg: Int,
    val dimensions: String,
    @SerializedName("base_km") val baseKm: Int,
    @SerializedName("base_fare") val baseFare: Int,
    @SerializedName("per_km_rate") val perKmRate: Int
)
@Entity(tableName = "trips")
data class Trip(@PrimaryKey val id: Long, val vehicle: String?, val fare: Int, val status: String, val route: String = "")
data class GeoPoint(val lat: Double, val lng: Double)
data class GeoPlace(val name: String, val address: String, val lat: Double, val lng: Double, val distanceKm: Double? = null) {
    fun point() = GeoPoint(lat, lng)
    fun label() = address.ifBlank { name }
}
data class GeoRoute(val distanceKm: Double, val durationSeconds: Double, val coordinates: List<List<Double>>)
interface GeoProvider {
    suspend fun search(query: String, submitted: Boolean = false, bias: GeoPoint? = null): List<GeoPlace>
    suspend fun reverse(point: GeoPoint): GeoPlace?
    suspend fun route(points: List<GeoPoint>): GeoRoute
}
class RemoteGeoProvider(private val api: DriftMoveApi) : GeoProvider {
    override suspend fun search(query: String, submitted: Boolean, bias: GeoPoint?) =
        api.geoSearch(query, if (submitted) 1 else 0, bias?.lat, bias?.lng)
    override suspend fun reverse(point: GeoPoint) = api.geoReverse(point.lat, point.lng)
    override suspend fun route(points: List<GeoPoint>) =
        api.geoRoute(points.joinToString(";") { "${it.lng},${it.lat}" })
}
data class TripRequest(val vehicleTypeId: Long, val points: List<GeoPoint>, val stops: List<String>,
    val customerId: Long? = null, val payFromWallet: Boolean = false, val goodsType: String = "", val pickupTime: String? = null)
data class TripWire(val id: Long, val vehicle: String?, val fare: Int, val status: String, val stops: List<String>?,
    @SerializedName("partner_id") val partnerId: Long? = null)
data class PartnerRecord(val id: Long, val name: String,
    @SerializedName("user_id") val userId: Long?,
    @SerializedName("vehicle_type_id") val vehicleTypeId: Long?,
    @SerializedName("vehicle_number") val vehicleNumber: String,
    @SerializedName("kyc_status") val status: String,
    @SerializedName("reject_reason") val rejectReason: String?,
    @SerializedName("is_online") val online: Boolean,
    @SerializedName("nearby_only") val nearby: Boolean,
    @SerializedName("nearby_radius_km") val radiusKm: Int)
data class PartnerRegistration(val name: String, val vehicleTypeId: Long, val vehicleNumber: String, val userId: Long? = null)
data class Availability(val online: Boolean? = null, val nearby: Boolean? = null, val radiusKm: Int? = null, val point: GeoPoint? = null)
data class TripStatus(val status: String)
data class UserRow(val id: Long, val name: String, val role: String)
data class WalletRow(val id: Long, @SerializedName("user_id") val userId: Long, val role: String, val balance: Int)
data class WalletList(val testEnabled: Boolean, val rows: List<WalletRow>)
data class WalletBalance(val balance: Int)
data class WalletAction(val amount: Int, val type: String)
data class Assignment(val partnerId: Long)
interface DriftMoveApi {
    @GET("partners") suspend fun partners(): List<PartnerRecord>
    @POST("partners") suspend fun registerPartner(@Body request: PartnerRegistration): PartnerRecord
    @PATCH("partners/{id}/availability") suspend fun availability(@Path("id") id: Long, @Body request: Availability): PartnerRecord
    @GET("partners/{id}/pickups") suspend fun pickups(@Path("id") id: Long): List<TripWire>
    @PATCH("trips/{id}/status") suspend fun status(@Path("id") id: Long, @Body request: TripStatus): TripWire
    @GET("geo/search") suspend fun geoSearch(@HttpQuery("q") query: String, @HttpQuery("submitted") submitted: Int,
        @HttpQuery("lat") lat: Double?, @HttpQuery("lng") lng: Double?): List<GeoPlace>
    @GET("geo/reverse") suspend fun geoReverse(@HttpQuery("lat") lat: Double, @HttpQuery("lng") lng: Double): GeoPlace?
    @GET("geo/route") suspend fun geoRoute(@HttpQuery("points") points: String): GeoRoute
    @GET("vehicles") suspend fun vehicles(): List<Vehicle>
    @GET("trips") suspend fun trips(): List<TripWire>
    @POST("trips") suspend fun create(@Body request: TripRequest): TripWire
    @POST("trips/{id}/assign") suspend fun accept(@Path("id") id: Long, @Body assignment: Assignment): TripWire
    @GET("users") suspend fun users(): List<UserRow>
    @GET("wallets") suspend fun wallets(): WalletList
    @POST("wallets/{id}/test-transaction") suspend fun walletAction(@Path("id") id: Long, @Body action: WalletAction): WalletBalance
}
@Dao interface TripDao {
    @Query("SELECT * FROM trips ORDER BY id DESC") suspend fun all(): List<Trip>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(trips: List<Trip>)
}
@Dao interface VehicleDao {
    @Query("SELECT * FROM vehicles ORDER BY baseFare") suspend fun all(): List<Vehicle>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(vehicles: List<Vehicle>)
}
@Database(entities = [Vehicle::class, Trip::class], version = 1, exportSchema = false)
abstract class DriftMoveDatabase : RoomDatabase() {
    abstract fun vehicles(): VehicleDao
    abstract fun trips(): TripDao
}

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides @Singleton fun database(@ApplicationContext context: Context): DriftMoveDatabase =
        Room.databaseBuilder(context, DriftMoveDatabase::class.java, "driftmove.db").build()
}

@Singleton
class ApiProvider @javax.inject.Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("driftmove_settings", Context.MODE_PRIVATE)
    val url: String get() = prefs.getString("server", BuildConfig.API_URL) ?: BuildConfig.API_URL
    fun setUrl(value: String): Boolean {
        val trimmed = value.trim()
        val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return false
        if (uri.scheme != "https" || uri.host.isNullOrBlank()) return false
        val base = trimmed.trimEnd('/')
        prefs.edit().putString("server", if (base.endsWith("/api/v1")) "$base/" else "$base/api/v1/").apply()
        return true
    }
    var partnerId: Long
        get() = prefs.getLong("partnerId", 0)
        set(value) { prefs.edit().putLong("partnerId", value).apply() }
    var userId: Long
        get() = prefs.getLong("userId", 0)
        set(value) { prefs.edit().putLong("userId", value).apply() }
    fun api(): DriftMoveApi = Retrofit.Builder().baseUrl(url)
        .addConverterFactory(GsonConverterFactory.create()).build().create(DriftMoveApi::class.java)
}
