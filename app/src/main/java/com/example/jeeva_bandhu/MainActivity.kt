package com.example.jeeva_bandhu

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.telephony.SmsManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.jeeva_bandhu.ui.theme.Jeeva_BandhuTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import android.content.Intent
import androidx.core.net.toUri
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.PropertyName
import com.google.firebase.database.ValueEventListener

/**
 * JEEVA-BANDHU (Healthcare)
 * A "Rapid Response" localized blood donor directory.
 */

// --- Hassan District Data ---
val HassanLocations = mapOf(
    "Alur" to listOf("Alur Kasaba", "Palya", "Kundur"),
    "Arkalgud" to listOf("Arkalgud Kasaba", "Konanur", "Magge", "Mallipatna"),
    "Arsikere" to listOf("Arsikere Kasaba", "Banavara", "Gandasi", "Javagal", "Kanakatte"),
    "Belur" to listOf("Belur Kasaba", "Arehalli", "Bikodu", "Halebeedu", "Madihalli"),
    "Channarayapatna" to listOf("Channarayapatna Kasaba", "Bagur", "Dandiganahalli", "Hirisave", "Nuggehalli", "Shravanabelagola"),
    "Hassan" to listOf("Hassan Kasaba", "Dudda", "Kattaya", "Salagame", "Shantigrama"),
    "Holenarasipura" to listOf("Holenarasipura Kasaba", "Halekote", "Halli Mysore"),
    "Sakleshpur" to listOf("Sakleshpur Kasaba", "Belagodu", "Hanbal", "Hettur", "Yeslur")
)

// --- Data Models ---

data class DonorProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val password: String = "",
    val bloodGroup: String = "",
    val age: Int = 0,
    val town: String = "",
    val lastDonationDate: String? = null,
    @get:PropertyName("isAdmin") @set:PropertyName("isAdmin")
    var isAdmin: Boolean = false
)

data class EmergencyAlert(
    val id: String = UUID.randomUUID().toString(),
    val bloodGroup: String = "",
    val hospitalName: String = "",
    val town: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    var responseCount: Int = 0,
    val latitude: Double = 13.0285, // Default to Bangalore area
    val longitude: Double = 77.5896,
    val postedByName: String = "System",
    val postedByPhone: String = "",
    val respondedAt: Long? = null
)

data class ChatMessage(
    val text: String,
    val isUser: Boolean
)

data class BloodBank(
    val name: String,
    val address: String,
    val city: String,
    val phone: String,
    val isOpen24x7: Boolean = true
)

enum class Screen {
    Splash,
    Registration,
    AdminRegistration,
    Login,
    Verification,
    Dashboard,
    Directory,
    PostAlert,
    HealthTracker,
    Map,
    Chatbot,
    BloodBanks,
    Admin
}

// --- Persistence Helpers ---
fun saveDonorToFirebase(context: Context, donor: DonorProfile) {
    val database = FirebaseDatabase.getInstance().reference
    database.child("donors").child(donor.phone).setValue(donor)
        .addOnSuccessListener {
            Toast.makeText(context, "Registered successfully in cloud!", Toast.LENGTH_SHORT).show()
        }
        .addOnFailureListener { e ->
            Toast.makeText(context, "Cloud Sync Failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
}

fun postAlertToFirebase(alert: EmergencyAlert) {
    val database = FirebaseDatabase.getInstance().reference
    database.child("alerts").child(alert.id).setValue(alert)
}

fun deleteAlertFromFirebase(alertId: String) {
    val database = FirebaseDatabase.getInstance().reference
    database.child("alerts").child(alertId).removeValue()
}

fun updateAlertResponseInFirebase(alertId: String) {
    val database = FirebaseDatabase.getInstance().reference
    database.child("alerts").child(alertId).child("respondedAt").setValue(System.currentTimeMillis())
}

fun sendNotificationToPoster(posterPhone: String, donorName: String, hospital: String) {
    val database = FirebaseDatabase.getInstance().reference
    if (posterPhone.isNotBlank()) {
        val notificationData = mapOf(
            "message" to "URGENT: Donor $donorName is coming to help at $hospital!",
            "timestamp" to System.currentTimeMillis().toString()
        )
        database.child("notifications").child(posterPhone).setValue(notificationData)
    }
}


// --- App Colors ---
val EmergencyRed = Color(0xFF700D06)
val ReadyGreen = Color(0xFF4CAF50)
val BackgroundColor = Color(0xFFDEAE57)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createNotificationChannel()
        
        setContent {
            Jeeva_BandhuTheme(dynamicColor = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = BackgroundColor) {
                    JeevaBandhuApp()
                }
            }
        }
    }

    private fun createNotificationChannel() {
        val name = "Verification Channel"
        val importance = NotificationManager.IMPORTANCE_HIGH
        val channel = NotificationChannel("otp_channel", name, importance).apply {
            description = "Used for sending verification codes"
        }
        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }
}

