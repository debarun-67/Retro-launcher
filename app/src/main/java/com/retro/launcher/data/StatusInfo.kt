package com.retro.launcher.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.telephony.SignalStrength
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import com.retro.launcher.core.Prefs
import com.retro.launcher.ui.pager.PagerListener
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class BtBatteryDevice(
    val name: String,
    val batteryPct: Int, // 0..100, or -1 if connected without HFP battery reporting
)

/**
 * Pure Kotlin formatters for status bar badges (unit-testable).
 */
object StatusFormat {
    fun networkTypeLabel(networkType: Int, overrideType: Int): String {
        when (overrideType) {
            TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> return "5G+"
            TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> return "5G"
            TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO,
            TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA -> return "4G+"
        }
        return when (networkType) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G"
            TelephonyManager.NETWORK_TYPE_LTE -> "4G"
            TelephonyManager.NETWORK_TYPE_HSPAP -> "H+"
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA -> "H"
            TelephonyManager.NETWORK_TYPE_UMTS,
            TelephonyManager.NETWORK_TYPE_EVDO_0,
            TelephonyManager.NETWORK_TYPE_EVDO_A,
            TelephonyManager.NETWORK_TYPE_EVDO_B -> "3G"
            TelephonyManager.NETWORK_TYPE_EDGE -> "E"
            TelephonyManager.NETWORK_TYPE_GPRS,
            TelephonyManager.NETWORK_TYPE_CDMA,
            TelephonyManager.NETWORK_TYPE_1xRTT -> "2G"
            else -> ""
        }
    }

    fun wifiBarsFromRssi(rssi: Int): Int {
        if (rssi == Int.MIN_VALUE || rssi <= -120) return 0
        return when {
            rssi >= -55 -> 4
            rssi >= -67 -> 3
            rssi >= -77 -> 2
            rssi >= -88 -> 1
            else -> 0
        }
    }
}

/**
 * Live status-bar state holder registered ONLY while the launcher is visible AND the system
 * notification bar is hidden. Zero background wakeups when invisible or screen-off.
 */
class StatusInfo(private val context: Context) {

    private val batteryPrefs by lazy { Prefs(context) }

    var batteryPct: Int = 100
        private set
    var batteryCharging: Boolean = false
        private set
    var batteryTempC: Float = Float.NaN
        private set

    // SIM 1 (Primary / Mobile Data SIM)
    var simNetworkLabel: String = ""
        private set
    var simSignalBars: Int = 0
        private set
    var hasSimSignal: Boolean = false
        private set

    // SIM 2 (Secondary SIM when active & discoverable)
    var sim2NetworkLabel: String = ""
        private set
    var sim2SignalBars: Int = 0
        private set
    var hasSim2Signal: Boolean = false
        private set

    var wifiEnabled: Boolean = false
        private set
    var wifiConnected: Boolean = false
        private set
    var wifiBars: Int = 0
        private set

    var btEnabled: Boolean = false
        private set
    var btConnected: Boolean = false
        private set

    var dndActive: Boolean = false
        private set
    var ringerMode: Int = AudioManager.RINGER_MODE_NORMAL
        private set
    var alarmSet: Boolean = false
        private set
    var nextAlarmTriggerMs: Long = 0L
        private set
    var btDevices: List<BtBatteryDevice> = emptyList()
        private set
    var vpnActive: Boolean = false
        private set
    var cameraInUse: Boolean = false
        private set
    var micInUse: Boolean = false
        private set

    var notificationCount: Int = 0
        private set

    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
    private val wifiManager = context.getSystemService(WifiManager::class.java)
    private val bluetoothAdapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter
    private val baseTelephony = context.getSystemService(TelephonyManager::class.java)
    private val cameraManager = context.getSystemService(CameraManager::class.java)
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val notificationManager = context.getSystemService(NotificationManager::class.java)
    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val btBatteryCache = ConcurrentHashMap<String, Int>()

    private var listener: (() -> Unit)? = null
    private var started = false

    private var sim1Telephony: TelephonyManager? = null
    private var sim2Telephony: TelephonyManager? = null
    private var boundSubId1: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    private var boundSubId2: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    private var sim1Callback: SimCallback? = null
    private var sim2Callback: SimCallback? = null
    private var activeSubCallback: ActiveSubCallback? = null

