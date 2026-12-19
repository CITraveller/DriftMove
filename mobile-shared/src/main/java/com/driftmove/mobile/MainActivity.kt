package com.driftmove.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint

private val Orange = Color(0xFFF26B21)
private val Background = Color(0xFFF5F6F8)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model: OperationsViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DriftMoveScreen(model) }
    }
}

@Composable
private fun DriftMoveScreen(model: OperationsViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val partner = BuildConfig.WORKSPACE == "Partner"
    val tabs = if (partner) listOf("Pickup", "Record", "Wallet", "Mission", "Profile")
        else listOf("Book", "Trips", "Wallet", "Profile")
    var tab by remember { mutableStateOf(tabs.first()) }
    MaterialTheme(colorScheme = lightColorScheme(primary = Orange, background = Background)) {
        Scaffold(
            containerColor = Background,
            topBar = {
                Row(Modifier.fillMaxWidth().background(Color.White).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Image(painterResource(R.drawable.brand), "DriftMove", Modifier.width(110.dp).height(42.dp))
                    TextButton(onClick = { model.refresh() }) { Text("Refresh", color = Orange) }
                    Text(BuildConfig.WORKSPACE, color = Orange, style = MaterialTheme.typography.labelLarge)
                }
            },
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
                    tabs.forEachIndexed { index, name ->
                        NavigationBarItem(selected = tab == name, onClick = { tab = name },
                            icon = { Text(listOf("◉", "▤", "₹", "☆", "●")[index]) },
                            label = { Text(name) })
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (state.message.isNotBlank()) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.padding(12.dp)) {
                            Text(state.message, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { model.refresh() }) { Text("Refresh") }
                        }
                    }
                }
                when (tab) {
                    "Book" -> BookingContent(state.vehicles) { id, distance, stops -> model.book(id, distance, stops) }
                    "Trips", "Record" -> {
                        Text(if (partner) "Trip record" else "My trips", style = MaterialTheme.typography.headlineMedium)
                        if (state.trips.isEmpty()) Text("No orders yet.")
                        state.trips.forEach { TripCard(it) }
                    }
                    "Pickup" -> {
                        Text("Available pickups", style = MaterialTheme.typography.headlineMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("On duty", Modifier.weight(1f))
                            Switch(state.duty, { model.duty(it) })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Nearby trips preference", Modifier.weight(1f))
                            Switch(state.nearby, { model.nearby(it) })
                        }
                        var partnerId by remember { mutableStateOf("1") }
                        OutlinedTextField(partnerId, { partnerId = it }, label = { Text("Partner ID") }, singleLine = true)
                        val available = state.trips.filter { it.status == "PENDING" }
                        if (available.isEmpty() || !state.duty) Text("No orders yet.")
                        if (state.duty) available.forEach { trip ->
                            TripCard(trip)
                            Button(onClick = { partnerId.toLongOrNull()?.let { model.accept(trip.id, it) } },
                                enabled = (partnerId.toLongOrNull() ?: 0L) > 0) { Text("Accept trip") }
                        }
                    }
                    "Wallet" -> {
                        var amount by remember { mutableStateOf("500") }
                        Text("My wallet", style = MaterialTheme.typography.headlineMedium)
                        Card(colors = CardDefaults.cardColors(containerColor = Orange)) {
                            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                                Text("Balance", color = Color.White)
                                Text("₹${state.balance}", color = Color.White, style = MaterialTheme.typography.headlineMedium)
                            }
                        }
                        Text("Demo transactions only")
                        OutlinedTextField(amount, { amount = it }, label = { Text("Amount in rupees") }, singleLine = true)
                        Button(onClick = { amount.toIntOrNull()?.let { model.walletAction(it, false) } }) { Text("Add demo balance") }
                        if (partner) {
                            Text("Minimum balance ₹250")
                            OutlinedButton(onClick = { amount.toIntOrNull()?.let { model.walletAction(it, true) } }) { Text("Demo cashout") }
                        }
                    }
                    "Mission" -> {
                        Text("Missions", style = MaterialTheme.typography.headlineMedium)
                        Text("Complete your first delivery to finish this milestone.")
                    }
                    "Profile" -> {
                        var server by remember(state.server) { mutableStateOf(state.server) }
                        Text("Profile", style = MaterialTheme.typography.headlineMedium)
                        Text("DriftMove ${BuildConfig.WORKSPACE}")
                        if (partner) Text("Verification progress is available after account onboarding is connected.")
                        Text("Live testing", style = MaterialTheme.typography.titleLarge)
                        Text(if (state.demo) "Local demo mode" else "Connected to test server")
                        OutlinedTextField(server, { server = it }, label = { Text("Test server HTTPS address") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Button(onClick = { model.connect(server) }) { Text("Connect to test server") }
                        OutlinedButton(onClick = { model.localDemo() }) { Text("Use local demo") }
                    }
                }
            }
        }
    }
}