// Helper to send generic app SMS
fun sendAppSMS(context: Context, phoneNumber: String, message: String) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
        try {
            var formattedPhone = phoneNumber.trim().filter { it.isDigit() || it == '+' }
            if (formattedPhone.length == 10 && !formattedPhone.startsWith("+")) {
                formattedPhone = "+91$formattedPhone"
            } else if (formattedPhone.length == 12 && formattedPhone.startsWith("91")) {
                formattedPhone = "+$formattedPhone"
            }

            val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java) ?: @Suppress("DEPRECATION") SmsManager.getDefault()
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            smsManager.sendTextMessage(formattedPhone, null, message, null, null)
            Toast.makeText(context, "SMS sent to $formattedPhone", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "SMS Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    } else {
        Toast.makeText(context, "SMS Permission not granted!", Toast.LENGTH_LONG).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JeevaBandhuApp() {
    val context = LocalContext.current
    val database = remember { FirebaseDatabase.getInstance().reference }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    
    // Default system donors
    val defaultDonors = remember {
        listOf(
            DonorProfile(name = "Amit Sharma", phone = "9123456780", bloodGroup = "O-", age = 28, town = "Hassan"),
            DonorProfile(name = "Priya Rao", phone = "9123456781", bloodGroup = "B+", age = 34, town = "Hassan"),
            DonorProfile(name = "Kiran K", phone = "9123456782", bloodGroup = "O-", age = 22, town = "Hassan")
        )
    }

    // State for donors and alerts (Synced with Firebase)
    val donors = remember { mutableStateListOf<DonorProfile>().apply { addAll(defaultDonors) } }
    val alerts = remember { mutableStateListOf<EmergencyAlert>() }
    val respondedAlerts = remember { mutableStateMapOf<String, Boolean>() }

    var showNotification by remember { mutableStateOf(false) }
    var notificationMessage by remember { mutableStateOf("") }

    // State for navigation and current user session
    var currentScreen by remember { mutableStateOf(Screen.Splash) }
    var currentUser by remember { mutableStateOf<DonorProfile?>(null) }
    var tempDonor by remember { mutableStateOf<DonorProfile?>(null) }
    var generatedOtp by remember { mutableStateOf("") }
    var selectedAlert by remember { mutableStateOf<EmergencyAlert?>(null) }

    // Firebase Listeners
    LaunchedEffect(Unit) {
        // Sync Donors
        database.child("donors").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val fireDonors = snapshot.children.mapNotNull { child -> 
                    try {
                        child.getValue(DonorProfile::class.java) 
                    } catch (_: Exception) {
                        null
                    }
                }
                
                // Build new list atomically to ensure consistency across devices
                val updatedList = defaultDonors.toMutableList()
                fireDonors.forEach { p -> 
                    val existingIndex = updatedList.indexOfFirst { it.phone == p.phone }
                    if (existingIndex != -1) {
                        updatedList[existingIndex] = p
                    } else {
                        updatedList.add(p)
                    }
                }
                
                donors.clear()
                donors.addAll(updatedList)

                // Refresh currentUser to show latest profile info
                currentUser?.phone?.let { currentPhone ->
                    updatedList.find { it.phone == currentPhone }?.let { updatedUser ->
                        if (currentUser != updatedUser) {
                            currentUser = updatedUser
                        }
                    }
                }
            }
            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(context, "Sync Error: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })

        // Sync Alerts
        database.child("alerts").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val currentTime = System.currentTimeMillis()
                val oneDayMillis = 24 * 60 * 60 * 1000L
                
                val fireAlerts = snapshot.children.mapNotNull { child -> 
                    try {
                        child.getValue(EmergencyAlert::class.java) 
                    } catch (_: Exception) {
                        // Fallback: If timestamp is a String (legacy data), manually parse or ignore
                        val id = child.child("id").getValue(String::class.java) ?: UUID.randomUUID().toString()
                        val blood = child.child("bloodGroup").getValue(String::class.java) ?: ""
                        val hosp = child.child("hospitalName").getValue(String::class.java) ?: ""
                        val t = child.child("town").getValue(String::class.java) ?: ""
                        // If it's old data with String timestamp, we convert it to current time to avoid crash
                        EmergencyAlert(id = id, bloodGroup = blood, hospitalName = hosp, town = t, timestamp = currentTime)
                    }
                }.filter { alert ->
                    // Logic: Keep if (Not responded AND < 24h since post) OR (Responded AND < 24h since response)
                    val isExpiredPost = alert.respondedAt == null && (currentTime - alert.timestamp > oneDayMillis)
                    val isExpiredResponse = alert.respondedAt != null && (currentTime - alert.respondedAt > oneDayMillis)
                    
                    if (isExpiredPost || isExpiredResponse) {
                        deleteAlertFromFirebase(alert.id) // Cleanup database
                        false
                    } else {
                        true
                    }
                }
                
                // Show notification for new alerts
                if (alerts.isNotEmpty()) {
                    fireAlerts.forEach { alert ->
                        if (alerts.none { it.id == alert.id }) {
                            notificationMessage = "URGENT: ${alert.bloodGroup} needed at ${alert.hospitalName}!"
                            showNotification = true
                            scope.launch {
                                delay(5000)
                                showNotification = false
                            }
                        }
                    }
                }

                alerts.clear()
                // Add defaults (Always show these system alerts)
                val d1 = EmergencyAlert(id = "def1", bloodGroup = "O-", hospitalName = "Taluka General Hospital", town = "Hassan", latitude = 13.0358, longitude = 77.5970, postedByName = "Health Dept")
                val d2 = EmergencyAlert(id = "def2", bloodGroup = "AB+", hospitalName = "North Panchayat Clinic", town = "Hassan", latitude = 13.1007, longitude = 77.5963, postedByName = "Health Dept")
                alerts.add(d1)
                alerts.add(d2)

                // Add all valid alerts from Firebase (shared with all users)
                fireAlerts.reversed().forEach { alert ->
                    if (alerts.none { it.id == alert.id }) {
                        alerts.add(0, alert)
                    }
                }
            }
            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(context, "Alert Sync Error: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }


    // State
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ -> }
    LaunchedEffect(Unit) {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        permissions.add(Manifest.permission.SEND_SMS)
        launcher.launch(permissions.toTypedArray())
    }

    // Notification simulation & Live Notification Listener
    LaunchedEffect(currentUser) {
        if (currentUser != null) {
            // Live listener for responses to MY alerts
            database.child("notifications").child(currentUser!!.phone).addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val msg = snapshot.child("message").getValue(String::class.java)
                    if (msg != null) {
                        notificationMessage = msg
                        showNotification = true
                        scope.launch {
                            delay(6000)
                            showNotification = false
                            database.child("notifications").child(currentUser!!.phone).removeValue()
                        }
                    }
                }
                override fun onCancelled(error: DatabaseError) {}
            })
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentUser != null,
        drawerContent = {
            if (currentUser != null) {
                ModalDrawerSheet(
                    drawerContainerColor = Color.White,
                    drawerShape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
                ) {
                    Spacer(Modifier.height(12.dp))
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(Icons.Default.AccountCircle, null, modifier = Modifier.size(64.dp), tint = EmergencyRed)
                        Spacer(Modifier.height(8.dp))
                        Text(currentUser?.name ?: "Guest User", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(currentUser?.phone ?: "", color = Color.Gray, fontSize = 14.sp)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    
                    NavigationDrawerItem(
                        label = { Text("Feed / Alerts") },
                        selected = currentScreen == Screen.Dashboard,
                        onClick = { currentScreen = Screen.Dashboard; scope.launch { drawerState.close() } },
                        icon = { Icon(Icons.Default.Notifications, null) }
                    )
                    NavigationDrawerItem(
                        label = { Text("Donor Directory") },
                        selected = currentScreen == Screen.Directory,
                        onClick = { currentScreen = Screen.Directory; scope.launch { drawerState.close() } },
                        icon = { Icon(Icons.Default.Search, null) }
                    )

                    if (currentUser?.isAdmin != true) {
                        NavigationDrawerItem(
                            label = { Text("Blood Banks") },
                            selected = currentScreen == Screen.BloodBanks,
                            onClick = { currentScreen = Screen.BloodBanks; scope.launch { drawerState.close() } },
                            icon = { Icon(Icons.Default.LocalHospital, null) }
                        )
                        NavigationDrawerItem(
                            label = { Text("Health Profile") },
                            selected = currentScreen == Screen.HealthTracker,
                            onClick = { currentScreen = Screen.HealthTracker; scope.launch { drawerState.close() } },
                            icon = { Icon(Icons.Default.Favorite, null) }
                        )
                        NavigationDrawerItem(
                            label = { Text("Chatbot") },
                            selected = currentScreen == Screen.Chatbot,
                            onClick = { currentScreen = Screen.Chatbot; scope.launch { drawerState.close() } },
                            icon = { Icon(Icons.AutoMirrored.Filled.Chat, null) }
                        )
                    }
                    
                    Spacer(Modifier.weight(1f))
                    NavigationDrawerItem(
                        label = { Text("Logout") },
                        selected = false,
                        onClick = { 
                            currentUser = null
                            currentScreen = Screen.Login
                            scope.launch { drawerState.close() }
                        },
                        icon = { Icon(Icons.AutoMirrored.Filled.Logout, null) }
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                if (currentUser != null && currentScreen != Screen.Verification && currentScreen != Screen.Map && currentScreen != Screen.Chatbot) {
                    CenterAlignedTopAppBar(
                        title = { Text("Jeeva-Bandhu", fontWeight = FontWeight.Bold) },
                        navigationIcon = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, "Menu")
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (currentUser != null && currentScreen != Screen.Verification && currentScreen != Screen.Map && currentScreen != Screen.Chatbot) {
                    NavigationBar {
                        NavigationBarItem(selected = currentScreen == Screen.Dashboard, onClick = { currentScreen = Screen.Dashboard }, icon = { Icon(Icons.Default.Notifications, null) }, label = { Text("Feed") })
                        NavigationBarItem(selected = currentScreen == Screen.Directory, onClick = { currentScreen = Screen.Directory }, icon = { Icon(Icons.Default.Search, null) }, label = { Text("Directory") })
                        if (currentUser?.isAdmin != true) {
                            NavigationBarItem(selected = currentScreen == Screen.PostAlert, onClick = { currentScreen = Screen.PostAlert }, icon = { Icon(Icons.Default.AddCircle, null, tint = EmergencyRed) }, label = { Text("Post") })
                            NavigationBarItem(selected = currentScreen == Screen.HealthTracker, onClick = { currentScreen = Screen.HealthTracker }, icon = { Icon(Icons.Default.Favorite, null) }, label = { Text("Health") })
                            NavigationBarItem(selected = currentScreen == Screen.Chatbot, onClick = { currentScreen = Screen.Chatbot }, icon = { Icon(Icons.AutoMirrored.Filled.Chat, null) }, label = { Text("AI Bot") })
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.padding(innerPadding).fillMaxSize().background(BackgroundColor)) {
                when (currentScreen) {
                    Screen.Splash -> SplashScreen {
                        currentScreen = if (donors.size > defaultDonors.size) Screen.Login else Screen.Registration
                    }
                    Screen.Registration -> RegistrationScreen(
                        donors = donors,
                        onRegistered = { donor: DonorProfile ->
                            tempDonor = donor
                            generatedOtp = (1000..9999).random().toString()
                            notificationMessage = "Verification code for ${donor.phone} is $generatedOtp"
                            showNotification = true
                            sendAppSMS(context, donor.phone, "Jeeva-Bandhu: Your verification code is $generatedOtp")
                            currentScreen = Screen.Verification
                        },
                        onNavigateToLogin = { currentScreen = Screen.Login },
                        onNavigateToAdminRegister = { currentScreen = Screen.AdminRegistration }
                    )
                    Screen.AdminRegistration -> AdminRegistrationScreen(
                        onRegistered = { admin: DonorProfile ->
                            saveDonorToFirebase(context, admin)
                            currentScreen = Screen.Login
                        },
                        onBack = { currentScreen = Screen.Registration }
                    )
                    Screen.Login -> LoginScreen(
                        donors = donors,
                        onLoginSuccess = { user: DonorProfile ->
                            currentUser = user
                            currentScreen = Screen.Dashboard
                        },
                        onNavigateToRegistration = { currentScreen = Screen.Registration }
                    )
                    Screen.Verification -> VerificationScreen(
                        phoneNumber = tempDonor?.phone ?: "",
                        correctOtp = generatedOtp,
                        onResend = {
                            generatedOtp = (1000..9999).random().toString()
                            tempDonor?.phone?.let { 
                                notificationMessage = "New code for $it: $generatedOtp"
                                showNotification = true
                                sendAppSMS(context, it, "Jeeva-Bandhu: Your new code is $generatedOtp")
                            }
                        },
                        onVerified = {
                            currentUser = tempDonor
                            tempDonor?.let { 
                                saveDonorToFirebase(context, it)
                            }
                            currentScreen = Screen.Dashboard
                        }
                    )
                    Screen.Dashboard -> {
                        if (currentUser?.isAdmin == true) {
                            AdminDashboardScreen(alerts)
                        } else {
                            DashboardScreen(alerts, currentUser, donors, respondedAlerts) { alert ->
                                selectedAlert = alert
                                currentScreen = Screen.Map
                            }
                        }
                    }
                    Screen.Directory -> {
                        if (currentUser?.isAdmin == true) {
                            AdminDirectoryScreen(donors)
                        } else {
                            DirectoryScreen(donors)
                        }
                    }
                    Screen.PostAlert -> PostAlertScreen(currentUser) { newAlert: EmergencyAlert ->
                        if (alerts.none { it.id == newAlert.id }) alerts.add(0, newAlert)
                        postAlertToFirebase(newAlert)
                        
                        // Send SMS alert to all registered donors EXCEPT the person who posted it
                        donors.forEach { donor ->
                            if (donor.phone.isNotBlank() && donor.phone != currentUser?.phone) {
                                sendAppSMS(context, donor.phone, "Jeeva-Bandhu: URGENT ${newAlert.bloodGroup} needed at ${newAlert.hospitalName} in ${newAlert.town}!")
                            }
                        }
                        
                        currentScreen = Screen.Dashboard
                    }
                    Screen.HealthTracker -> HealthTrackerScreen(currentUser)
                    Screen.Map -> MapScreen(selectedAlert) { currentScreen = Screen.Dashboard }
                    Screen.Chatbot -> ChatbotScreen { currentScreen = Screen.Dashboard }
                    Screen.BloodBanks -> BloodBanksScreen()
                    Screen.Admin -> {} // Restricted admin functionality is now integrated into Feed/Directory
                }

                AnimatedVisibility(visible = showNotification, modifier = Modifier.align(Alignment.TopCenter).padding(16.dp)) {
                    Card(colors = CardDefaults.cardColors(containerColor = EmergencyRed), shape = RoundedCornerShape(12.dp)) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, null, tint = Color.White)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(notificationMessage, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// --- Admin Feed Screen ---
@Composable
fun AdminDashboardScreen(alerts: List<EmergencyAlert>) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AdminPanelSettings, null, tint = EmergencyRed, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Admin: Emergency Feed", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(alerts) { alert ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(44.dp).background(EmergencyRed, CircleShape), contentAlignment = Alignment.Center) {
                                Text(alert.bloodGroup, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("${alert.bloodGroup} needed at ${alert.hospitalName}", fontWeight = FontWeight.Bold, color = EmergencyRed)
                                Text("Posted by: ${alert.postedByName}", color = Color.Gray)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { deleteAlertFromFirebase(alert.id) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Delete, null)
                            Spacer(Modifier.width(8.dp))
                            Text("DELETE ALERT")
                        }
                    }
                }
            }
        }
    }
}

// --- Admin Directory Screen ---
@Composable
fun AdminDirectoryScreen(donors: List<DonorProfile>) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = donors.filter {
        it.name.contains(searchQuery, ignoreCase = true) ||
        it.bloodGroup.contains(searchQuery, ignoreCase = true) ||
        it.town.contains(searchQuery, ignoreCase = true)
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.SupervisorAccount, null, tint = EmergencyRed, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Admin: Donor Directory", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search Name or Blood Group...") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            shape = RoundedCornerShape(12.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered) { donor ->
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(donor.name, fontWeight = FontWeight.Bold)
                            Text("${donor.phone} | ${donor.bloodGroup}", fontSize = 12.sp, color = Color.Gray)
                        }
                        if (!donor.isAdmin) {
                            Button(
                                onClick = { FirebaseDatabase.getInstance().reference.child("donors").child(donor.phone).removeValue() },
                                colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed.copy(alpha = 0.8f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("REMOVE", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- 0. Splash Screen ---
@Composable
fun SplashScreen(onTimeout: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(id = R.drawable.blood_logo),
                contentDescription = null,
                modifier = Modifier.size(150.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Jeeva-Bandhu",
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                color = EmergencyRed
            )
            Text(
                "Rapid Response Donor Directory",
                fontSize = 14.sp,
                color = EmergencyRed.copy(alpha = 0.7f),
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(48.dp))
            CircularProgressIndicator(color = EmergencyRed, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
        }
    }
    LaunchedEffect(Unit) {
        delay(2500)
        onTimeout()
    }
}

// --- 1. Registration Screen ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistrationScreen(
    donors: List<DonorProfile>, 
    onRegistered: (DonorProfile) -> Unit, 
    onNavigateToLogin: () -> Unit,
    onNavigateToAdminRegister: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var bloodGroup by remember { mutableStateOf("O+") }
    
    var selectedTaluk by remember { mutableStateOf("Hassan") }
    var selectedHobli by remember { mutableStateOf("Hassan Kasaba") }
    var talukExpanded by remember { mutableStateOf(false) }
    var hobliExpanded by remember { mutableStateOf(false) }
    var groupExpanded by remember { mutableStateOf(false) }
    
    val town = "$selectedTaluk - $selectedHobli"
    val context = LocalContext.current

    Box(modifier = Modifier.fillMaxSize()) {
        TextButton(
            onClick = onNavigateToAdminRegister,
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
        ) {
            Text("Admin", color = EmergencyRed, fontWeight = FontWeight.Bold)
        }

        Column(modifier = Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Image(
                painter = painterResource(id = R.drawable.blood_logo),
                contentDescription = null,
                modifier = Modifier.size(150.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text("Jeeva-Bandhu", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = EmergencyRed)
            Spacer(modifier = Modifier.height(32.dp))
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text("Donor Registry", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    Spacer(modifier = Modifier.height(12.dp))
                    Row {
                        OutlinedTextField(value = age, onValueChange = { age = it }, label = { Text("Age") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        Spacer(modifier = Modifier.width(12.dp))
                        ExposedDropdownMenuBox(expanded = groupExpanded, onExpandedChange = { groupExpanded = !groupExpanded }, modifier = Modifier.weight(1f)) {
                            OutlinedTextField(value = bloodGroup, onValueChange = {}, readOnly = true, label = { Text("Group") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(groupExpanded) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                            ExposedDropdownMenu(expanded = groupExpanded, onDismissRequest = { groupExpanded = false }) {
                                listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-").forEach { group ->
                                    DropdownMenuItem(text = { Text(group) }, onClick = { bloodGroup = group; groupExpanded = false })
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    Row {
                        ExposedDropdownMenuBox(expanded = talukExpanded, onExpandedChange = { talukExpanded = !talukExpanded }, modifier = Modifier.weight(1f)) {
                            OutlinedTextField(value = selectedTaluk, onValueChange = {}, readOnly = true, label = { Text("Taluk") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(talukExpanded) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                            ExposedDropdownMenu(expanded = talukExpanded, onDismissRequest = { talukExpanded = false }) {
                                HassanLocations.keys.forEach { taluk ->
                                    DropdownMenuItem(text = { Text(taluk) }, onClick = { 
                                        selectedTaluk = taluk
                                        selectedHobli = HassanLocations[taluk]?.first() ?: ""
                                        talukExpanded = false 
                                    })
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        ExposedDropdownMenuBox(expanded = hobliExpanded, onExpandedChange = { hobliExpanded = !hobliExpanded }, modifier = Modifier.weight(1f)) {
                            OutlinedTextField(value = selectedHobli, onValueChange = {}, readOnly = true, label = { Text("Hobli") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(hobliExpanded) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                            ExposedDropdownMenu(expanded = hobliExpanded, onDismissRequest = { hobliExpanded = false }) {
                                (HassanLocations[selectedTaluk] ?: emptyList()).forEach { hobli ->
                                    DropdownMenuItem(text = { Text(hobli) }, onClick = { selectedHobli = hobli; hobliExpanded = false })
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                    Button(onClick = { 
                        val tName = name.trim(); val tPhone = phone.trim()
                        if (tName.isBlank() || tPhone.length < 10) { Toast.makeText(context, "Details incorrect", Toast.LENGTH_SHORT).show(); return@Button }
                        if (donors.any { it.phone == tPhone }) { Toast.makeText(context, "Phone already registered!", Toast.LENGTH_LONG).show() }
                        else onRegistered(DonorProfile(name = tName, phone = tPhone, bloodGroup = bloodGroup, age = age.toIntOrNull() ?: 25, town = town)) 
                    }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed)) {
                        Text("Register & Verify")
                    }
                    TextButton(onClick = onNavigateToLogin, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Go to Login", color = Color.Gray) }
                }
            }
        }
    }
}

// --- Admin Registration Screen ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminRegistrationScreen(onRegistered: (DonorProfile) -> Unit, onBack: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var bloodGroup by remember { mutableStateOf("O+") }
    
    var selectedTaluk by remember { mutableStateOf("Hassan") }
    var selectedHobli by remember { mutableStateOf("Hassan Kasaba") }
    var talukExpanded by remember { mutableStateOf(false) }
    var hobliExpanded by remember { mutableStateOf(false) }
    var groupExpanded by remember { mutableStateOf(false) }
    
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Image(
            painter = painterResource(id = R.drawable.blood_logo),
            contentDescription = null,
            modifier = Modifier.size(150.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text("Jeeva-Bandhu", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = EmergencyRed)
        Text("Admin Registration", color = Color.Black)
        Spacer(modifier = Modifier.height(24.dp))
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(modifier = Modifier.padding(24.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Admin Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                Spacer(modifier = Modifier.height(8.dp))
                
                Row {
                    ExposedDropdownMenuBox(expanded = groupExpanded, onExpandedChange = { groupExpanded = !groupExpanded }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(value = bloodGroup, onValueChange = {}, readOnly = true, label = { Text("Group") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(groupExpanded) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                        ExposedDropdownMenu(expanded = groupExpanded, onDismissRequest = { groupExpanded = false }) {
                            listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-").forEach { group ->
                                DropdownMenuItem(text = { Text(group) }, onClick = { bloodGroup = group; groupExpanded = false })
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    ExposedDropdownMenuBox(expanded = talukExpanded, onExpandedChange = { talukExpanded = !talukExpanded }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(value = selectedTaluk, onValueChange = {}, readOnly = true, label = { Text("Taluk") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(talukExpanded) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                        ExposedDropdownMenu(expanded = talukExpanded, onDismissRequest = { talukExpanded = false }) {
                            HassanLocations.keys.forEach { taluk ->
                                DropdownMenuItem(text = { Text(taluk) }, onClick = { 
                                    selectedTaluk = taluk
                                    selectedHobli = HassanLocations[taluk]?.first() ?: ""
                                    talukExpanded = false 
                                })
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                ExposedDropdownMenuBox(expanded = hobliExpanded, onExpandedChange = { hobliExpanded = !hobliExpanded }, modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(value = selectedHobli, onValueChange = {}, readOnly = true, label = { Text("Hobli") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(hobliExpanded) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                    ExposedDropdownMenu(expanded = hobliExpanded, onDismissRequest = { hobliExpanded = false }) {
                        (HassanLocations[selectedTaluk] ?: emptyList()).forEach { hobli ->
                            DropdownMenuItem(text = { Text(hobli) }, onClick = { selectedHobli = hobli; hobliExpanded = false })
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                Button(onClick = { 
                    if(name.isBlank() || email.isBlank() || password.isBlank()) {
                        Toast.makeText(context, "Fill all details", Toast.LENGTH_SHORT).show()
                    } else {
                        onRegistered(DonorProfile(name = name, phone = phone, email = email, password = password, bloodGroup = bloodGroup, town = "$selectedTaluk - $selectedHobli", isAdmin = true))
                    }
                }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed)) {
                    Text("Register as Admin")
                }
                TextButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Back", color = Color.Gray) }
            }
        }
    }
}

// --- 1.5 Login Screen ---
@Composable
fun LoginScreen(donors: List<DonorProfile>, onLoginSuccess: (DonorProfile) -> Unit, onNavigateToRegistration: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Image(
            painter = painterResource(id = R.drawable.blood_logo),
            contentDescription = null,
            modifier = Modifier.size(150.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text("Jeeva-Bandhu", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = EmergencyRed)
        Text("Donor Login", color = Color.Black)
        Spacer(modifier = Modifier.height(32.dp))
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(modifier = Modifier.padding(24.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                Spacer(modifier = Modifier.height(24.dp))
                Button(onClick = { 
                    val user = donors.find { it.name.trim().equals(name.trim(), true) && it.phone.trim() == phone.trim() }
                    if (user != null) onLoginSuccess(user) else Toast.makeText(context, "User not found!", Toast.LENGTH_SHORT).show()
                }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed)) {
                    Text("Login")
                }
                TextButton(onClick = onNavigateToRegistration, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("New User? Register", color = Color.Black) }
            }
        }
    }
}

// --- 2. Verification Screen ---
@Composable
fun VerificationScreen(phoneNumber: String, correctOtp: String, onResend: () -> Unit, onVerified: () -> Unit) {
    var otp by remember { mutableStateOf("") }
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.Lock, null, modifier = Modifier.size(64.dp), tint = EmergencyRed)
        Text("Verify $phoneNumber", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(32.dp))
        OutlinedTextField(value = otp, onValueChange = { if(it.length <= 4) otp = it }, label = { Text("4-Digit Code") }, modifier = Modifier.width(180.dp), shape = RoundedCornerShape(12.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        Spacer(modifier = Modifier.height(32.dp))
        Button(onClick = { if (otp == correctOtp) onVerified() else Toast.makeText(context, "Wrong code!", Toast.LENGTH_SHORT).show() }, enabled = otp.length == 4, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed)) {
            Text("Verify Now")
        }
        TextButton(onClick = onResend) { Text("Resend Code", color = EmergencyRed) }
    }
}

// --- 3. Dashboard Screen ---
@Composable
fun DashboardScreen(
    alerts: List<EmergencyAlert>, 
    currentUser: DonorProfile?, 
    donors: List<DonorProfile>,
    respondedAlerts: MutableMap<String, Boolean>,
    onViewMap: (EmergencyAlert) -> Unit
) {
    var selectedAlertForDetails by remember { mutableStateOf<EmergencyAlert?>(null) }
    val context = LocalContext.current

    if (selectedAlertForDetails != null) {
        val details = selectedAlertForDetails!!
        AlertDialog(
            onDismissRequest = { selectedAlertForDetails = null },
            title = { Text("Emergency Details", fontWeight = FontWeight.Bold, color = EmergencyRed) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailRow("Hospital", details.hospitalName)
                    DetailRow("Blood Group", details.bloodGroup)
                    DetailRow("Town", details.town)
                    DetailRow("Posted By", details.postedByName)
                    if (details.postedByPhone.isNotBlank()) {
                        DetailRow("Contact", details.postedByPhone)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedAlertForDetails = null }) { Text("CLOSE") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Bloodtype, null, tint = EmergencyRed, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Emergency Feed", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(alerts) { alert -> 
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { selectedAlertForDetails = alert },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(44.dp).background(EmergencyRed, CircleShape), contentAlignment = Alignment.Center) { 
                                Text(alert.bloodGroup, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Urgent ${alert.bloodGroup} needed", fontWeight = FontWeight.Bold, color = EmergencyRed)
                                Text("${alert.hospitalName}, ${alert.town}", color = Color.Gray)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onViewMap(alert) }) { Icon(Icons.Default.LocationOn, null, tint = EmergencyRed) }
                            
                            val isResponded = respondedAlerts[alert.id] == true || alert.respondedAt != null
                            Button(
                                onClick = { 
                                    if (!isResponded) {
                                        respondedAlerts[alert.id] = true
                                        updateAlertResponseInFirebase(alert.id)
                                        Toast.makeText(context, "I am coming!", Toast.LENGTH_SHORT).show()
                                        
                                        // Send notification to poster in app
                                        if (alert.postedByPhone.isNotBlank()) {
                                            sendNotificationToPoster(alert.postedByPhone, currentUser?.name ?: "A Donor", alert.hospitalName)
                                        }

                                        // Send SMS to EVERYONE registered EXCEPT the responder
                                        donors.forEach { donor ->
                                            if (donor.phone.isNotBlank() && donor.phone != currentUser?.phone) {
                                                sendAppSMS(context, donor.phone, "Jeeva-Bandhu: ${currentUser?.name ?: "A donor"} is responding to the emergency at ${alert.hospitalName}!")
                                            }
                                        }
                                    }
                                }, 
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isResponded) ReadyGreen else EmergencyRed
                                )
                            ) { 
                                Text(if (isResponded) "I AM COMING" else "RESPOND") 
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("$label:", color = Color.Gray, fontWeight = FontWeight.Medium)
        Text(value, fontWeight = FontWeight.Bold)
    }
}

// --- 4. Directory Screen ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectoryScreen(donors: List<DonorProfile>) {
    var searchQuery by remember { mutableStateOf("") }
    val context = LocalContext.current
    
    val filtered = donors.filter { 
        it.name.contains(searchQuery, ignoreCase = true) || 
        it.bloodGroup.contains(searchQuery, ignoreCase = true) ||
        it.town.contains(searchQuery, ignoreCase = true)
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Bloodtype, null, tint = EmergencyRed, modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Donor Directory", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(16.dp))
        
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search by Name or Blood Group") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            shape = RoundedCornerShape(12.dp),
            singleLine = true
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered) { donor ->
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(45.dp).background(EmergencyRed.copy(0.1f), CircleShape), contentAlignment = Alignment.Center) {
                            Text(donor.bloodGroup, fontWeight = FontWeight.Bold, color = EmergencyRed)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) { 
                            Text(donor.name, fontWeight = FontWeight.Bold)
                            Text(donor.town, fontSize = 12.sp, color = Color.Gray) 
                        }
                        
                        IconButton(onClick = {
                            val intent = Intent(Intent.ACTION_DIAL, "tel:${donor.phone}".toUri())
                            context.startActivity(intent)
                        }) {
                            Icon(Icons.Default.Call, null, tint = ReadyGreen)
                        }
                        
                        IconButton(onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, "https://api.whatsapp.com/send?phone=91${donor.phone}".toUri())
                            context.startActivity(intent)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.Chat, null, tint = Color(0xFF25D366))
                        }
                    }
                }
            }
        }
    }
}

// --- 5. Post Alert Screen ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostAlertScreen(currentUser: DonorProfile?, onPost: (EmergencyAlert) -> Unit) {
    var hospital by remember { mutableStateOf("") }
    
    var selectedTaluk by remember { mutableStateOf("Hassan") }
    var selectedHobli by remember { mutableStateOf("Hassan Kasaba") }
    var talukExpanded by remember { mutableStateOf(false) }
    var hobliExpanded by remember { mutableStateOf(false) }
    
    var group by remember { mutableStateOf("O+") }
    var groupExpanded by remember { mutableStateOf(false) }
    
    val town = "$selectedTaluk - $selectedHobli"
    val context = LocalContext.current
    
    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AddCircle, null, tint = EmergencyRed, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Post Emergency", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = EmergencyRed)
        }
        Spacer(modifier = Modifier.height(32.dp))
        
        OutlinedTextField(value = hospital, onValueChange = { hospital = it }, label = { Text("Hospital Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
        Spacer(modifier = Modifier.height(16.dp))
        
        Row {
            ExposedDropdownMenuBox(expanded = talukExpanded, onExpandedChange = { talukExpanded = !talukExpanded }, modifier = Modifier.weight(1f)) {
                OutlinedTextField(value = selectedTaluk, onValueChange = {}, readOnly = true, label = { Text("Taluk") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(talukExpanded) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                ExposedDropdownMenu(expanded = talukExpanded, onDismissRequest = { talukExpanded = false }) {
                    HassanLocations.keys.forEach { taluk ->
                        DropdownMenuItem(text = { Text(taluk) }, onClick = { 
                            selectedTaluk = taluk
                            selectedHobli = HassanLocations[taluk]?.first() ?: ""
                            talukExpanded = false 
                        })
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            ExposedDropdownMenuBox(expanded = hobliExpanded, onExpandedChange = { hobliExpanded = !hobliExpanded }, modifier = Modifier.weight(1f)) {
                OutlinedTextField(value = selectedHobli, onValueChange = {}, readOnly = true, label = { Text("Hobli") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(hobliExpanded) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                ExposedDropdownMenu(expanded = hobliExpanded, onDismissRequest = { hobliExpanded = false }) {
                    (HassanLocations[selectedTaluk] ?: emptyList()).forEach { hobli ->
                        DropdownMenuItem(text = { Text(hobli) }, onClick = { selectedHobli = hobli; hobliExpanded = false })
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        
        ExposedDropdownMenuBox(expanded = groupExpanded, onExpandedChange = { groupExpanded = !groupExpanded }) {
            OutlinedTextField(
                value = group,
                onValueChange = {},
                readOnly = true,
                label = { Text("Blood Group Required") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(groupExpanded) },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
            ExposedDropdownMenu(expanded = groupExpanded, onDismissRequest = { groupExpanded = false }) {
                listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-").forEach { g ->
                    DropdownMenuItem(text = { Text(g) }, onClick = { group = g; groupExpanded = false })
                }
            }
        }
        
        Spacer(modifier = Modifier.height(40.dp))
        
        Button(onClick = { 
            if(hospital.isNotBlank() && town.isNotBlank()) {
                onPost(EmergencyAlert(
                    bloodGroup = group, 
                    hospitalName = hospital, 
                    town = town,
                    postedByName = currentUser?.name ?: "Unknown",
                    postedByPhone = currentUser?.phone ?: ""
                ))
            } else {
                Toast.makeText(context, "Please enter hospital and town", Toast.LENGTH_SHORT).show()
            }
        }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed)) {
            Text("SEND ALERT", fontWeight = FontWeight.Bold)
        }
    }
}

// --- 6. Health Tracker ---
@Composable
fun HealthTrackerScreen(donor: DonorProfile?) {
    val context = LocalContext.current
    val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    
    // State for local date tracking
    var lastDateStr by remember(donor?.lastDonationDate) { mutableStateOf(donor?.lastDonationDate ?: "") }
    
    val today = LocalDate.now()
    val lastDate = if (lastDateStr.isNotEmpty()) try { LocalDate.parse(lastDateStr, formatter) } catch(_: Exception) { null } else null
    
    val daysPassed = if (lastDate != null) ChronoUnit.DAYS.between(lastDate, today) else 91 
    val isEligible = daysPassed >= 90
    val progress = (daysPassed.toFloat() / 90f).coerceAtMost(1f)
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(scrollState),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Favorite, null, modifier = Modifier.size(40.dp), tint = EmergencyRed)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Donation Health", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        
        Spacer(modifier = Modifier.height(30.dp))
        
        // Progress Tracker
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(160.dp)) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxSize(),
                color = if (isEligible) ReadyGreen else EmergencyRed,
                strokeWidth = 10.dp,
                trackColor = Color.LightGray.copy(alpha = 0.3f)
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (isEligible) {
                    Icon(Icons.Default.CheckCircle, null, tint = ReadyGreen, modifier = Modifier.size(48.dp))
                    Text("Ready", fontWeight = FontWeight.Bold, color = ReadyGreen)
                } else {
                    Text("${90 - daysPassed}", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = EmergencyRed)
                    Text("Days Left", fontSize = 12.sp, color = Color.Gray)
                }
            }
        }
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Donation Eligibility", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = EmergencyRed)
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), thickness = 0.5.dp)
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Last Donation", color = Color.Gray, fontSize = 14.sp)
                        Text(lastDateStr.ifEmpty { "Not Recorded" }, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            val dpd = android.app.DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    val selectedDate = LocalDate.of(year, month + 1, dayOfMonth)
                                    val selectedDateStr = selectedDate.format(formatter)
                                    lastDateStr = selectedDateStr
                                    donor?.let { saveDonorToFirebase(context, it.copy(lastDonationDate = selectedDateStr)) }
                                },
                                lastDate?.year ?: today.year, 
                                (lastDate?.monthValue ?: today.monthValue) - 1, 
                                lastDate?.dayOfMonth ?: today.dayOfMonth
                            )
                            dpd.datePicker.maxDate = System.currentTimeMillis()
                            dpd.show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Update", fontSize = 12.sp)
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Text(
                    if (isEligible) "You are eligible to donate today!" else "Wait ${90 - daysPassed} more days to donate safely.",
                    color = if (isEligible) ReadyGreen else Color.Gray,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                    fontSize = 13.sp
                )
            }
        }
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Donor Profile", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = EmergencyRed)
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), thickness = 0.5.dp)
                
                ProfileRow("Name", donor?.name ?: "N/A")
                ProfileRow("Blood Group", donor?.bloodGroup ?: "N/A")
                ProfileRow("Age", donor?.age?.toString() ?: "N/A")
                ProfileRow("Town", donor?.town ?: "N/A")
                ProfileRow("Phone", donor?.phone ?: "N/A")
                if (donor?.email?.isNotBlank() == true) {
                    ProfileRow("Email", donor.email)
                }
                ProfileRow("Donor ID", donor?.id ?: "N/A")
            }
        }
    }
}

@Composable
fun ProfileRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color.Gray)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

// --- 7. Map Screen ---
@Composable
fun MapScreen(alert: EmergencyAlert?, onBack: () -> Unit) {
    val context = LocalContext.current
    val hospitalLoc = remember(alert) { LatLng(alert?.latitude ?: 12.9716, alert?.longitude ?: 77.5946) }
    val cameraState = rememberCameraPositionState(alert?.id ?: "def") {
        position = CameraPosition.fromLatLngZoom(hospitalLoc, 15f)
    }
    
    // Ensure camera updates when alert changes
    LaunchedEffect(hospitalLoc) {
        cameraState.position = CameraPosition.fromLatLngZoom(hospitalLoc, 15f)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GoogleMap(modifier = Modifier.fillMaxSize(), cameraPositionState = cameraState) {
            Marker(state = remember(hospitalLoc) { MarkerState(position = hospitalLoc) }, title = alert?.hospitalName)
        }
        IconButton(onClick = onBack, modifier = Modifier.padding(16.dp).background(Color.White, CircleShape)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
        Card(modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(alert?.hospitalName ?: "Hospital", fontWeight = FontWeight.Bold)
                Button(onClick = {
                    val uri = "google.navigation:q=${hospitalLoc.latitude},${hospitalLoc.longitude}".toUri()
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps"))
                }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = ReadyGreen)) { Text("NAVIGATE") }
            }
        }
    }
}

// --- 8. Chatbot Screen ---
@Composable
fun ChatbotScreen(onBack: () -> Unit) {
    var messages by remember { 
        mutableStateOf(listOf(ChatMessage("Hi! I'm JeevaBot. Ask me anything about blood donation eligibility, preparation, or aftercare.", false))) 
    }
    var inputText by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    
    val suggestions = listOf(
        "I had a tattoo 2 months ago, can I donate?",
        "How long after antibiotics is it safe?",
        "What should I eat before donating?",
        "Can I donate during periods?"
    )

    val responses = mapOf(
        suggestions[0] to "In India, you should wait for 6-12 months after a tattoo or piercing before donating blood to ensure safety.",
        suggestions[1] to "You should wait at least 7-14 days after your last dose of antibiotics and ensure you are fully recovered before donating.",
        suggestions[2] to "Eat a healthy, low-fat meal and drink plenty of water. Avoid alcohol for 24 hours before donating.",
        suggestions[3] to "Yes, you can donate during your period if you feel well and your hemoglobin levels are within the required range."
    )

    fun getAiResponse(query: String): String {
        return responses[query] ?: when {
            query.contains("weight", true) || query.contains("kg", true) -> "You should weigh at least 45-50 kg to donate. Your hemoglobin should also be above 12.5 g/dL."
            query.contains("age", true) || query.contains("old", true) -> "The standard age for donation is 18 to 65 years."
            query.contains("alcohol", true) || query.contains("drink", true) -> "Avoid alcohol for 24 hours before donation as it causes dehydration."
            query.contains("smoke", true) -> "Don't smoke for 2 hours before and 2 hours after donation to avoid fainting."
            query.contains("medicine", true) || query.contains("pill", true) -> "It depends on the medicine. Aspirin requires a 48-hour gap, while most blood pressure meds are okay."
            query.contains("travel", true) -> "If you travelled to malaria-prone areas, you might need to wait for 3-12 months."
            query.contains("hello", true) || query.contains("hi", true) -> "Hello! I'm JeevaBot, your AI blood donation assistant. How can I help you today?"
            else -> "JeevaBot: Eligibility depends on your health, travel, and medical history. Most healthy adults can donate every 3 months. For a real-time expert answer, you can also consult the doctor at the donation camp!"
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color.White).imePadding()) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, start = 8.dp, end = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column {
                Text("JeevaBot", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF001F3F))
                Text("AI eligibility assistant", fontSize = 12.sp, color = Color.Gray)
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = Color(0xFFEEEEEE))

        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(vertical = 16.dp)
        ) {
            items(messages) { msg ->
                ChatBubble(text = msg.text, isUser = msg.isUser)
            }
        }

        // Suggestions (Horizontal scrollable)
        if (messages.size <= 2) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().background(Color(0xFFF9F9F9)).padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(suggestions) { suggestion ->
                    Surface(
                        onClick = {
                            if (!messages.any { it.text == suggestion }) {
                                val userMsg = ChatMessage(suggestion, true)
                                val aiMsg = ChatMessage(responses[suggestion] ?: "", false)
                                messages = messages + userMsg + aiMsg
                                coroutineScope.launch { listState.animateScrollToItem(messages.size - 1) }
                            }
                        },
                        shape = RoundedCornerShape(20.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.LightGray),
                        color = Color.White
                    ) {
                        Text(suggestion, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fontSize = 12.sp)
                    }
                }
            }
        }

        // Input Area
        HorizontalDivider(thickness = 0.5.dp, color = Color(0xFFEEEEEE))
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Ask anything...") },
                shape = RoundedCornerShape(28.dp),
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EmergencyRed,
                    unfocusedBorderColor = Color.LightGray
                )
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        val userText = inputText
                        val userMsg = ChatMessage(userText, true)
                        messages = messages + userMsg
                        inputText = ""
                        coroutineScope.launch {
                            listState.animateScrollToItem(messages.size - 1)
                            delay(600)
                            val aiMsg = ChatMessage(getAiResponse(userText), false)
                            messages = messages + aiMsg
                            listState.animateScrollToItem(messages.size - 1)
                        }
                    }
                },
                modifier = Modifier.background(EmergencyRed, CircleShape).size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun ChatBubble(text: String, isUser: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) EmergencyRed.copy(alpha = 0.1f) else Color(0xFFF5F5F5)
            ),
            modifier = Modifier.widthIn(max = 300.dp),
            elevation = CardDefaults.cardElevation(0.dp)
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                color = if (isUser) EmergencyRed else Color.Black,
                fontSize = 15.sp
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun DefaultPreview() { Jeeva_BandhuTheme { Surface(modifier = Modifier.fillMaxSize()) { JeevaBandhuApp() } } }

// --- 9. Blood Banks Screen ---
@Composable
fun BloodBanksScreen() {
    val bloodBanks = listOf(
        BloodBank("Hassan District Blood Bank", "District Hospital, Hassan", "Hassan", "08172267333"),
        BloodBank("KIMS Blood Bank", "Vidyanagar, Hubballi", "Hubballi", "08362372222"),
        BloodBank("BIMS Blood Bank", "Civil Hospital, Belagavi", "Belagavi", "08312400241"),
        BloodBank("Mysore Medical College", "K R Hospital, Mysuru", "Mysuru", "08212421112"),
        BloodBank("Red Cross Blood Centre", "Station Road, Hubballi", "Hubballi", "08362362222")
    )
    
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.LocalHospital, null, tint = EmergencyRed, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Blood Banks", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = EmergencyRed)
        }
        Spacer(modifier = Modifier.height(16.dp))
        
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(bloodBanks) { bank ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(2.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp).background(EmergencyRed.copy(0.1f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.LocationCity, null, tint = EmergencyRed, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bank.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(bank.address, color = Color.Gray, fontSize = 13.sp)
                            if (bank.isOpen24x7) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Schedule, null, tint = ReadyGreen, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Open 24x7", color = ReadyGreen, fontSize = 12.sp)
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_DIAL, "tel:${bank.phone}".toUri())
                                context.startActivity(intent)
                            },
                            modifier = Modifier.background(EmergencyRed.copy(0.1f), CircleShape).size(36.dp)
                        ) {
                            Icon(Icons.Default.Call, null, tint = EmergencyRed, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
