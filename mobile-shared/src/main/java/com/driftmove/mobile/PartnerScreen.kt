package com.driftmove.mobile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import android.media.AudioManager
import android.media.ToneGenerator
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.delay

@Composable
fun PartnerAvailability(model: OperationsViewModel, state: MobileState) {
    val context = LocalContext.current
    var rationale by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) model.availability(Availability(online = true))
        else denied = true
    }
    fun goOnDuty() {
        if (!state.nearby || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED)
            model.availability(Availability(online = true))
        else rationale = true
    }
    Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("On duty", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(state.duty, { if (it) goOnDuty() else model.availability(Availability(online = false)) },
                    enabled = state.partnerRecord?.status == "APPROVED")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Nearby trips only", Modifier.weight(1f))
                Switch(state.nearby, { model.availability(Availability(nearby = it)) }, enabled = state.partnerRecord != null)
            }
            if (state.nearby) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3,5,10).forEach { radius ->
                    FilterChip(selected = state.radiusKm == radius, onClick = {
                        model.availability(Availability(radiusKm = radius))
                    }, label = { Text("$radius km") })
                }
            }
            if (denied) Text("Location permission was declined. You can choose global pickups instead.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
    if (rationale) AlertDialog(onDismissRequest = { rationale = false },
        title = { Text("Nearby pickups") },
        text = { Text("Allow location access to find pickups within your selected radius while the app is open.") },
        confirmButton = { TextButton(onClick = {
            rationale = false
            permission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
        }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = { rationale = false }) { Text("Cancel") } })
}

@Composable
fun PartnerLocationUpdates(model: OperationsViewModel, state: MobileState) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val active = state.trips.any { it.id in state.assignedIds && it.status == "IN_TRANSIT" }
    val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    LaunchedEffect(state.duty, allowed, active, lifecycle) {
        if (state.duty && allowed) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val client = LocationServices.getFusedLocationProviderClient(context)
            while (true) {
                val token = CancellationTokenSource()
                try {
                    client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, token.token)
                        .addOnSuccessListener { location ->
                            if (location != null) model.availability(Availability(point = GeoPoint(location.latitude, location.longitude)))
                        }
                } catch (_: SecurityException) { return@repeatOnLifecycle }
                delay(if (active) 8000 else 45000)
                token.cancel()
            }
        }
    }
}

@Composable
fun PartnerOnboarding(model: OperationsViewModel, state: MobileState) {
    val record = state.partnerRecord
    if (record != null) {
        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(record.name, style = MaterialTheme.typography.titleLarge)
                Text(record.vehicleNumber)
                val approved = record.status == "APPROVED"
                listOf("Registration submitted", "Under review", "Approved", "Wallet minimum met").forEachIndexed { index, step ->
                    val complete = when (index) {
                        0 -> true
                        1 -> record.status in listOf("UNDER_REVIEW","APPROVED")
                        2 -> approved
                        else -> approved && state.balance >= 250
                    }
                    Text((if (complete) "✓  " else "○  ") + step,
                        color = if (complete) DriftGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (record.status == "REJECTED") Text("Rejected: ${record.rejectReason ?: "Contact onboarding support"}", color = DriftRed)
            }
        }
    } else {
        var name by rememberSaveable { mutableStateOf("") }
        var number by rememberSaveable { mutableStateOf("") }
        var selected by remember { mutableStateOf<Vehicle?>(null) }
        var expanded by remember { mutableStateOf(false) }
        Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Partner registration", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(name, { name = it }, label = { Text("Partner name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(number, { number = it }, label = { Text("Vehicle registration") }, modifier = Modifier.fillMaxWidth())
                Box {
                    OutlinedButton(onClick = { expanded = true }) { Text(selected?.name ?: "Choose vehicle") }
                    DropdownMenu(expanded, { expanded = false }) {
                        state.vehicles.forEach { vehicle ->
                            DropdownMenuItem(text = { Text(vehicle.name) }, onClick = { selected = vehicle; expanded = false })
                        }
                    }
                }
                Text("Document upload is unavailable until file storage is connected.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { selected?.let { model.registerPartner(name, it.id, number) } },
                    enabled = name.isNotBlank() && number.isNotBlank() && selected != null) { Text("Submit for review") }
            }
        }
    }
}

@Composable
fun PartnerTripActions(trip: Trip, model: OperationsViewModel) {
    val context = LocalContext.current
    if (trip.status in listOf("ASSIGNED","IN_TRANSIT")) {
        OutlinedButton(onClick = {
            val destination = if (trip.status == "ASSIGNED") trip.route.substringBefore(" → ") else trip.route.substringAfterLast(" → ")
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(destination)))) }
        }) { Text("Open navigation") }
        Button(onClick = { model.updateTrip(trip.id, if (trip.status == "ASSIGNED") "IN_TRANSIT" else "COMPLETED") }) {
            Text(if (trip.status == "ASSIGNED") "Start trip" else "Complete delivery")
        }
    }
}

@Composable
fun IncomingPickup(model: OperationsViewModel, state: MobileState) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val skipped = remember { mutableStateListOf<Long>() }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(state.duty, lifecycle) {
        if (state.duty) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { model.refreshPickups(); delay(15000) }
        }
    }
    val trip = if (state.duty) state.pickups.firstOrNull { it.id !in skipped } else null
    if (trip != null) {
        var remaining by remember(trip.id) { mutableIntStateOf(20) }
        DisposableEffect(trip.id) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            val tone = runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 65) }.getOrNull()
            tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 500)
            onDispose { tone?.release() }
        }
        LaunchedEffect(trip.id) {
            while (remaining > 0) { delay(1000); remaining-- }
            skipped.add(trip.id)
        }
        Dialog(onDismissRequest = { skipped.add(trip.id) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(progress = { remaining / 20f }, modifier = Modifier.size(70.dp))
                    Text("$remaining seconds", style = MaterialTheme.typography.titleMedium)
                    Text("Incoming pickup", style = MaterialTheme.typography.headlineMedium)
                    Text(trip.route)
                    Text("₹${trip.fare}", color = DriftOrange, style = MaterialTheme.typography.headlineLarge)
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = {
                        skipped.add(trip.id)
                        state.partnerRecord?.let { model.accept(trip.id, it.id) }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Accept") }
                    TextButton(onClick = { skipped.add(trip.id) }) { Text("Skip") }
                }
            }
        }
    }
}

