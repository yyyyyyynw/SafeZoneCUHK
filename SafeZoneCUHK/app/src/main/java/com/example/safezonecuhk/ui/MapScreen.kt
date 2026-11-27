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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.example.safezonecuhk.model.FcmTokenRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.tasks.OnCompleteListener
import com.google.firebase.messaging.FirebaseMessaging
import com.google.maps.android.compose.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException

@SuppressLint("MissingPermission")
@Composable
fun MapScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // --- 默認中心點 (用戶指定的出發點) ---
    val defaultLat = 22.413663064636886
    val defaultLng = 114.21024305185985
    val defaultLocation = LatLng(defaultLat, defaultLng)

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(defaultLocation, 17f)
    }

    // 數據狀態
    var events by remember { mutableStateOf<List<Event>>(emptyList()) }
    var isRefreshing by remember { mutableStateOf(false) }

    // --- 狀態：創建新事件 ---
    var showCreateDialog by remember { mutableStateOf(false) }
    var newEventLocation by remember { mutableStateOf<LatLng?>(null) }
    var newEventTitle by remember { mutableStateOf("") }
    var newEventDesc by remember { mutableStateOf("") }
    var newEventType by remember { mutableStateOf("Danger") }
    val iconOptions = listOf("Danger", "Maintenance", "Info", "Other")

    // --- 狀態：查看事件詳情 ---
    var selectedEventForDetail by remember { mutableStateOf<Event?>(null) }

    // 權限與定位
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasLocationPermission = isGranted
        if (isGranted) {
            val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                location?.let {
                    cameraPositionState.move(
                        CameraUpdateFactory.newLatLngZoom(LatLng(it.latitude, it.longitude), 17f)
                    )
                }
            }
        }
    }

    // 初始化：加載事件並註冊 FCM
    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        loadEvents(scope, context) { loadedEvents ->
            events = loadedEvents
        }

        // 確保 FCM Token 已註冊到後端
        FirebaseMessaging.getInstance().token.addOnCompleteListener(OnCompleteListener { task ->
            if (!task.isSuccessful) return@OnCompleteListener
            val token = task.result
            SessionManager.fcmToken = token
            scope.launch {
                try {
                    RetrofitClient.instance.registerFcmToken(FcmTokenRequest(token))
                } catch (e: Exception) {
                    // Ignore
                }
            }
        })
    }

    // --- 實時監聽 FCM 推送的新事件 ---
    LaunchedEffect(Unit) {
        FcmMessageManager.eventFlow.collect { newEvent ->
            // 將新事件添加到列表並去重
            events = (events + newEvent).distinctBy { it.id }
            Toast.makeText(context, "New Alert: ${newEvent.title}", Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(
        floatingActionButton = {
            Column {
                // 刷新按鈕 (雖然有實時推送，但保留手動刷新以防萬一)
                FloatingActionButton(
                    onClick = {
                        if (!isRefreshing) {
                            isRefreshing = true
                            scope.launch {
                                cameraPositionState.animate(
                                    CameraUpdateFactory.newLatLngZoom(defaultLocation, 17f),
                                    1000
                                )

                                val result = withTimeoutOrNull(2000L) {
                                    try {
                                        RetrofitClient.instance.getEvents()
                                    } catch (e: Exception) {
                                        null
                                    }
                                }

                                if (result != null) {
                                    events = result
                                    Toast.makeText(context, "Events refreshed", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Refresh timed out", Toast.LENGTH_SHORT).show()
                                }
                                isRefreshing = false
                            }
                        }
                    },
                    modifier = Modifier.padding(bottom = 16.dp)
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimaryContainer)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                }

                // 登出按鈕
                FloatingActionButton(
                    onClick = {
                        SessionManager.clearSession()
                        navController.navigate("login") {
                            popUpTo("map") { inclusive = true }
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
                properties = MapProperties(
                    isMyLocationEnabled = hasLocationPermission
                ),
                uiSettings = MapUiSettings(
                    myLocationButtonEnabled = true,
                    zoomControlsEnabled = false,
                    mapToolbarEnabled = false
                ),
                onMapLongClick = { latLng ->
                    newEventLocation = latLng
                    newEventTitle = ""
                    newEventDesc = ""
                    newEventType = "Danger"
                    showCreateDialog = true
                }
            ) {
                // 默認位置標記
                Marker(
                    state = MarkerState(position = defaultLocation),
                    title = "My Location",
                    snippet = "Navigation Start Point",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                )

                // 事件標記
                events.forEach { event ->
                    val position = LatLng(event.latitude, event.longitude)
                    val iconColor = getMarkerHueByType(event.type)

                    Marker(
                        state = MarkerState(position = position),
                        title = event.title,
                        icon = BitmapDescriptorFactory.defaultMarker(iconColor),
                        onClick = {
                            selectedEventForDetail = event
                            true
                        }
                    )
                }
            }

            // 頂部提示條
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.TopCenter),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                shape = MaterialTheme.shapes.medium,
                shadowElevation = 4.dp
            ) {
                Text(
                    text = "Long press to report • Click marker for details",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // --- 1. 查看事件詳情與導航彈窗 ---
            if (selectedEventForDetail != null) {
                val event = selectedEventForDetail!!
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
                                border = androidx.compose.foundation.BorderStroke(1.dp, typeColor)
                            ) {
                                Text(
                                    text = event.type,
                                    color = Color.Black,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Divider()

                            Text("Description:", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = event.description.ifBlank { "No description provided." },
                                style = MaterialTheme.typography.bodyMedium
                            )

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Reported by: ${event.created_by}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Gray
                            )
                        }
                    },
                    confirmButton = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // --- 導航按鈕 ---
                            Button(
                                onClick = {
                                    val saddr = "$defaultLat,$defaultLng"
                                    val daddr = "${event.latitude},${event.longitude}"
                                    val uriString = "http://maps.google.com/maps?saddr=$saddr&daddr=$daddr"
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString))
                                    intent.setClassName("com.google.android.apps.maps", "com.google.android.maps.MapsActivity")

                                    try {
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString))
                                        context.startActivity(browserIntent)
                                    }
                                    selectedEventForDetail = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Navigate Here")
                            }

                            // --- 加入聊天室按鈕 ---
                            Button(
                                onClick = {
                                    selectedEventForDetail = null
                                    navController.navigate("chat/${event.id}/${event.title}")
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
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
                    onDismissRequest = { showCreateDialog = false },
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
                            // Location Info
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = "Loc", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "${newEventLocation?.latitude?.toString()?.take(7)}, ${newEventLocation?.longitude?.toString()?.take(7)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }

                            // Input Fields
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

                            Divider(modifier = Modifier.padding(vertical = 4.dp))

                            // Icon Selector
                            Text("Select Icon Type:", style = MaterialTheme.typography.labelMedium)

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(iconOptions) { type ->
                                    val isSelected = newEventType == type
                                    val color = getMarkerColorByType(type)

                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { newEventType = type }
                                            .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                            .padding(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(color)
                                                .border(1.dp, Color.Gray, CircleShape)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = type,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                newEventLocation?.let { loc ->
                                    if (newEventTitle.isNotEmpty()) {
                                        scope.launch {
                                            try {
                                                val currentUser = SessionManager.currentUserName ?: "Anonymous"
                                                val newEventCreate = EventCreate(
                                                    title = newEventTitle,
                                                    description = newEventDesc,
                                                    type = newEventType,
                                                    latitude = loc.latitude,
                                                    longitude = loc.longitude,
                                                    created_by = currentUser
                                                )

                                                RetrofitClient.instance.createEvent(newEventCreate)
                                                // 這裡不需要手動刷新 events，因為後端會發送 FCM 推送
                                                // 但為了體驗，如果 FCM 有延遲，可以先關閉對話框
                                                Toast.makeText(context, "Event Reported! Notification sent to all users.", Toast.LENGTH_SHORT).show()
                                                showCreateDialog = false
                                                // loadEvents(scope, context) { events = it } // 可選：保留作為備份
                                            } catch (e: Exception) {
                                                Toast.makeText(context, "Failed to report: ${e.message}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    } else {
                                        Toast.makeText(context, "Title is required", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Submit Report")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { showCreateDialog = false },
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

private fun getMarkerColorByType(type: String): Color {
    return when (type) {
        "Danger" -> Color.Red
        "Maintenance" -> Color(0xFFFFA500)
        "Info" -> Color.Blue
        "Other" -> Color.Green
        else -> Color.Magenta
    }
}

private fun getMarkerHueByType(type: String): Float {
    return when (type) {
        "Danger" -> BitmapDescriptorFactory.HUE_RED
        "Maintenance" -> BitmapDescriptorFactory.HUE_ORANGE
        "Info" -> BitmapDescriptorFactory.HUE_BLUE
        "Other" -> BitmapDescriptorFactory.HUE_GREEN
        else -> BitmapDescriptorFactory.HUE_VIOLET
    }
}

private fun loadEvents(
    scope: kotlinx.coroutines.CoroutineScope,
    context: Context,
    onEventsLoaded: (List<Event>) -> Unit
) {
    scope.launch {
        try {
            val loadedEvents = RetrofitClient.instance.getEvents()
            onEventsLoaded(loadedEvents)
        } catch (e: HttpException) {
            if (e.code() == 404) {
                onEventsLoaded(emptyList())
            }
        } catch (e: Exception) {
            // Log error
        }
    }
}