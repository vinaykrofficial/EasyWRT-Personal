package com.easywrt.app.data

data class RouterConfig(
    val id: String = "default",
    val profileName: String = "Home Router",
    val host: String = "192.168.1.1",
    val remoteHost: String = "",
    val username: String = "root",
    val password: String = "",
    val useHttps: Boolean = false,
    val trustSelfSigned: Boolean = true
) {
    fun urlFor(targetHost: String): String {
        val clean = targetHost.trim().removeSuffix("/")
            .removePrefix("http://").removePrefix("https://")
        val scheme = if (useHttps) "https" else "http"
        return "$scheme://$clean"
    }

    val baseUrl: String
        get() = urlFor(host)
}

data class BoardInfo(
    val hostname: String = "Router",
    val model: String = "",
    val release: String = "",
    val kernel: String = "",
    val uptimeSec: Long = 0,
    val memTotal: Long = 0,
    val memFree: Long = 0,
    val load1m: Double = 0.0
)

data class WanInfo(
    val iface: String = "wan",
    val device: String = "",
    val proto: String = "",
    val ipv4: String = "",
    val gateway: String = "",
    val up: Boolean = false,
    val uptimeSec: Long = 0,
    val ispName: String = "",
    val asn: String = ""
)

data class WifiIface(
    val section: String = "",
    val radio: String = "",
    val ifname: String = "",
    val ssid: String = "",
    val band: String = "",
    val channel: Int = 0,
    val mode: String = "ap",
    val up: Boolean = false,
    val disabled: Boolean = false,
    val encryption: String = "",
    val key: String = "",
    val clientsCount: Int = 0
)

data class PortInfo(
    val device: String = "",
    val label: String = "",
    val up: Boolean = false,
    val speedMbps: Int = 0,
    val rxBytes: Long = 0,
    val txBytes: Long = 0
)

data class ClientInfo(
    val mac: String,
    val name: String,
    val ip: String = "",
    val vendor: String = "",
    val via: String = "Wired",
    val wireless: Boolean = false,
    val ssid: String = "",
    val signalDbm: Int? = null,
    val online: Boolean = true,
    val downBps: Double = 0.0,
    val upBps: Double = 0.0,
    val rxBytes: Long = 0,
    val txBytes: Long = 0
) {
    val totalBps: Double get() = downBps + upBps
}

data class AdblockStats(
    val installed: Boolean = false,
    val running: Boolean = false,
    val state: String = "",
    val mode: String = "",
    val totalQueries: Long = 0,
    val blockedQueries: Long = 0,
    val blocklistEntries: Long = 0,
    val listsCount: Int = 0,
    val avgLatencyUs: Long = 0,
    val qSeries: List<Long> = emptyList(),
    val bSeries: List<Long> = emptyList()
) {
    val blockedPct: Int
        get() = if (totalQueries > 0) ((blockedQueries * 100) / totalQueries).toInt() else 0
}

data class AirViewAp(
    val ssid: String,
    val bssid: String,
    val channel: Int,
    val band: String,
    val signalDbm: Int,
    val encryption: String,
    val mode: String = ""
)

data class NetworkIfaceInfo(
    val name: String,
    val device: String,
    val proto: String,
    val ipv4: String,
    val up: Boolean,
    val uptimeSec: Long
)

data class DhcpLeaseInfo(
    val hostname: String,
    val ip: String,
    val mac: String,
    val expiresSec: Long
)

data class ThroughputPoint(
    val timeMs: Long,
    val downBps: Double,
    val upBps: Double
)

data class ConntrackFlow(
    val src: String,
    val dst: String,
    val proto: String,
    val bytes: Long,
    val packets: Long
)

data class SqmInfo(
    val installed: Boolean = false,
    val enabled: Boolean = false,
    val iface: String = "wan",
    val downKbps: Int = 0,
    val upKbps: Int = 0,
    val qdisc: String = "cake"
)

data class MwanIfaceInfo(
    val name: String,
    val status: String,
    val uptimeSec: Long = 0,
    val onlineTracking: String = "",
    val score: Int = 0
)

data class FirewallRuleInfo(
    val section: String,
    val name: String,
    val src: String,
    val dest: String,
    val target: String,
    val enabled: Boolean
)

data class TailscaleDevice(
    val ip: String,
    val name: String,
    val owner: String,
    val os: String,
    val status: String,
    val online: Boolean
)

data class WgInterfaceStatus(
    val name: String,
    val publicKey: String,
    val listenPort: String,
    val peers: List<WireGuardPeer>
)

data class WireGuardPeer(
    val iface: String,
    val publicKey: String,
    val endpoint: String,
    val allowedIps: String,
    val lastHandshake: String,
    val transferText: String,
    val keepalive: String,
    val rxBytes: Long = 0,
    val txBytes: Long = 0
)

data class SpeedTestResult(
    val timeMs: Long,
    val downMbps: Double,
    val server: String
)

data class ServiceUsage(
    val name: String,
    val cpuPct: Double = 0.0,
    val memBytes: Long = 0L
)

data class UsbMountInfo(
    val device: String,
    val mountpoint: String,
    val fstype: String,
    val totalBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val freeBytes: Long = 0L,
    val usedPct: Int = 0
)

data class UsbDeviceInfo(
    val id: String,
    val name: String,
    val className: String = "USB Device",
    val speedMbps: Double = 0.0,
    val speedLabel: String = "",
    val maxPower: String = "",
    val block: String = "",
    val sizeBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val freeBytes: Long = 0L,
    val usedPct: Int = 0,
    val readBytes: Long = 0L,
    val writtenBytes: Long = 0L,
    val mounts: List<UsbMountInfo> = emptyList()
)

data class DashboardSnapshot(
    val board: BoardInfo = BoardInfo(),
    val wan: WanInfo = WanInfo(),
    val wifiIfaces: List<WifiIface> = emptyList(),
    val ports: List<PortInfo> = emptyList(),
    val clients: List<ClientInfo> = emptyList(),
    val adblock: AdblockStats = AdblockStats(),
    val sqm: SqmInfo = SqmInfo(),
    val networks: List<NetworkIfaceInfo> = emptyList(),
    val dhcpLeases: List<DhcpLeaseInfo> = emptyList(),
    val mwanIfaces: List<MwanIfaceInfo> = emptyList(),
    val connections: Int = 0,
    val conntrackLimit: Int = 16384,
    val rootUsedPct: Int = 0,
    val tmpUsedPct: Int = 0,
    val rootFreeBytes: Long = 0,
    val tmpFreeBytes: Long = 0,
    val liveDevices: List<String> = emptyList(),
    val topApps: List<Pair<String, Long>> = emptyList(),
    val topServices: List<ServiceUsage> = emptyList(),
    val usbDevices: List<UsbDeviceInfo> = emptyList(),
    val updatedAtMs: Long = 0
)
