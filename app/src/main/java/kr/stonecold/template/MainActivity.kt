package kr.stonecold.wadb

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import kr.stonecold.wadb.ui.theme.AndroidTemplateTheme

private const val CHANNEL = "wireless_adb"
private const val NOTIFICATION_ID = 5555

data class AdbState(val enabled: Boolean = false, val busy: Boolean = true, val message: String = "상태 확인 중")

object AdbRepository {
    suspend fun listening(): Boolean = withContext(Dispatchers.IO) {
        runCatching { Socket().use { it.connect(InetSocketAddress("127.0.0.1", 5555), 500) }; true }.getOrDefault(false)
    }
    suspend fun setEnabled(enabled: Boolean): String? = withContext(Dispatchers.IO) {
        try {
            val port = if (enabled) "5555" else "-1"
            val process = ProcessBuilder("su", "-c", "setprop service.adb.tcp.port $port && stop adbd && start adbd").redirectErrorStream(true).start()
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                "루트 권한 요청 또는 명령 실행 시간이 초과됐습니다."
            } else if (process.exitValue() != 0) {
                "명령 실행에 실패했습니다. 루트 권한과 기기 설정을 확인하세요."
            } else null
        } catch (_: Exception) { "su를 실행할 수 없습니다. 루트 권한을 확인하세요." }
    }
}