@Composable
private fun TripCard(trip: Trip) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("#DM-${trip.id}", style = MaterialTheme.typography.titleMedium)
            Text("${trip.vehicle ?: "Vehicle"} · ${trip.status}")
            if (trip.route.isNotBlank()) Text(trip.route, style = MaterialTheme.typography.bodySmall)
            Text("₹${trip.fare}", color = Orange, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun BookingContent(vehicles: List<Vehicle>, onBook: (Long, Double, List<String>) -> Unit) {
    var pickup by remember { mutableStateOf("") }
    var drop by remember { mutableStateOf("") }
    var distance by remember { mutableStateOf("10") }
    var stop by remember { mutableStateOf("") }
    var showStop by remember { mutableStateOf(false) }
    var selected by remember(vehicles) { mutableStateOf(vehicles.firstOrNull()) }
    Text("Book a trip", style = MaterialTheme.typography.headlineMedium)
    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Pickup ASAP", color = Orange, style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(pickup, { pickup = it }, label = { Text("Pickup address") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(drop, { drop = it }, label = { Text("Drop address") }, modifier = Modifier.fillMaxWidth())
            if (showStop) OutlinedTextField(stop, { stop = it }, label = { Text("Additional stop") }, modifier = Modifier.fillMaxWidth())
            else TextButton(onClick = { showStop = true }) { Text("+ Add stop") }
            OutlinedTextField(distance, { distance = it }, label = { Text("Distance in km") }, modifier = Modifier.fillMaxWidth())
        }
    }
    Text("Select vehicle", style = MaterialTheme.typography.titleLarge)
    if (vehicles.isEmpty()) Text("Vehicle list is unavailable until the API is connected.")
    vehicles.forEach { vehicle ->
        Card(onClick = { selected = vehicle },
            colors = CardDefaults.cardColors(containerColor = if (selected == vehicle) Color(0xFFFFE9DC) else Color.White)) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Text(vehicle.name, style = MaterialTheme.typography.titleMedium)
                Text("${vehicle.capacityKg} kg · ${vehicle.dimensions}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    val vehicle = selected
    val km = distance.toDoubleOrNull() ?: 0.0
    if (vehicle != null) {
        val fare = vehicle.baseFare + maxOf(0.0, km - vehicle.baseKm) * vehicle.perKmRate + if (showStop && stop.isNotBlank()) 60 else 0
        Text("Estimated fare · ₹${fare.toInt()}", style = MaterialTheme.typography.titleLarge)
        Button(onClick = {
            val addresses = listOf(pickup) + (if (showStop && stop.isNotBlank()) listOf(stop) else emptyList()) + listOf(drop)
            onBook(vehicle.id, km, addresses)
        }, enabled = pickup.isNotBlank() && drop.isNotBlank() && km > 0, modifier = Modifier.fillMaxWidth()) {
            Text("Confirm booking")
        }
    }
}