    private val unavailableCameras = HashSet<String>()

    private val cameraCallback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(cameraId: String) {
            if (unavailableCameras.remove(cameraId)) {
                val next = unavailableCameras.isNotEmpty()
                if (cameraInUse != next) {
                    cameraInUse = next
                    notifyListener()
                }
            }
        }

        override fun onCameraUnavailable(cameraId: String) {
            if (unavailableCameras.add(cameraId)) {
                if (!cameraInUse) {
                    cameraInUse = true
                    notifyListener()
                }
            }
        }
    }

    private val recordingCallback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
            val next = !configs.isNullOrEmpty()
            if (micInUse != next) {
                micInUse = next
                notifyListener()
            }
        }
    }

    private inner class ActiveSubCallback :
        TelephonyCallback(),
        TelephonyCallback.ActiveDataSubscriptionIdListener {
        override fun onActiveDataSubscriptionIdChanged(subId: Int) {
            if (subId != boundSubId1) {
                bindSimCallbacks()
                notifyListener()
            }
        }
    }

    private val wifiRequest = NetworkRequest.Builder()
        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        .build()

    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            wifiConnected = true
            connectivityManager?.getNetworkCapabilities(network)?.let { updateWifiCaps(it) }
            notifyListener()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            wifiConnected = true
            updateWifiCaps(networkCapabilities)
            notifyListener()
        }

        override fun onLost(network: Network) {
            wifiConnected = false
            wifiBars = 0
            notifyListener()
        }
    }

    private val vpnRequest = NetworkRequest.Builder()
        .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
        .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        .build()

    private val vpnCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (!vpnActive) {
                vpnActive = true
                notifyListener()
            }
        }

        override fun onLost(network: Network) {
            refreshVpnSnapshot()
            notifyListener()
        }
    }

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    readBatteryIntent(intent)
                    notifyListener()
                }

                WifiManager.WIFI_STATE_CHANGED_ACTION -> {
                    wifiEnabled = wifiManager?.isWifiEnabled == true
                    if (!wifiEnabled) {
                        wifiConnected = false
                        wifiBars = 0
                    }
                    notifyListener()
                }

                BluetoothAdapter.ACTION_STATE_CHANGED,
                BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothDevice.ACTION_ACL_CONNECTED,
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    refreshBluetooth()
                    notifyListener()
                }

                "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED" -> {
                    @Suppress("DEPRECATION")
                    val dev = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    val lvl = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1)
                    if (dev != null && dev.address != null) {
                        if (lvl in 0..100) btBatteryCache[dev.address] = lvl else btBatteryCache.remove(dev.address)
                    }
                    refreshBluetooth()
                    notifyListener()
                }

                SubscriptionManager.ACTION_DEFAULT_SUBSCRIPTION_CHANGED,
                TelephonyManager.ACTION_SUBSCRIPTION_CARRIER_IDENTITY_CHANGED -> {
                    bindSimCallbacks()
                    notifyListener()
                }

                NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                    refreshDnd()
                    notifyListener()
                }

                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    refreshRinger()
                    notifyListener()
                }

                AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED -> {
                    refreshAlarm()
                    notifyListener()
                }
            }
        }
    }

    private inner class SimCallback(private val slotTwo: Boolean) :
        TelephonyCallback(),
        TelephonyCallback.DisplayInfoListener,
        TelephonyCallback.SignalStrengthsListener {

        override fun onDisplayInfoChanged(displayInfo: TelephonyDisplayInfo) {
            val tm = if (slotTwo) sim2Telephony else sim1Telephony
            val dataOn = try {
                tm?.isDataEnabled ?: !slotTwo
            } catch (_: SecurityException) {
                !slotTwo
            }
            val label = if (dataOn) {
                StatusFormat.networkTypeLabel(displayInfo.networkType, displayInfo.overrideNetworkType)
            } else {
                ""
            }
            if (slotTwo) sim2NetworkLabel = label else simNetworkLabel = label
            notifyListener()
        }

        override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
            val bars = signalStrength.level.coerceIn(0, 4)
            if (slotTwo) {
                hasSim2Signal = true
                sim2SignalBars = bars
            } else {
                hasSimSignal = true
                simSignalBars = bars
            }
            notifyListener()
        }
    }

    fun hasBluetoothPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun start(onChanged: () -> Unit) {
        listener = onChanged
        if (started) {
            refreshSnapshot()
            return
        }
        started = true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
            addAction(SubscriptionManager.ACTION_DEFAULT_SUBSCRIPTION_CHANGED)
            addAction(TelephonyManager.ACTION_SUBSCRIPTION_CARRIER_IDENTITY_CHANGED)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
        }
        val stickyBattery = context.registerReceiver(stateReceiver, filter, Context.RECEIVER_EXPORTED)
        if (stickyBattery != null) readBatteryIntent(stickyBattery)

        try {
            connectivityManager?.registerNetworkCallback(wifiRequest, wifiCallback)
        } catch (_: Exception) {
        }
        try {
            connectivityManager?.registerNetworkCallback(vpnRequest, vpnCallback)
        } catch (_: Exception) {
        }

        try {
            cameraManager?.registerAvailabilityCallback(context.mainExecutor, cameraCallback)
        } catch (_: Exception) {
        }
        try {
            audioManager?.registerAudioRecordingCallback(recordingCallback, null)
        } catch (_: Exception) {
        }

        val activeSubCb = ActiveSubCallback()
        try {
            baseTelephony?.registerTelephonyCallback(context.mainExecutor, activeSubCb)
            activeSubCallback = activeSubCb
        } catch (_: Exception) {
        }
        bindSimCallbacks()

        PagerListener.statusCallback = {
            notificationCount = PagerListener.readNotificationCount(context)
            notifyListener()
        }

        refreshSnapshot()
    }

    fun stop() {
        if (!started) return
        started = false
        listener = null
        PagerListener.statusCallback = null
        try {
            context.unregisterReceiver(stateReceiver)
        } catch (_: Exception) {
        }
        try {
            connectivityManager?.unregisterNetworkCallback(wifiCallback)
        } catch (_: Exception) {
        }
        try {
            connectivityManager?.unregisterNetworkCallback(vpnCallback)
        } catch (_: Exception) {
        }
        try {
            cameraManager?.unregisterAvailabilityCallback(cameraCallback)
        } catch (_: Exception) {
        }
        unavailableCameras.clear()
        cameraInUse = false
        try {
            audioManager?.unregisterAudioRecordingCallback(recordingCallback)
        } catch (_: Exception) {
        }
        micInUse = false
        unbindTelephony()
    }

    fun refreshSnapshot() {
        refreshBatterySticky()
        wifiEnabled = wifiManager?.isWifiEnabled == true
        refreshWifiSnapshot()
        refreshVpnSnapshot()
        refreshBluetooth()
        refreshDnd()
        refreshRinger()
        refreshAlarm()
        try {
            micInUse = !audioManager?.activeRecordingConfigurations.isNullOrEmpty()
        } catch (_: Exception) {
        }
        notificationCount = PagerListener.readNotificationCount(context)
        if (started) {
            val sub1 = resolvePrimarySubId()
            if (sub1 != boundSubId1) {
                bindSimCallbacks()
            }
        }
        notifyListener()
    }

    fun refreshBatterySticky() {
        try {
            val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (sticky != null) readBatteryIntent(sticky)
        } catch (_: Exception) {
        }
    }

    private fun readBatteryIntent(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level >= 0 && scale > 0) {
            batteryPct = ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        }
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        batteryCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val parsedTemp = WeatherFormat.batteryTempFromTenths(tempTenths)
        if (!parsedTemp.isNaN()) {
            batteryTempC = parsedTemp
        }
        BatteryTracker.recordFromIntent(context, batteryPrefs, intent)
    }

    private fun refreshWifiSnapshot() {
        if (!wifiEnabled) {
            wifiConnected = false
            wifiBars = 0
            return
        }
        val cm = connectivityManager
        val active = cm?.activeNetwork
        val caps = if (active != null) cm.getNetworkCapabilities(active) else null
        if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            wifiConnected = true
            updateWifiCaps(caps)
        } else {
            wifiConnected = false
            wifiBars = 0
        }
    }

    private fun refreshVpnSnapshot() {
        val cm = connectivityManager
        val active = cm?.activeNetwork
        val caps = if (active != null) cm.getNetworkCapabilities(active) else null
        vpnActive = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    }

    private fun updateWifiCaps(caps: NetworkCapabilities) {
        val infoRssi = (caps.transportInfo as? WifiInfo)?.rssi ?: Int.MIN_VALUE
        val rssi = if (infoRssi != Int.MIN_VALUE && infoRssi > -127) {
            infoRssi
        } else {
            caps.signalStrength
        }
        wifiBars = if (rssi != Int.MIN_VALUE && rssi > -127) {
            val wm = wifiManager
            if (wm != null) {
                val maxLvl = wm.maxSignalLevel.coerceAtLeast(1)
                val lvl = wm.calculateSignalLevel(rssi).coerceIn(0, maxLvl)
                ((lvl * 4f) / maxLvl).roundToInt().coerceIn(0, 4)
            } else {
                StatusFormat.wifiBarsFromRssi(rssi)
            }
        } else {
            4
        }
    }

    private fun refreshBluetooth() {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            btEnabled = false
            btConnected = false
            btDevices = emptyList()
            return
        }
        btEnabled = try {
            adapter.isEnabled
        } catch (_: SecurityException) {
            false
        }
        if (!btEnabled || !hasBluetoothPermission()) {
            btConnected = false
            btDevices = emptyList()
            return
        }
        val profileConnected = try {
            val profiles = intArrayOf(
                BluetoothProfile.A2DP,
                BluetoothProfile.HEADSET,
                BluetoothProfile.LE_AUDIO,
                BluetoothProfile.HEARING_AID,
            )
            profiles.any { p ->
                adapter.getProfileConnectionState(p) == BluetoothProfile.STATE_CONNECTED
            }
        } catch (_: SecurityException) {
            false
        }

        val devicesOut = ArrayList<BtBatteryDevice>()
        val seenAddrs = HashSet<String>()
        val bonded = try {
            adapter.bondedDevices.orEmpty()
        } catch (_: SecurityException) {
            emptySet()
        }
        for (dev in bonded) {
            val connected = isBtDeviceConnected(dev)
            if (!connected) continue
            val addr = dev.address ?: continue
            if (!seenAddrs.add(addr)) continue
            val name = try {
                dev.name?.trim().orEmpty().ifEmpty { "Bluetooth Device" }
            } catch (_: SecurityException) {
                "Bluetooth Device"
            }
            val pct = readBtDeviceBattery(dev, addr)
            devicesOut.add(BtBatteryDevice(name, pct))
        }
        val btMgr = context.getSystemService(BluetoothManager::class.java)
        try {
            val gattConnected = btMgr?.getConnectedDevices(BluetoothProfile.GATT).orEmpty()
            for (dev in gattConnected) {
                val addr = dev.address ?: continue
                if (!seenAddrs.add(addr)) continue
                val name = dev.name?.trim().orEmpty().ifEmpty { "Bluetooth Device" }
                val pct = readBtDeviceBattery(dev, addr)
                devicesOut.add(BtBatteryDevice(name, pct))
            }
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
        devicesOut.sortByDescending { it.batteryPct >= 0 }
        btDevices = devicesOut
        btConnected = profileConnected || devicesOut.isNotEmpty()
    }

    private fun isBtDeviceConnected(device: BluetoothDevice): Boolean = try {
        val m = device.javaClass.getMethod("isConnected")
        (m.invoke(device) as? Boolean) == true
    } catch (_: Exception) {
        false
    }

    private fun readBtDeviceBattery(device: BluetoothDevice, addr: String): Int {
        val cached = btBatteryCache[addr]
        if (cached != null && cached in 0..100) return cached
        return try {
            val m = device.javaClass.getMethod("getBatteryLevel")
            val v = (m.invoke(device) as? Int) ?: -1
            if (v in 0..100) {
                btBatteryCache[addr] = v
                v
            } else {
                -1
            }
        } catch (_: Exception) {
            -1
        }
    }

    private fun refreshDnd() {
        val f = notificationManager?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        dndActive = f != NotificationManager.INTERRUPTION_FILTER_ALL &&
            f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    private fun refreshRinger() {
        ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
    }

    private fun refreshAlarm() {
        try {
            val info = alarmManager?.nextAlarmClock
            val pkg = info?.showIntent?.creatorPackage?.lowercase().orEmpty()
            val valid = info != null && ("clock" in pkg || "alarm" in pkg || "deskclock" in pkg)
            alarmSet = valid
            nextAlarmTriggerMs = if (valid) info.triggerTime else 0L
        } catch (_: Exception) {
            alarmSet = false
            nextAlarmTriggerMs = 0L
        }
    }

    private fun resolvePrimarySubId(): Int {
        val active = SubscriptionManager.getActiveDataSubscriptionId()
        if (SubscriptionManager.isValidSubscriptionId(active)) return active
        return SubscriptionManager.getDefaultDataSubscriptionId()
    }

    private fun resolveDistinctSubIds(): Pair<Int, Int> {
        val candidates = ArrayList<Int>(5)
        fun addIfValid(id: Int) {
            if (SubscriptionManager.isValidSubscriptionId(id) && id !in candidates) {
                candidates.add(id)
            }
        }
        addIfValid(SubscriptionManager.getActiveDataSubscriptionId())
        addIfValid(SubscriptionManager.getDefaultDataSubscriptionId())
        addIfValid(SubscriptionManager.getDefaultVoiceSubscriptionId())
        addIfValid(SubscriptionManager.getDefaultSmsSubscriptionId())

        // Also check slot 0 / slot 1 if system allows without READ_PHONE_STATE
        val modems = baseTelephony?.activeModemCount ?: 1
        if (modems > 1) {
            for (slot in 0 until modems.coerceAtMost(2)) {
                if (baseTelephony?.getSimState(slot) == TelephonyManager.SIM_STATE_READY) {
                    try {
                        addIfValid(SubscriptionManager.getSubscriptionId(slot))
                    } catch (_: SecurityException) {
                    }
                }
            }
        }

        val sub1 = candidates.getOrNull(0) ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
        val sub2 = candidates.getOrNull(1) ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
        return sub1 to sub2
    }

    private fun bindSimCallbacks() {
        unbindSimCallbacks()
        val base = baseTelephony ?: return
        val (sub1, sub2) = resolveDistinctSubIds()
        boundSubId1 = sub1
        boundSubId2 = sub2

        val tm1 = if (SubscriptionManager.isValidSubscriptionId(sub1)) base.createForSubscriptionId(sub1) else base
        if (tm1.simState != TelephonyManager.SIM_STATE_ABSENT) {
            val cb1 = SimCallback(slotTwo = false)
            try {
                tm1.registerTelephonyCallback(context.mainExecutor, cb1)
                sim1Telephony = tm1
                sim1Callback = cb1
                hasSimSignal = true
                tm1.signalStrength?.let { simSignalBars = it.level.coerceIn(0, 4) }
            } catch (_: Exception) {
                hasSimSignal = false
                simNetworkLabel = ""
            }
        } else {
            hasSimSignal = false
            simSignalBars = 0
            simNetworkLabel = ""
        }

        if (SubscriptionManager.isValidSubscriptionId(sub2)) {
            val tm2 = base.createForSubscriptionId(sub2)
            if (tm2.simState != TelephonyManager.SIM_STATE_ABSENT) {
                val cb2 = SimCallback(slotTwo = true)
                try {
                    tm2.registerTelephonyCallback(context.mainExecutor, cb2)
                    sim2Telephony = tm2
                    sim2Callback = cb2
                    hasSim2Signal = true
                    tm2.signalStrength?.let { sim2SignalBars = it.level.coerceIn(0, 4) }
                } catch (_: Exception) {
                    hasSim2Signal = false
                    sim2NetworkLabel = ""
                }
            }
        } else {
            hasSim2Signal = false
            sim2SignalBars = 0
            sim2NetworkLabel = ""
        }
    }

    private fun unbindTelephony() {
        val subCb = activeSubCallback
        activeSubCallback = null
        if (subCb != null) {
            try {
                baseTelephony?.unregisterTelephonyCallback(subCb)
            } catch (_: Exception) {
            }
        }
        unbindSimCallbacks()
    }

    private fun unbindSimCallbacks() {
        sim1Callback?.let { cb ->
            try {
                sim1Telephony?.unregisterTelephonyCallback(cb)
            } catch (_: Exception) {
            }
        }
        sim1Callback = null
        sim1Telephony = null

        sim2Callback?.let { cb ->
            try {
                sim2Telephony?.unregisterTelephonyCallback(cb)
            } catch (_: Exception) {
            }
        }
        sim2Callback = null
        sim2Telephony = null
    }

    private fun notifyListener() {
        listener?.invoke()
    }
}