object AdbNotification {
    fun update(context: Context, enabled: Boolean) {
        val manager = NotificationManagerCompat.from(context)
        if (!enabled) { manager.cancel(NOTIFICATION_ID); return }
        if (!manager.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val system = context.getSystemService(NotificationManager::class.java)
        system.createNotificationChannel(NotificationChannel(CHANNEL, "Wireless ADB", NotificationManager.IMPORTANCE_LOW))
        val intent = PendingIntent.getActivity(context, 0, Intent(context, DisableActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_adb_notification)
            .setContentTitle("Wireless ADB 활성화")
            .setContentText("포트 5555 사용 중 · 탭하여 비활성화")
            .setOngoing(true).setContentIntent(intent).build()
        manager.notify(NOTIFICATION_ID, notification)
    }
}

internal fun operationMessage(requested: Boolean, actual: Boolean, error: String?): String =
    error ?: if (actual == requested) {
        if (actual) "5555 포트가 열려 있습니다." else "5555 포트가 닫혀 있습니다."
    } else "요청한 상태가 적용되지 않았습니다. 기기의 adbd 설정을 확인하세요."

internal fun usableIpv4Addresses(addresses: List<InetAddress>): List<String> = addresses
    .filterIsInstance<Inet4Address>()
    .filterNot { it.isLoopbackAddress || it.isLinkLocalAddress || it.isAnyLocalAddress || it.isMulticastAddress }
    .mapNotNull { it.hostAddress }
    .distinct()
    .sorted()

class AdbViewModel : ViewModel() {
    private var operationRunning = false
    private val mutableWifiAddresses = MutableStateFlow<List<String>>(emptyList())
    val wifiAddresses = mutableWifiAddresses.asStateFlow()
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    fun monitorWifi(context: Context) {
        if (networkCallback != null) return
        val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)
        connectivityManager = manager
        val linkPropertiesByNetwork = mutableMapOf<Network, LinkProperties>()
        fun update() {
            val addresses = linkPropertiesByNetwork.values
                .flatMap { it.linkAddresses }
                .map { it.address }
            mutableWifiAddresses.value = usableIpv4Addresses(addresses)
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                linkPropertiesByNetwork.remove(network)
                update()
            }
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                linkPropertiesByNetwork[network] = linkProperties
                update()
            }
        }
        networkCallback = callback
        manager.registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), callback)
    }

    override fun onCleared() {
        networkCallback?.let { connectivityManager?.unregisterNetworkCallback(it) }
        networkCallback = null
        connectivityManager = null
    }
    private val mutableState = MutableStateFlow(AdbState())
    val state = mutableState.asStateFlow()
    fun refresh(context: Context) { if (mutableState.value.busy && mutableState.value.message != "상태 확인 중") return; viewModelScope.launch {
        val enabled = AdbRepository.listening()
        mutableState.value = AdbState(enabled, false, if (enabled) "5555 포트가 열려 있습니다." else "5555 포트가 닫혀 있습니다.")
        AdbNotification.update(context.applicationContext, enabled)
    } }
    fun toggle(context: Context, enabled: Boolean) {
        if (operationRunning) return
        operationRunning = true
        viewModelScope.launch {
        mutableState.value = mutableState.value.copy(busy = true, message = "설정 적용 중…")
        val error = AdbRepository.setEnabled(enabled)
        delay(1200)
        val actual = AdbRepository.listening()
        val message = operationMessage(enabled, actual, error)
        mutableState.value = AdbState(actual, false, message)
        AdbNotification.update(context.applicationContext, actual)
        operationRunning = false
    } }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AndroidTemplateTheme {
                AppUpdateEffect()
                val vm: AdbViewModel = viewModel()
                val state by vm.state.collectAsStateWithLifecycle()
                val wifiAddresses by vm.wifiAddresses.collectAsStateWithLifecycle()
                val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) vm.toggle(this@MainActivity, true)
                }
                val owner = LocalLifecycleOwner.current
                DisposableEffect(owner) {
                    val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME && !vm.state.value.busy) vm.refresh(this@MainActivity) }
                    owner.lifecycle.addObserver(observer)
                    onDispose { owner.lifecycle.removeObserver(observer) }
                }
                LaunchedEffect(Unit) {
                    vm.monitorWifi(this@MainActivity)
                    vm.refresh(this@MainActivity)
                }
                Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
                    Column(Modifier.padding(padding).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Wireless ADB", style = MaterialTheme.typography.headlineMedium)
                        Text("루트 권한으로 TCP 포트 5555를 제어합니다.")
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(if (state.enabled) "활성화" else "비활성화")
                            Switch(modifier = Modifier.semantics { contentDescription = "Wireless ADB" }, checked = state.enabled, enabled = !state.busy, onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else vm.toggle(this@MainActivity, enabled)
                            })
                        }
                        Text(state.message)
                        Text("Wi-Fi IP 주소", style = MaterialTheme.typography.titleMedium)
                        if (wifiAddresses.isEmpty()) {
                            Text("Wi-Fi에 연결되어 있지 않거나 IPv4 주소가 없습니다.")
                        } else {
                            wifiAddresses.forEach { address ->
                                val command = "adb connect $address:5555"
                                Text(address)
                                Text(command, style = MaterialTheme.typography.bodyMedium)
                                OutlinedButton(onClick = {
                                    val clipboard = getSystemService(ClipboardManager::class.java)
                                    clipboard.setPrimaryClip(ClipData.newPlainText("ADB 연결 명령", command))
                                }) { Text("연결 명령 복사") }
                            }
                        }
                        if (!NotificationManagerCompat.from(this@MainActivity).areNotificationsEnabled()) {
                            Text("알림이 차단되어 있습니다. 설정에서 알림을 허용하세요.")
                            OutlinedButton(onClick = { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())) }) { Text("앱 설정 열기") }
                        }
                        OutlinedButton(onClick = { vm.refresh(this@MainActivity) }, enabled = !state.busy) { Text("상태 새로고침") }
                        Text("알림을 누르면 비활성화합니다. 같은 네트워크에서 adb connect 기기IP:5555로 연결할 수 있습니다.")
                    }
                }
            }
        }
    }
}

class DisableActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AndroidTemplateTheme {
                val vm: AdbViewModel = viewModel()
                val state by vm.state.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { vm.toggle(this@DisableActivity, false) }
                Scaffold { padding ->
                    Column(Modifier.padding(padding).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Wireless ADB 비활성화", style = MaterialTheme.typography.headlineSmall)
                        Text(state.message)
                        if (!state.busy) Button(onClick = { finish() }) { Text("닫기") }
                    }
                }
            }
        }
    }
}
