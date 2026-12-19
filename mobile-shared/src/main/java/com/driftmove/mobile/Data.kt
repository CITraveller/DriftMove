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
import retrofit2.http.Path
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
data class TripRequest(val vehicleTypeId: Long, val distanceKm: Double, val stops: List<String>, val payFromDemoWallet: Boolean = true)
data class TripWire(val id: Long, val vehicle: String?, val fare: Int, val status: String, val stops: List<String>?)
data class WalletRow(val role: String, val balance: Int)
data class WalletBalance(val balance: Int)
data class WalletAction(val amount: Int, val type: String)
data class Assignment(val partnerId: Long)
interface DriftMoveApi {
    @GET("vehicles") suspend fun vehicles(): List<Vehicle>
    @GET("trips") suspend fun trips(): List<TripWire>
    @POST("trips") suspend fun create(@Body request: TripRequest): TripWire
    @POST("trips/{id}/assign") suspend fun accept(@Path("id") id: Long, @Body assignment: Assignment): TripWire
    @GET("demo/wallets") suspend fun wallets(): List<WalletRow>
    @POST("demo/wallets/{role}") suspend fun walletAction(@Path("role") role: String, @Body action: WalletAction): WalletBalance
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
    fun useDemo() { prefs.edit().remove("server").apply() }
    fun api(): DriftMoveApi = Retrofit.Builder().baseUrl(url)
        .addConverterFactory(GsonConverterFactory.create()).build().create(DriftMoveApi::class.java)
}
