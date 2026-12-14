package com.example.safezonecuhk.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.example.safezonecuhk.api.FcmMessageManager
import com.example.safezonecuhk.api.RetrofitClient
import com.example.safezonecuhk.api.SessionManager
import com.example.safezonecuhk.model.Event
import com.example.safezonecuhk.model.EventCreate
import com.example.safezonecuhk.model.EventTypes
import com.example.safezonecuhk.model.FcmTokenRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.tasks.OnCompleteListener
import com.google.firebase.messaging.FirebaseMessaging
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException
import java.util.Locale

private const val EVENT_QUERY_LIMIT = 300
private const val EVENT_QUERY_DAYS = 7

private val CAMPUS_CENTER = LatLng(22.413663064636886, 114.21024305185985)

@SuppressLint("MissingPermission")
@Composable
fun MapScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(CAMPUS_CENTER, 17f)
    }

    // --- 數據狀態 ---
    var events by remember { mutableStateOf<List<Event>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }

    // --- 狀態：創建新事件 ---
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var newEventLatitude by rememberSaveable { mutableStateOf<Double?>(null) }
    var newEventLongitude by rememberSaveable { mutableStateOf<Double?>(null) }
    var newEventTitle by rememberSaveable { mutableStateOf("") }
    var newEventDesc by rememberSaveable { mutableStateOf("") }
    var newEventType by rememberSaveable { mutableStateOf(EventTypes.DANGER) }
    var isSubmitting by remember { mutableStateOf(false) }

    // --- 狀態：查看事件詳情 ---
    var selectedEventForDetail by remember { mutableStateOf<Event?>(null) }

    var hasLocationPermission by remember { mutableStateOf(context.hasLocationPermission()) }

    fun handleAuthFailure(error: Throwable): Boolean {
        if (error is HttpException && error.code() == 401) {
            SessionManager.clearSession()
            navController.navigate("login") {
                popUpTo(0) { inclusive = true }
            }
            return true
        }
        return false
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        hasLocationPermission = granted[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            granted[Manifest.permission.ACCESS_COARSE_LOCATION] == true

        if (hasLocationPermission) {
            LocationServices.getFusedLocationProviderClient(context)
                .lastLocation
                .addOnSuccessListener { location ->
                    location?.let {
                        cameraPositionState.move(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(it.latitude, it.longitude),
                                17f
                            )
                        )
                    }
                }
        }
    }

    // 初始化：載入事件並註冊 FCM token
    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }

        try {
            events = loadEvents()
            loadError = null
        } catch (e: Exception) {
            if (!handleAuthFailure(e)) {
                loadError = e.toUserMessage()
            }
        } finally {
            isLoading = false
        }

        FirebaseMessaging.getInstance().token.addOnCompleteListener(OnCompleteListener { task ->
            if (!task.isSuccessful) {
                return@OnCompleteListener
            }
            val token = task.result
            SessionManager.setFcmToken(token)
            scope.launch {
                try {
                    RetrofitClient.instance.registerFcmToken(FcmTokenRequest(token))
                } catch (e: Exception) {
                    // 沒有推送不影響主要功能，只記錄下來
                    android.util.Log.w("MapScreen", "FCM token 註冊失敗", e)
                }
            }
        })
    }

    // --- 實時監聽 FCM 推送的新事件 ---
    LaunchedEffect(Unit) {
        FcmMessageManager.eventFlow.collect { newEvent ->
            events = (events + newEvent).distinctBy { it.id }
            Toast.makeText(context, "New alert: ${newEvent.title}", Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(
        floatingActionButton = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 個人資料
                FloatingActionButton(
                    onClick = { navController.navigate("profile") },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Icon(Icons.Default.Person, contentDescription = "Profile")
                }

                // 手動刷新（FCM 有延遲時的備案）
                FloatingActionButton(
                    onClick = {
                        if (isRefreshing) return@FloatingActionButton
                        isRefreshing = true
                        scope.launch {
                            try {
                                events = loadEvents()
                                loadError = null
                                Toast.makeText(context, "Events refreshed", Toast.LENGTH_SHORT)
                                    .show()
                            } catch (e: Exception) {
                                if (!handleAuthFailure(e)) {
                                    Toast.makeText(
                                        context,
                                        "Refresh failed: ${e.toUserMessage()}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            } finally {
                                isRefreshing = false
                            }
                        }
                    }
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                }

                // 登出
                FloatingActionButton(
                    onClick = {
                        SessionManager.clearSession()
                        navController.navigate("login") {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Logout")
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(isMyLocationEnabled = hasLocationPermission),
                uiSettings = MapUiSettings(
                    myLocationButtonEnabled = true,
                    zoomControlsEnabled = false,
                    mapToolbarEnabled = false
                ),
                onMapLongClick = { latLng ->
                    newEventLatitude = latLng.latitude
                    newEventLongitude = latLng.longitude
                    newEventTitle = ""
                    newEventDesc = ""
                    newEventType = EventTypes.DANGER
                    showCreateDialog = true
                }
            ) {
                events.forEach { event ->
                    Marker(
                        state = MarkerState(position = LatLng(event.latitude, event.longitude)),
                        title = event.title,
                        icon = BitmapDescriptorFactory.defaultMarker(getMarkerHueByType(event.type)),
                        onClick = {
                            selectedEventForDetail = event
                            true
                        }
                    )
                }
            }

            // 頂部提示條（載入中 / 錯誤 / 一般說明）
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.TopCenter),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shape = MaterialTheme.shapes.medium,
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = when {
                            isLoading -> "Loading nearby events..."
                            loadError != null -> "Could not load events: $loadError"
                            else -> "Long press to report • Tap a marker for details"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (loadError != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }

            // --- 1. 查看事件詳情與導航彈窗 ---
            selectedEventForDetail?.let { event ->
                val typeColor = getMarkerColorByType(event.type)

                AlertDialog(
                    onDismissRequest = { selectedEventForDetail = null },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = typeColor)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(event.title, fontWeight = FontWeight.Bold)
                        }
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                color = typeColor.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(1.dp, typeColor)
                            ) {
                                Text(
                                    text = event.type,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            HorizontalDivider()

                            Text("Description:", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = event.description.ifBlank { "No description provided." },
                                style = MaterialTheme.typography.bodyMedium
                            )

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Reported by: ${event.created_by}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    confirmButton = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val source = "$CAMPUS_CENTER_LAT,$CAMPUS_CENTER_LNG"
                                    val destination = "${event.latitude},${event.longitude}"
                                    val uriString =
                                        "http://maps.google.com/maps?saddr=$source&daddr=$destination"
                                    val uri = Uri.parse(uriString)
                                    val mapsIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                                        setClassName(
                                            "com.google.android.apps.maps",
                                            "com.google.android.maps.MapsActivity"
                                        )
                                    }
                                    try {
                                        context.startActivity(mapsIntent)
                                    } catch (e: Exception) {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                    }
                                    selectedEventForDetail = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    Icons.Default.Navigation,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Navigate Here")
                            }

                            Button(
                                onClick = {
                                    selectedEventForDetail = null
                                    navController.navigate(
                                        "chat/${Uri.encode(event.id)}/${Uri.encode(event.title)}"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary
                                )
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Chat,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Join Chat Room")
                            }
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { selectedEventForDetail = null }) {
                            Text("Close")
                        }
                    }
                )
            }

            // --- 2. 報告新事件對話框 ---
            if (showCreateDialog) {
                AlertDialog(
                    onDismissRequest = { if (!isSubmitting) showCreateDialog = false },
                    modifier = Modifier.fillMaxWidth(0.95f),
                    title = {
                        Text(
                            "Report New Event",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.LocationOn,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = formatCoordinates(
                                            newEventLatitude,
                                            newEventLongitude
                                        ),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = newEventTitle,
                                onValueChange = { newEventTitle = it },
                                label = { Text("Title") },
                                placeholder = { Text("e.g., Slippery Floor") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )

                            OutlinedTextField(
                                value = newEventDesc,
                                onValueChange = { newEventDesc = it },
                                label = { Text("Description") },
                                placeholder = { Text("Details about the event...") },
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 3,
                                shape = RoundedCornerShape(12.dp)
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                            Text("Select Icon Type:", style = MaterialTheme.typography.labelMedium)

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(EventTypes.all) { type ->
                                    val isSelected = newEventType == type
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { newEventType = type }
                                            .background(
                                                if (isSelected) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    Color.Transparent
                                                }
                                            )
                                            .padding(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(getMarkerColorByType(type))
                                                .border(1.dp, Color.Gray, CircleShape)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = type,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSelected) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                val latitude = newEventLatitude
                                val longitude = newEventLongitude
                                if (latitude == null || longitude == null) {
                                    return@Button
                                }

                                val title = newEventTitle.trim()
                                if (title.isEmpty()) {
                                    Toast.makeText(context, "Title is required", Toast.LENGTH_SHORT)
                                        .show()
                                    return@Button
                                }
                                if (isSubmitting) {
                                    return@Button
                                }

                                isSubmitting = true
                                scope.launch {
                                    try {
                                        val created = RetrofitClient.instance.createEvent(
                                            EventCreate(
                                                title = title,
                                                description = newEventDesc.trim(),
                                                type = newEventType,
                                                latitude = latitude,
                                                longitude = longitude
                                            )
                                        )
                                        events = (events + created).distinctBy { it.id }
                                        showCreateDialog = false
                                        Toast.makeText(
                                            context,
                                            "Event reported",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } catch (e: Exception) {
                                        if (!handleAuthFailure(e)) {
                                            Toast.makeText(
                                                context,
                                                "Failed to report: ${e.toUserMessage()}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    } finally {
                                        isSubmitting = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isSubmitting
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Submit Report")
                            }
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { showCreateDialog = false },
                            enabled = !isSubmitting,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Cancel")
                        }
                    }
                )
            }
        }
    }
}

private const val CAMPUS_CENTER_LAT = 22.413663064636886
private const val CAMPUS_CENTER_LNG = 114.21024305185985

private fun formatCoordinates(latitude: Double?, longitude: Double?): String {
    if (latitude == null || longitude == null) {
        return "No location selected"
    }
    return String.format(Locale.US, "%.6f, %.6f", latitude, longitude)
}

private suspend fun loadEvents(): List<Event> =
    RetrofitClient.instance.getEvents(limit = EVENT_QUERY_LIMIT, days = EVENT_QUERY_DAYS)

private fun Context.hasLocationPermission(): Boolean {
    val fine = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
}

private fun Throwable.toUserMessage(): String = when (this) {
    is HttpException -> "Server error (${code()})"
    is IOException -> "Cannot reach the server"
    else -> message ?: "Unknown error"
}

private fun getMarkerColorByType(type: String): Color = when (EventTypes.normalize(type)) {
    EventTypes.DANGER -> Color(0xFFD32F2F)
    EventTypes.MAINTENANCE -> Color(0xFFFFA000)
    EventTypes.INFO -> Color(0xFF1976D2)
    else -> Color(0xFF388E3C)
}

private fun getMarkerHueByType(type: String): Float = when (EventTypes.normalize(type)) {
    EventTypes.DANGER -> BitmapDescriptorFactory.HUE_RED
    EventTypes.MAINTENANCE -> BitmapDescriptorFactory.HUE_ORANGE
    EventTypes.INFO -> BitmapDescriptorFactory.HUE_BLUE
    else -> BitmapDescriptorFactory.HUE_GREEN
}
