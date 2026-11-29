package com.hamed.smartdelivery

import android.Manifest
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import kotlinx.coroutines.launch
import com.hamed.smartdelivery.database.RiyadhClusterRepository
import com.hamed.smartdelivery.domain.ClusterCandidate
import com.hamed.smartdelivery.domain.ClusterEngine
import com.hamed.smartdelivery.domain.ClusterEngineState
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.hamed.smartdelivery.domain.PrimaryAction
import com.hamed.smartdelivery.domain.WorkCommand
import com.hamed.smartdelivery.domain.WorkMode
import com.hamed.smartdelivery.domain.WorkReducer
import com.hamed.smartdelivery.domain.WorkState
import com.hamed.smartdelivery.location.LocationTrackingService
import com.hamed.smartdelivery.database.RiyadhDatabase

private val Night = Color(0xFF07111F)
private val Cyan = Color(0xFF52E5D2)
private val Blue = Color(0xFF559BFF)
private val Glass = Color(0xFF17283A).copy(alpha = 0.72f)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var state by remember { mutableStateOf(WorkState()) }
            MaterialTheme(colorScheme = darkColorScheme(
                background = Night,
                surface = Color(0xFF102033),
                primary = Cyan,
                secondary = Blue,
                onBackground = Color(0xFFEAF4FF),
                onSurface = Color(0xFFEAF4FF)
            )) {
                Surface(modifier = Modifier.fillMaxSize(), color = Night) {
                    DriverHome(
                        state = state,
                        onCommand = { command -> state = WorkReducer.reduce(state, command) }
                    )
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun DriverHome(state: WorkState, onCommand: (WorkCommand) -> Unit) {
    val context = LocalContext.current
    val searching = state.mode == WorkMode.SEARCHING
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    var databaseStatus by remember { mutableStateOf("جارٍ التحقق من قاعدة الرياض الأصلية…") }
    var clusterRepository by remember { mutableStateOf<RiyadhClusterRepository?>(null) }
    var currentCoordinates by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var currentBearing by remember { mutableStateOf<Float?>(null) }
    var nearbyClusters by remember { mutableStateOf<List<ClusterCandidate>>(emptyList()) }
    var clusterEngine by remember { mutableStateOf(ClusterEngineState()) }
    val locationScope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(Unit) {
        databaseStatus = try {
            val verified = withContext(Dispatchers.IO) {
                val result = RiyadhDatabase.verifyAndOpen(context)
                result to RiyadhClusterRepository(context)
            }
            clusterRepository = verified.second
            "قاعدة الرياض موثّقة • ${verified.first.userTableCount} جدول"
        } catch (error: Exception) {
            "تعذّر التحقق من قاعدة الرياض: ${error.message ?: "خطأ غير معروف"}"
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val hasLocation = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (hasLocation && clusterRepository != null) {
            permissionMessage = null
            onCommand(WorkCommand.StartSearch)
        } else if (hasLocation) {
            permissionMessage = "قاعدة الرياض لم تجتز التحقق؛ تم منع تشغيل البحث"
        } else {
            permissionMessage = "يلزم السماح بالموقع لتشغيل البحث والتجمعات"
        }
    }


    DisposableEffect(searching, clusterRepository) {
        val repository = clusterRepository
        if (!searching || repository == null) {
            onDispose { }
        } else {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: android.content.Context?, intent: Intent?) {
                    if (intent?.action != LocationTrackingService.ACTION_LOCATION_UPDATE) return
                    val lat = intent.getDoubleExtra(LocationTrackingService.EXTRA_LATITUDE, Double.NaN)
                    val lon = intent.getDoubleExtra(LocationTrackingService.EXTRA_LONGITUDE, Double.NaN)
                    if (!lat.isFinite() || !lon.isFinite()) return
                    currentCoordinates = lat to lon
                    currentBearing = if (intent.getBooleanExtra(LocationTrackingService.EXTRA_HAS_BEARING, false)) {
                        intent.getFloatExtra(LocationTrackingService.EXTRA_BEARING, 0f)
                    } else null
                    locationScope.launch {
                        val candidates = withContext(Dispatchers.IO) {
                            runCatching { repository.nearest(lat, lon, 30) }.getOrDefault(emptyList())
                        }
                        nearbyClusters = candidates
                        clusterEngine = ClusterEngine.updateLocation(
                            clusterEngine, lat, lon, candidates, System.currentTimeMillis()
                        )
                    }
                }
            }
            ContextCompat.registerReceiver(
                context, receiver,
                IntentFilter(LocationTrackingService.ACTION_LOCATION_UPDATE),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            onDispose { runCatching { context.unregisterReceiver(receiver) } }
        }
    }

    DisposableEffect(Unit) {
        onDispose { runCatching { clusterRepository?.close() } }
    }

    LaunchedEffect(searching) {
        val serviceIntent = Intent(context, LocationTrackingService::class.java)
        if (searching) {
            ContextCompat.startForegroundService(context, serviceIntent)
        } else {
            context.stopService(serviceIntent)
        }
    }

    val pulse by animateFloatAsState(if (searching) 1.04f else 1f, label = "mode-pulse")
    val accent by animateColorAsState(if (searching) Cyan else Blue, label = "mode-color")
    val actionLabel = when (state.primaryAction) {
        PrimaryAction.START_SEARCH -> "البحث عن الطلبات"
        PrimaryAction.ORDER_RECEIVED -> "وصلني طلب"
        PrimaryAction.TASK_COMPLETE -> "انتهاء المهمة"
    }
    val command = when (state.primaryAction) {
        PrimaryAction.START_SEARCH -> WorkCommand.StartSearch
        PrimaryAction.ORDER_RECEIVED -> WorkCommand.OrderReceived
        PrimaryAction.TASK_COMPLETE -> WorkCommand.TaskCompleted
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(Color(0xFF07111F), Color(0xFF102B40), Color(0xFF07111F))))
            .padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("HAMED", color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                    Text("سمارت دليفري", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Surface(color = Glass, shape = RoundedCornerShape(50), modifier = Modifier.alpha(0.95f)) {
                    Text(
                        if (searching) "● يبحث الآن" else "● متوقف",
                        color = accent,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Text(databaseStatus, color = if (databaseStatus.startsWith("قاعدة الرياض موثّقة")) Cyan else Color(0xFFFFC078), fontSize = 11.sp)

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Glass)
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (searching) "وضع البحث نشط" else if (state.hasReceivedOrder) "تم استلام الطلب" else "جاهز للانطلاق",
                        color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(
                        when {
                            searching -> "البحث نشط. يتم تحديث موقعك واختيار التجمعات من قاعدة الرياض الأصلية."
                            state.hasReceivedOrder -> "توقف البحث وتتبع الموقع. أكمل المهمة ثم ارجع للبحث."
                            else -> "ابدأ البحث وقت ما تكون مستعداً. لن يعمل GPS في وضع التوقف."
                        },
                        color = Color(0xFFD5E2EF), fontSize = 14.sp, lineHeight = 21.sp
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth().height(320.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0C1B2B).copy(alpha = 0.82f))
            ) {
                Box(Modifier.fillMaxSize()) {
                    val coords = currentCoordinates
                    DriverMap(
                        latitude = coords?.first,
                        longitude = coords?.second,
                        bearing = currentBearing,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                            .background(Glass, RoundedCornerShape(14.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            if (!searching) "الخريطة • وضع التوقف"
                            else if (coords == null) "بانتظار إشارة GPS…"
                            else "موقعك مثبت على الخريطة",
                            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold
                        )
                        nearbyClusters.take(3).forEachIndexed { index, cluster ->
                            Text(
                                "${index + 1}. ${cluster.name} • ${cluster.placeCount} موقع",
                                color = Color(0xFFD5E2EF), fontSize = 10.sp
                            )
                        }
                    }
                }
            }

            if (searching && currentCoordinates != null) {
                val coordinates = currentCoordinates!!
                val currentCluster = clusterEngine.current
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            clusterEngine = ClusterEngine.switchManually(
                                clusterEngine, coordinates.first, coordinates.second,
                                nearbyClusters, System.currentTimeMillis()
                            )
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B4560))
                    ) { Text("تبديل التجمع") }
                    Button(
                        onClick = {
                            clusterEngine = ClusterEngine.reset(
                                coordinates.first, coordinates.second,
                                nearbyClusters, System.currentTimeMillis()
                            )
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF254A52))
                    ) { Text("تهيئة التجمعات") }
                }
                Text(
                    currentCluster?.let { "التجمع المختار: ${it.name} • ${it.placeCount} موقع" }
                        ?: "لا يوجد تجمع متاح قريب حالياً",
                    color = Color(0xFFD5E2EF), fontSize = 12.sp
                )
                clusterEngine.visit?.let { visit ->
                    val remaining = visit.remainingDwellMillis(System.currentTimeMillis()).coerceAtLeast(0L)
                    Text(
                        "وقت البقاء: %02d:%02d".format(remaining / 60_000, (remaining / 1_000) % 60),
                        color = Cyan, fontSize = 12.sp
                    )
                }
            }

            if (permissionMessage != null) {
                Text(permissionMessage!!, color = Color(0xFFFFC078), fontSize = 12.sp)
            }

            Button(
                enabled = state.primaryAction != PrimaryAction.START_SEARCH || clusterRepository != null,
                onClick = {
                    if (state.primaryAction == PrimaryAction.START_SEARCH && clusterRepository == null) {
                        permissionMessage = "انتظر التحقق من قاعدة الرياض الأصلية قبل بدء البحث"
                    } else if (state.primaryAction == PrimaryAction.START_SEARCH) {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                if (android.os.Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS
                                else Manifest.permission.ACCESS_COARSE_LOCATION
                            ).distinct().toTypedArray()
                        )
                    } else {
                        onCommand(command)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(62.dp).scale(pulse),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent.copy(alpha = 0.88f),
                    contentColor = Color(0xFF061522)
                )
            ) {
                Text(actionLabel, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }

            if (state.shouldShowEndWork) {
                Button(
                    onClick = { onCommand(WorkCommand.EndWork) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White.copy(alpha = 0.10f),
                        contentColor = Color.White
                    )
                ) { Text("إنهاء العمل", fontWeight = FontWeight.SemiBold) }
            }
            Spacer(Modifier.height(2.dp))
            Text("قيادة أذكى • تركيز أعلى • طريق أوضح", color = Color(0xFF8197AD), fontSize = 11.sp)
        }
    }
}
