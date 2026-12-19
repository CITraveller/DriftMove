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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model: OperationsViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DriftTheme { DriftScreen(model) } }
    }
}

@Composable
private fun DriftScreen(model: OperationsViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val partner = BuildConfig.WORKSPACE == "Partner"
    val tabs = if (partner) listOf("Pickup", "Record", "Wallet", "Mission", "Profile")
        else listOf("Home", "Orders", "Coins", "Payments", "Account")
    var tab by rememberSaveable { mutableStateOf(tabs.first()) }
    var booking by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Scaffold(
        containerColor = colors.background,
        topBar = {
            Row(Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Image(painterResource(R.drawable.brand), "DriftMove", Modifier.width(110.dp).height(42.dp))
                TextButton(onClick = { model.refresh() }) { Text("Refresh") }
                Text(BuildConfig.WORKSPACE, color = colors.primary, style = MaterialTheme.typography.labelLarge)
            }
        },
        bottomBar = {
            if (!booking) NavigationBar(containerColor = colors.surface) {
                tabs.forEachIndexed { index, name ->
                    NavigationBarItem(selected = tab == name, onClick = { tab = name },
                        icon = { Text(listOf("⌂", "▤", "◉", "₹", "●")[index]) },
                        label = { Text(name) })
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.message.isNotBlank()) {
                Surface(color = colors.surface, shape = MaterialTheme.shapes.medium) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(state.message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { model.refresh() }) { Text("Retry") }
                    }
                }
            }
            if (booking) {
                TextButton(onClick = { booking = false }) { Text("← Back") }
                BookingContent(state.vehicles) { id, distance, stops ->
                    model.book(id, distance, stops)
                    booking = false
                    tab = "Orders"
                }
            } else when (tab) {
                "Home" -> {
                    Text("DriftMove Customer", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                    Text("Where are we moving?", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Surface(color = colors.surface, shape = MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Where to?", style = MaterialTheme.typography.titleLarge)
                            Text("Choose pickup and drop locations to book a trip.", color = colors.onSurfaceVariant)
                            Button(onClick = { booking = true }, modifier = Modifier.fillMaxWidth()) { Text("Book a vehicle") }
                        }
                    }
                    Text("Choose a vehicle", style = MaterialTheme.typography.titleLarge)
                    state.vehicles.take(5).forEach { vehicle ->
                        VehicleRow(vehicle, false) { booking = true }
                    }
                    if (state.trips.any { it.status in listOf("ASSIGNED", "IN_TRANSIT") }) {
                        Text("Ongoing trip", style = MaterialTheme.typography.titleLarge)
                        state.trips.filter { it.status in listOf("ASSIGNED", "IN_TRANSIT") }.forEach { TripCard(it) }
                    }
                }
                "Orders", "Record" -> {
                    Text(if (partner) "Trip record" else "My orders", style = MaterialTheme.typography.headlineMedium)
                    var filter by rememberSaveable { mutableStateOf("Ongoing") }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Ongoing", "Completed", "Cancelled").forEach {
                            FilterChip(selected = filter == it, onClick = { filter = it }, label = { Text(it) })
                        }
                    }
                    val rows = state.trips.filter {
                        when (filter) {
                            "Completed" -> it.status == "COMPLETED"
                            "Cancelled" -> it.status == "CANCELLED"
                            else -> it.status !in listOf("COMPLETED", "CANCELLED")
                        }
                    }
                    if (rows.isEmpty()) EmptyState("No orders here yet")
                    rows.forEach { TripCard(it) }
                }
                "Pickup" -> {
                    Text("Available pickups", style = MaterialTheme.typography.headlineMedium)
                    Surface(color = colors.surface, shape = MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("On duty", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Switch(state.duty, { model.duty(it) })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Nearby trips", Modifier.weight(1f))
                                Switch(state.nearby, { model.nearby(it) })
                            }
                        }
                    }
                    var partnerId by rememberSaveable { mutableStateOf("") }
                    OutlinedTextField(partnerId, { partnerId = it }, label = { Text("Partner ID") }, singleLine = true)
                    val available = state.trips.filter { it.status == "PENDING" }
                    if (available.isEmpty() || !state.duty) EmptyState("No available pickups")
                    if (state.duty) available.forEach { trip ->
                        TripCard(trip)
                        Button(onClick = { partnerId.toLongOrNull()?.let { model.accept(trip.id, it) } },
                            enabled = (partnerId.toLongOrNull() ?: 0) > 0) { Text("Accept trip") }
                    }
                }
                "Coins" -> {
                    Text("Coins & Rewards", style = MaterialTheme.typography.headlineMedium)
                    Surface(color = DriftPurple, shape = MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(20.dp)) {
                            Text("Your rewards", color = Color.White, style = MaterialTheme.typography.titleMedium)
                            Text("Rewards are not connected yet.", color = Color.White)
                        }
                    }
                    EmptyState("No reward history available")
                }
                "Payments", "Wallet" -> {
                    var amount by rememberSaveable { mutableStateOf("") }
                    Text(if (partner) "My wallet" else "Payments", style = MaterialTheme.typography.headlineMedium)
                    Surface(color = DriftOrange, shape = MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(20.dp)) {
                            Text("Wallet balance", color = Color.White)
                            Text("₹${state.balance}", color = Color.White, style = MaterialTheme.typography.headlineLarge)
                        }
                    }
                    Text("Test wallet", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(amount, { amount = it }, label = { Text("Amount in rupees") }, singleLine = true)
                    Button(onClick = { amount.toIntOrNull()?.let { model.walletAction(it, false) } },
                        enabled = (amount.toIntOrNull() ?: 0) > 0) { Text("Add test balance") }
                    if (partner) {
                        Text("Minimum balance ₹250")
                        OutlinedButton(onClick = { amount.toIntOrNull()?.let { model.walletAction(it, true) } },
                            enabled = (amount.toIntOrNull() ?: 0) > 0) { Text("Test cashout") }
                    }
                }
                "Mission" -> {
                    Text("Missions", style = MaterialTheme.typography.headlineMedium)
                    EmptyState("No missions available")
                }
                "Account", "Profile" -> {
                    Text(if (partner) "Profile" else "Account", style = MaterialTheme.typography.headlineMedium)
                    Surface(color = colors.surface, shape = MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("DriftMove ${BuildConfig.WORKSPACE}", style = MaterialTheme.typography.titleLarge)
                            Text(if (state.demo) "Local demo mode" else "Connected to test server")
                            var server by remember(state.server) { mutableStateOf(state.server) }
                            OutlinedTextField(server, { server = it }, label = { Text("Test server address") }, singleLine = true)
                            Button(onClick = { model.connect(server) }) { Text("Connect") }
                        }
                    }
                    EmptyState("Saved addresses and profile details are not connected yet")
                }
            }
        }
    }
}

