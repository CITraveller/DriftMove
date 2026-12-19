package com.driftmove.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun LocationField(label: String, place: GeoPlace?, model: OperationsViewModel, bias: GeoPoint? = null, onPlace: (GeoPlace?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(place?.label() ?: "") }
    var results by remember { mutableStateOf<List<GeoPlace>>(emptyList()) }
    var message by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    var mapOpen by remember { mutableStateOf(false) }
    var rationale by remember { mutableStateOf(false) }
    val locate: () -> Unit = {
        try {
            LocationServices.getFusedLocationProviderClient(context)
                .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, CancellationTokenSource().token)
                .addOnSuccessListener { location ->
                    if (location == null) message = "Current location unavailable."
                    else scope.launch {
                        val found = model.reverse(GeoPoint(location.latitude, location.longitude))
                        if (found == null) message = "Address lookup unavailable."
                        else { query = found.label(); onPlace(found); message = "" }
                    }
                }.addOnFailureListener { message = "Current location unavailable." }
        } catch (_: SecurityException) { message = "Location permission is required." }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) locate() else message = "Location permission was declined."
    }
    LaunchedEffect(place) { if (place != null) query = place.label() }
    LaunchedEffect(query, place, submitted) {
        results = emptyList()
        if (query.trim().length < 3 || place?.label() == query) { message = ""; return@LaunchedEffect }
        delay(300)
        message = "Searching…"
        val found = model.searchPlaces(query.trim(), submitted, bias)
        results = found ?: emptyList()
        message = when {
            found == null -> "Search unavailable. Please retry."
            found.isEmpty() -> "No places found."
            else -> ""
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(query, {
            query = it
            submitted = false
            if (place != null) onPlace(null)
        }, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
        results.forEach { result ->
            TextButton(onClick = {
                query = result.label()
                onPlace(result)
                results = emptyList()
                message = ""
            }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    Text(result.name, style = MaterialTheme.typography.titleSmall)
                    Text(result.address + (result.distanceKm?.let { " · $it km" } ?: ""), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (query.trim().length >= 3 && place == null && !submitted) {
            TextButton(onClick = { submitted = true }) { Text("Search more places") }
        }
        Row {
            TextButton(onClick = { mapOpen = true }) { Text("Select on map") }
            TextButton(onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) locate()
                else rationale = true
            }) { Text("Current location") }
        }
    }
    if (rationale) AlertDialog(onDismissRequest = { rationale = false },
        title = { Text("Use current location") },
        text = { Text("Allow location access to find the address near you.") },
        confirmButton = { TextButton(onClick = {
            rationale = false
            permission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
        }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = { rationale = false }) { Text("Cancel") } })
    if (mapOpen) {
        var center by remember { mutableStateOf(place?.point() ?: GeoPoint(18.5204, 73.8567)) }
        var address by remember { mutableStateOf<GeoPlace?>(null) }
        var loading by remember { mutableStateOf(true) }
        LaunchedEffect(center) {
            loading = true
            delay(400)
            address = model.reverse(center)
            loading = false
        }
        Dialog(onDismissRequest = { mapOpen = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxWidth().padding(12.dp), shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Select location", style = MaterialTheme.typography.titleLarge)
                    DriftMap(Modifier.fillMaxWidth().height(340.dp), center = center) { point -> center = point }
                    Text(if (loading) "Looking up address…" else address?.label() ?: "Address unavailable. Move the map to retry.")
                    Button(onClick = {
                        address?.let { query = it.label(); onPlace(it) }
                        mapOpen = false
                    }, enabled = !loading && address != null, modifier = Modifier.fillMaxWidth()) { Text("Confirm location") }
                    TextButton(onClick = { mapOpen = false }) { Text("Cancel") }
                }
            }
        }
    }
}

@Composable
fun BookingContent(vehicles: List<Vehicle>, model: OperationsViewModel,
    onBook: (Long, List<GeoPoint>, List<String>) -> Unit) {
    var pickup by remember { mutableStateOf<GeoPlace?>(null) }
    var drop by remember { mutableStateOf<GeoPlace?>(null) }
    val stops = remember { mutableStateListOf<GeoPlace?>() }
    var selected by remember(vehicles) { mutableStateOf(vehicles.firstOrNull()) }
    var review by rememberSaveable { mutableStateOf(false) }
    var route by remember { mutableStateOf<GeoRoute?>(null) }
    var routeMessage by remember { mutableStateOf("") }
    val locations = listOf(pickup) + stops.toList() + listOf(drop)
    val points = if (locations.all { it != null }) locations.map { it!!.point() } else emptyList()
    LaunchedEffect(points) {
        route = null
        if (points.size >= 2) {
            routeMessage = "Calculating driving route…"
            route = model.route(points)
            routeMessage = if (route == null) "Driving route unavailable. Check the locations and retry." else ""
        } else routeMessage = ""
    }
    val vehicle = selected
    val distance = route?.distanceKm ?: 0.0
    val fare = if (vehicle != null) vehicle.baseFare + maxOf(0.0, distance - vehicle.baseKm) * vehicle.perKmRate + stops.size * 60 else 0.0
    if (review && vehicle != null && route != null) {
        Text("Review booking", style = MaterialTheme.typography.headlineMedium)
        DriftMap(Modifier.fillMaxWidth().height(220.dp), center = pickup?.point(), route = route)
        VehicleRow(vehicle, true) {}
        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                locations.filterNotNull().forEach { Text(it.label()) }
                HorizontalDivider()
                Text("Driving distance · ${"%.1f".format(distance)} km")
                Text("Estimated fare · ₹${fare.toInt()}", style = MaterialTheme.typography.titleLarge)
            }
        }
        Button(onClick = { onBook(vehicle.id, points, locations.filterNotNull().map { it.label() }) },
            modifier = Modifier.fillMaxWidth()) { Text("Confirm booking") }
        TextButton(onClick = { review = false }) { Text("Edit details") }
    } else {
        Text("Book a trip", style = MaterialTheme.typography.headlineMedium)
        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LocationField("Pickup address", pickup, model) { pickup = it }
                stops.forEachIndexed { index, place ->
                    key(index) {
                        LocationField("Stop ${index + 1}", place, model, pickup?.point()) { stops[index] = it }
                        Row {
                            if (index > 0) TextButton(onClick = {
                                val previous = stops[index-1]; stops[index-1] = stops[index]; stops[index] = previous
                            }) { Text("Move up") }
                            TextButton(onClick = { stops.removeAt(index) }) { Text("Remove") }
                        }
                    }
                }
                LocationField("Drop address", drop, model, pickup?.point()) { drop = it }
                TextButton(onClick = { val previous = pickup; pickup = drop; drop = previous }) { Text("Swap locations") }
                if (stops.size < 5) TextButton(onClick = { stops.add(null) }) { Text("+ Add stop") }
            }
        }
        if (routeMessage.isNotEmpty()) Text(routeMessage, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (route != null) Text("Driving distance · ${"%.1f".format(distance)} km")
        Text("Select vehicle", style = MaterialTheme.typography.titleLarge)
        if (vehicles.isEmpty()) EmptyState("Vehicle list unavailable")
        vehicles.forEach { VehicleRow(it, it == selected) { selected = it } }
        if (vehicle != null) {
            if (route != null) Text("Estimated fare · ₹${fare.toInt()}", style = MaterialTheme.typography.titleLarge)
            Button(onClick = { review = true }, enabled = route != null,
                modifier = Modifier.fillMaxWidth()) { Text("Review booking") }
        }
    }
}

