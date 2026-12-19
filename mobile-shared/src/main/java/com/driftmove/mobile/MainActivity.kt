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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay

private fun tabLabel(name: String): Int = when (name) {
    "Home" -> R.string.nav_home
    "Orders" -> R.string.nav_orders
    "Coins" -> R.string.nav_coins
    "Payments" -> R.string.nav_payments
    "Account" -> R.string.nav_account
    "Pickup" -> R.string.nav_pickup
    "Record" -> R.string.nav_record
    "Wallet" -> R.string.nav_wallet
    "Mission" -> R.string.nav_mission
    else -> R.string.nav_profile
}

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
    var prefill by remember { mutableStateOf<GeoPlace?>(null) }
    LaunchedEffect(state.bookingCreated) {
        if (state.bookingCreated) {
            booking = false
            prefill = null
            tab = "Orders"
            model.consumeBooking()
        }
    }
    val colors = MaterialTheme.colorScheme
    if (partner) {
        PartnerLocationUpdates(model, state)
        IncomingPickup(model, state)
    }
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
                        label = { Text(stringResource(tabLabel(name))) })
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
                BookingContent(state.vehicles, model, prefill) { id, points, stops, goods, time ->
                    model.book(id, points, stops, goods, time)
                }
            } else when (tab) {
                "Home" -> {
                    Text("DriftMove Customer", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(R.string.home_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Surface(color = colors.surface, shape = MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Where to?", style = MaterialTheme.typography.titleLarge)
                            Text("Choose pickup and drop locations to book a trip.", color = colors.onSurfaceVariant)
                            Button(onClick = { prefill = null; booking = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.book_vehicle)) }
                        }
                    }
                    if (state.saved.isNotEmpty()) {
                        Text("Saved addresses", style = MaterialTheme.typography.titleLarge)
                        state.saved.forEach { saved ->
                            Surface(onClick = { prefill = saved.place; booking = true }, color = colors.surface,
                                shape = MaterialTheme.shapes.large) {
                                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                    Text(saved.label, style = MaterialTheme.typography.titleMedium)
                                    Text(saved.place.label(), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    if (state.recent.isNotEmpty()) {
                        Text("Recent places", style = MaterialTheme.typography.titleLarge)
                        state.recent.take(4).forEach { place ->
                            TextButton(onClick = { prefill = place; booking = true }) { Text(place.label()) }
                        }
                    }
                    Text("Choose a vehicle", style = MaterialTheme.typography.titleLarge)
                    state.vehicles.take(5).forEach { vehicle ->
                        VehicleRow(vehicle, false) { prefill = null; booking = true }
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
                    val rows = state.trips.filter { !partner || it.id in state.assignedIds }.filter {
                        when (filter) {
                            "Completed" -> it.status == "COMPLETED"
                            "Cancelled" -> it.status == "CANCELLED"
                            else -> it.status !in listOf("COMPLETED", "CANCELLED")
                        }
                    }
                    if (rows.isEmpty()) EmptyState("No orders here yet")
                    rows.forEach {
                        TripCard(it)
                        if (partner) PartnerTripActions(it, model)
                    }
                }
                "Pickup" -> {
                    Text("Available pickups", style = MaterialTheme.typography.headlineMedium)
                    PartnerAvailability(model, state)
                    if (state.partnerRecord == null) EmptyState("Complete registration in Profile to receive pickups.")
                    if (state.pickups.isEmpty() || !state.duty) EmptyState("No available pickups")
                    if (state.duty) state.pickups.forEach { trip ->
                        TripCard(trip)
                        Button(onClick = { state.partnerRecord?.let { model.accept(trip.id, it.id) } }) { Text("Accept trip") }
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
                    val completed = state.trips.count { it.id in state.assignedIds && it.status == "COMPLETED" }
                    Text("Completed deliveries · $completed")
                    LinearProgressIndicator(progress = { if (completed > 0) 1f else 0f }, modifier = Modifier.fillMaxWidth())
                    Text(if (completed > 0) "First delivery completed" else "Complete your first delivery")
                }
                "Account", "Profile" -> {
                    Text(if (partner) "Profile" else "Account", style = MaterialTheme.typography.headlineMedium)
                    var accountMenu by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { accountMenu = true }) {
                            Text(state.users.find { it.id == state.userId }?.name ?: "Select test account")
                        }
                        DropdownMenu(accountMenu, { accountMenu = false }) {
                            state.users.forEach { user ->
                                DropdownMenuItem(text = { Text(user.name) }, onClick = {
                                    model.selectUser(user.id); accountMenu = false
                                })
                            }
                        }
                    }
                    if (state.users.isEmpty()) Text("Create an account in the operations console first.")
                    if (partner) PartnerOnboarding(model, state)
                    Surface(color = colors.surface, shape = MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("DriftMove ${BuildConfig.WORKSPACE}", style = MaterialTheme.typography.titleLarge)
                            Text("API server")
                            var server by remember(state.server) { mutableStateOf(state.server) }
                            OutlinedTextField(server, { server = it }, label = { Text("Test server address") }, singleLine = true)
                            Button(onClick = { model.connect(server) }) { Text("Connect") }
                        }
                    }
                    if (!partner) SavedAddresses(model, state.saved)
                }
            }
        }
    }
}

@Composable
fun EmptyState(label: String) {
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
fun VehicleRow(vehicle: Vehicle, selected: Boolean, onClick: () -> Unit) {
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