@Composable
private fun EmptyState(label: String) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
        Text(label, Modifier.fillMaxWidth().padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TripCard(trip: Trip) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large, tonalElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("#DM-${trip.id}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                AssistChip(onClick = {}, label = { Text(trip.status.replace('_', ' ')) })
            }
            Text(trip.vehicle ?: "Vehicle")
            if (trip.route.isNotBlank()) Text(trip.route, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("₹${trip.fare}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun VehicleRow(vehicle: Vehicle, selected: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large, tonalElevation = 1.dp) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            VehicleArt(vehicle.name)
            Column(Modifier.weight(1f)) {
                Text(vehicle.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("${vehicle.capacityKg} kg · ${vehicle.dimensions}", style = MaterialTheme.typography.bodySmall)
            }
            if (selected) Text("✓", color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun BookingContent(vehicles: List<Vehicle>, onBook: (Long, Double, List<String>) -> Unit) {
    var pickup by rememberSaveable { mutableStateOf("") }
    var drop by rememberSaveable { mutableStateOf("") }
    var distance by rememberSaveable { mutableStateOf("") }
    var stop by rememberSaveable { mutableStateOf("") }
    var showStop by rememberSaveable { mutableStateOf(false) }
    var selected by remember(vehicles) { mutableStateOf(vehicles.firstOrNull()) }
    var review by rememberSaveable { mutableStateOf(false) }
    val km = distance.toDoubleOrNull() ?: 0.0
    val vehicle = selected
    val fare = if (vehicle != null) vehicle.baseFare + maxOf(0.0, km - vehicle.baseKm) * vehicle.perKmRate +
        if (showStop && stop.isNotBlank()) 60 else 0 else 0.0
    if (review && vehicle != null) {
        Text("Review booking", style = MaterialTheme.typography.headlineMedium)
        VehicleRow(vehicle, true) {}
        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pickup · $pickup")
                if (showStop && stop.isNotBlank()) Text("Stop · $stop")
                Text("Drop · $drop")
                Text("Distance · $km km")
                HorizontalDivider()
                Text("Estimated fare · ₹${fare.toInt()}", style = MaterialTheme.typography.titleLarge)
            }
        }
        Button(onClick = {
            onBook(vehicle.id, km, listOf(pickup) + (if (showStop && stop.isNotBlank()) listOf(stop) else emptyList()) + listOf(drop))
        }, modifier = Modifier.fillMaxWidth()) { Text("Confirm booking") }
        TextButton(onClick = { review = false }) { Text("Edit details") }
    } else {
        Text("Book a trip", style = MaterialTheme.typography.headlineMedium)
        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(pickup, { pickup = it }, label = { Text("Pickup address") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(drop, { drop = it }, label = { Text("Drop address") }, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { val previous = pickup; pickup = drop; drop = previous }) { Text("Swap locations") }
                if (showStop) OutlinedTextField(stop, { stop = it }, label = { Text("Additional stop") }, modifier = Modifier.fillMaxWidth())
                else TextButton(onClick = { showStop = true }) { Text("+ Add stop") }
                OutlinedTextField(distance, { distance = it }, label = { Text("Distance in km") }, modifier = Modifier.fillMaxWidth())
            }
        }
        Text("Select vehicle", style = MaterialTheme.typography.titleLarge)
        if (vehicles.isEmpty()) EmptyState("Vehicle list unavailable")
        vehicles.forEach { VehicleRow(it, it == selected) { selected = it } }
        if (vehicle != null) {
            Text("Estimated fare · ₹${fare.toInt()}", style = MaterialTheme.typography.titleLarge)
            Button(onClick = { review = true }, enabled = pickup.isNotBlank() && drop.isNotBlank() && km > 0,
                modifier = Modifier.fillMaxWidth()) { Text("Review booking") }
        }
    }
}

