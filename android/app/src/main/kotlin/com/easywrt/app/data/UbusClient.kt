package com.easywrt.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class UbusClient(private val config: RouterConfig) {
    @Volatile
    var sessionId: String? = null
        private set

    @Volatile
    var activeHost: String = config.host
        private set

    val isRemote: Boolean
        get() = config.remoteHost.isNotBlank() &&
            activeHost.trim().equals(config.remoteHost.trim(), ignoreCase = true) &&
            !activeHost.trim().equals(config.host.trim(), ignoreCase = true)

    private val ratePrev = mutableMapOf<String, RatePrev>()
    private val livePrev = mutableMapOf<String, Pair<Long, Pair<Long, Long>>>()

    private data class RatePrev(val tMs: Long, val rx: Long, val tx: Long, val down: Double, val up: Double)

    private fun openConnection(urlStr: String, readTimeoutMs: Int = 8000, connectTimeoutMs: Int = 6000): HttpURLConnection {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        if (conn is HttpsURLConnection && config.trustSelfSigned) {
            val tm = arrayOf<TrustManager>(object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            })
            val sc = SSLContext.getInstance("TLS")
            sc.init(null, tm, SecureRandom())
            conn.sslSocketFactory = sc.socketFactory
            conn.setHostnameVerifier { _, _ -> true }
        }
        conn.connectTimeout = connectTimeoutMs
        conn.readTimeout = readTimeoutMs
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        return conn
    }

    private fun postJson(
        body: JSONObject,
        readTimeoutMs: Int = 8000,
        targetHost: String = activeHost,
        connectTimeoutMs: Int = 6000
    ): JSONObject {
        val conn = openConnection("${config.urlFor(targetHost)}/ubus", readTimeoutMs, connectTimeoutMs)
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(body.toString())
                it.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } } ?: ""
            if (text.isBlank()) throw IllegalStateException("HTTP $code from router")
            return JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun loginAtHost(targetHost: String, connectTimeoutMs: Int): String {
        val params = JSONArray()
            .put("00000000000000000000000000000000")
            .put("session")
            .put("login")
            .put(JSONObject().put("username", config.username).put("password", config.password))
        val req = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", 1)
            .put("method", "call")
            .put("params", params)
        val resp = postJson(req, readTimeoutMs = 8000, targetHost = targetHost, connectTimeoutMs = connectTimeoutMs)
        val result = resp.optJSONArray("result")
            ?: throw IllegalStateException(resp.optJSONObject("error")?.optString("message") ?: "Invalid ubus response")
        if (result.optInt(0, -1) != 0) throw IllegalStateException("Invalid username or password")
        val sid = result.optJSONObject(1)?.optString("ubus_rpc_session").orEmpty()
        if (sid.isBlank()) throw IllegalStateException("Empty session token")
        return sid
    }

    suspend fun login(): Result<String> = withContext(Dispatchers.IO) {
        val candidates = buildList {
            val primary = config.host.trim()
            val remote = config.remoteHost.trim()
            if (primary.isNotBlank()) add(primary)
            if (remote.isNotBlank() && !remote.equals(primary, ignoreCase = true)) add(remote)
        }
        var lastError: Throwable? = null
        for ((idx, candidate) in candidates.withIndex()) {
            val connectMs = if (candidates.size > 1 && idx == 0) 3500 else 6000
            try {
                val sid = loginAtHost(candidate, connectMs)
                activeHost = candidate
                sessionId = sid
                return@withContext Result.success(sid)
            } catch (e: Throwable) {
                lastError = e
                // Don't retry fallback if credentials are explicitly rejected.
                if (e.message == "Invalid username or password") {
                    return@withContext Result.failure(e)
                }
            }
        }
        Result.failure(lastError ?: IllegalStateException("Could not reach router"))
    }

    suspend fun call(
        obj: String,
        method: String,
        args: JSONObject = JSONObject(),
        readTimeoutMs: Int = 8000
    ): JSONObject? =
        withContext(Dispatchers.IO) {
            val sid = sessionId ?: login().getOrNull() ?: return@withContext null
            runCatching {
                val req = JSONObject()
                    .put("jsonrpc", "2.0")
                    .put("id", 1)
                    .put("method", "call")
                    .put("params", JSONArray().put(sid).put(obj).put(method).put(args))
                val resp = postJson(req, readTimeoutMs)
                val res = resp.optJSONArray("result") ?: return@runCatching null
                val status = res.optInt(0, -1)
                if (status == 6) {
                    // Permission denied / session expired: try one re-login
                    sessionId = null
                    return@runCatching null
                }
                if (status != 0) return@runCatching null
                // ubus calls like uci set/commit/delete and network reload return [0] with no payload object.
                res.optJSONObject(1) ?: JSONObject()
            }.getOrNull()
        }

    suspend fun fetchLiveSample(): Pair<Long, Map<String, Pair<Long, Long>>>? {
        val obj = call("cortex.live", "sample") ?: return null
        val t = obj.optLong("t", System.currentTimeMillis())
        val d = obj.optJSONObject("d") ?: return null
        val out = mutableMapOf<String, Pair<Long, Long>>()
        val keys = d.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val arr = d.optJSONArray(k) ?: continue
            if (arr.length() >= 2) {
                out[k] = arr.optLong(0) to arr.optLong(1)
            }
        }
        return t to out
    }

    suspend fun computeLiveRates(dev: String): ThroughputPoint? {
        val sample = fetchLiveSample() ?: return null
        val (t, map) = sample
        val cur = map[dev] ?: return null
        val prev = livePrev[dev]
        livePrev[dev] = t to cur
        if (prev == null || t <= prev.first || cur.first < prev.second.first || cur.second < prev.second.second) {
            return null
        }
        val dt = (t - prev.first) / 1000.0
        if (dt < 0.3) return null
        val rxRate = (cur.first - prev.second.first) * 8.0 / dt
        val txRate = (cur.second - prev.second.second) * 8.0 / dt
        return ThroughputPoint(System.currentTimeMillis(), rxRate, txRate)
    }

    suspend fun fetchLiveHistory(dev: String): List<ThroughputPoint> {
        val obj = call("cortex.live", "history", JSONObject().put("uplink", dev).put("source", dev))
            ?: return emptyList()
        val rows = obj.optJSONArray("rows") ?: return emptyList()
        val pts = mutableListOf<ThroughputPoint>()
        var prevT = -1L
        var prevRx = -1L
        var prevTx = -1L
        for (i in 0 until rows.length()) {
            val row = rows.optJSONArray(i) ?: continue
            val t = row.optLong(0, -1L)
            val pair = row.optJSONArray(1) ?: row.optJSONArray(2) ?: continue
            if (pair.length() < 2) continue
            val rx = pair.optLong(0)
            val tx = pair.optLong(1)
            if (prevT > 0 && t > prevT && rx >= prevRx && tx >= prevTx) {
                val dt = (t - prevT) / 1000.0
                if (dt > 0.2) {
                    pts.add(
                        ThroughputPoint(
                            timeMs = t,
                            downBps = (rx - prevRx) * 8.0 / dt,
                            upBps = (tx - prevTx) * 8.0 / dt
                        )
                    )
                }
            }
            prevT = t; prevRx = rx; prevTx = tx
        }
        return pts
    }

    suspend fun fetchRrdHistory(hostname: String, dev: String, range: String, cf: String = "AVERAGE"): List<ThroughputPoint> {
        val (span, res) = when (range) {
            "1h" -> "-1h" to "60"
            "1d" -> "-1d" to "300"
            "1w" -> "-1w" to "2100"
            "1m" -> "-30d" to "2100"
            else -> return fetchLiveHistory(dev)
        }
        val path = "/tmp/rrd/$hostname/interface-$dev/if_octets.rrd"
        val args = JSONObject()
            .put("command", "/usr/bin/rrdtool")
            .put("params", JSONArray().put("fetch").put(path).put(cf).put("-s").put(span).put("-r").put(res))
        val out = call("file", "exec", args)?.optString("stdout").orEmpty()
        if (out.isBlank()) return emptyList()
        val pts = mutableListOf<ThroughputPoint>()
        for (line in out.lineSequence()) {
            val trimmed = line.trim()
            val colon = trimmed.indexOf(':')
            if (colon <= 0) continue
            val ts = trimmed.substring(0, colon).toLongOrNull() ?: continue
            val vals = trimmed.substring(colon + 1).trim().split(Regex("\\s+"))
            if (vals.size < 2) continue
            val rx = vals[0].toDoubleOrNull() ?: continue
            val tx = vals[1].toDoubleOrNull() ?: continue
            if (!rx.isFinite() || !tx.isFinite()) continue
            pts.add(ThroughputPoint(ts * 1000L, rx * 8.0, tx * 8.0))
        }
        return pts
    }

    suspend fun fetchNlbwRates(): Map<String, Pair<Pair<Double, Double>, Pair<Long, Long>>> {
        val args = JSONObject()
            .put("command", "/usr/sbin/nlbw")
            .put("params", JSONArray().put("-c").put("json").put("-g").put("mac"))
        val stdout = call("file", "exec", args)?.optString("stdout").orEmpty()
        if (stdout.isBlank()) return emptyMap()
        return runCatching {
            val j = JSONObject(stdout)
            val cols = j.optJSONArray("columns") ?: return@runCatching emptyMap()
            val colIdx = mutableMapOf<String, Int>()
            for (i in 0 until cols.length()) colIdx[cols.optString(i)] = i
            val iMac = colIdx["mac"] ?: return@runCatching emptyMap()
            val iRx = colIdx["rx_bytes"] ?: return@runCatching emptyMap()
            val iTx = colIdx["tx_bytes"] ?: return@runCatching emptyMap()
            val data = j.optJSONArray("data") ?: return@runCatching emptyMap()
            val now = System.currentTimeMillis()
            val out = mutableMapOf<String, Pair<Pair<Double, Double>, Pair<Long, Long>>>()
            for (i in 0 until data.length()) {
                val r = data.optJSONArray(i) ?: continue
                val mac = r.optString(iMac).uppercase(Locale.US)
                if (mac.isBlank()) continue
                val rx = r.optLong(iRx)
                val tx = r.optLong(iTx)
                val prev = ratePrev[mac]
                // Continuous change-only delta: no spikes, no drop to 0 bps between flushes.
                val cur = when {
                    prev == null || rx < prev.rx || tx < prev.tx -> RatePrev(now, rx, tx, 0.0, 0.0)
                    rx != prev.rx || tx != prev.tx -> {
                        val dt = (now - prev.tMs) / 1000.0
                        if (dt >= 0.5) {
                            RatePrev(
                                now, rx, tx,
                                ((rx - prev.rx) * 8.0 / dt).coerceAtLeast(0.0),
                                ((tx - prev.tx) * 8.0 / dt).coerceAtLeast(0.0)
                            )
                        } else prev
                    }
                    (prev.down > 0.0 || prev.up > 0.0) && now - prev.tMs >= 65_000L ->
                        prev.copy(down = 0.0, up = 0.0)
                    else -> prev
                }
                ratePrev[mac] = cur
                out[mac] = (cur.down to cur.up) to (rx to tx)
            }
            out
        }.getOrDefault(emptyMap())
    }

    suspend fun fetchSnapshot(): DashboardSnapshot {
        val boardObj = call("system", "board")
        val infoObj = call("system", "info")
        val ifacesObj = call("network.interface", "dump")
        val wirelessObj = call("luci-rpc", "getWirelessDevices")
        val hintsObj = call("luci-rpc", "getHostHints")
        val leasesObj = call("luci-rpc", "getDHCPLeases")
        val portsObj = call("luci", "getBuiltinEthernetPorts")
        val devsObj = call("luci-rpc", "getNetworkDevices")
        val ispObj = call("cortex.isp", "status")
        val healthObj = call("cortex.health", "status")
        val adblockSt = call("luci.adblock-lean", "status")
        val adblockStats = call("luci.adblock-lean", "get_stats")
        val mwanObj = call("mwan3", "status")
        val sqmUci = call("uci", "get", JSONObject().put("config", "sqm"))
        val apsObj = call("easywrt.aps", "list")
        val nlbw = fetchNlbwRates()
        val liveSample = fetchLiveSample()

        val release = boardObj?.optJSONObject("release")
        val mem = infoObj?.optJSONObject("memory")
        val loadArr = infoObj?.optJSONArray("load")
        val board = BoardInfo(
            hostname = boardObj?.optString("hostname")?.ifBlank { "Router" } ?: "Router",
            model = boardObj?.optString("model").orEmpty(),
            release = release?.optString("description").orEmpty(),
            kernel = boardObj?.optString("kernel").orEmpty(),
            uptimeSec = infoObj?.optLong("uptime", 0L) ?: 0L,
            memTotal = mem?.optLong("total", 0L) ?: 0L,
            memFree = (mem?.optLong("available", -1L)?.takeIf { it >= 0 } ?: mem?.optLong("free", 0L)) ?: 0L,
            load1m = (loadArr?.optLong(0, 0L) ?: 0L) / 65536.0
        )

        val rootFs = infoObj?.optJSONObject("root")
        val tmpFs = infoObj?.optJSONObject("tmp")
        val rootTotal = rootFs?.optLong("total", 0L) ?: 0L
        val rootUsed = rootFs?.optLong("used", 0L) ?: 0L
        val tmpTotal = tmpFs?.optLong("total", 0L) ?: 0L
        val tmpUsed = tmpFs?.optLong("used", 0L) ?: 0L

        // Networks & WAN info
        var wan = WanInfo(
            ispName = ispObj?.optString("name").orEmpty(),
            asn = ispObj?.optString("asn").orEmpty()
        )
        val networksList = mutableListOf<NetworkIfaceInfo>()
        val ifaceArr = ifacesObj?.optJSONArray("interface")
        if (ifaceArr != null) {
            for (i in 0 until ifaceArr.length()) {
                val inf = ifaceArr.optJSONObject(i) ?: continue
                val name = inf.optString("interface")
                val ipv4Arr = inf.optJSONArray("ipv4-address")
                val ip = ipv4Arr?.optJSONObject(0)?.optString("address").orEmpty()
                val dev = inf.optString("l3_device").ifBlank { inf.optString("device") }
                val proto = inf.optString("proto").uppercase(Locale.US)
                val up = inf.optBoolean("up", false)
                val upSec = inf.optLong("uptime", 0L)
                if (name.isNotBlank() && name != "loopback") {
                    networksList.add(NetworkIfaceInfo(name, dev, proto, ip, up, upSec))
                }
                if (name == "wan" || name == "wwan") {
                    val routeArr = inf.optJSONArray("route")
                    var gw = ""
                    if (routeArr != null) {
                        for (j in 0 until routeArr.length()) {
                            val rt = routeArr.optJSONObject(j) ?: continue
                            if (rt.optString("target") == "0.0.0.0") {
                                gw = rt.optString("nexthop")
                                break
                            }
                        }
                    }
                    if (!wan.up || name == "wan") {
                        wan = wan.copy(
                            iface = name,
                            device = dev,
                            proto = proto,
                            ipv4 = ip,
                            gateway = gw,
                            up = up,
                            uptimeSec = upSec
                        )
                    }
                }
            }
        }

        // Wireless interfaces + associated clients
        val wifiList = mutableListOf<WifiIface>()
        val wifiClientMap = mutableMapOf<String, Triple<String, Int?, String>>()
        if (wirelessObj != null) {
            val rKeys = wirelessObj.keys()
            while (rKeys.hasNext()) {
                val rName = rKeys.next()
                val rObj = wirelessObj.optJSONObject(rName) ?: continue
                val rCfg = rObj.optJSONObject("config")
                val bandRaw = rCfg?.optString("band").orEmpty()
                val band = when (bandRaw) {
                    "2g" -> "2.4 GHz"
                    "5g" -> "5 GHz"
                    "6g" -> "6 GHz"
                    else -> bandRaw.uppercase(Locale.US)
                }
                val ch = rCfg?.optInt("channel", 0) ?: 0
                val ifArr = rObj.optJSONArray("interfaces") ?: continue
                for (j in 0 until ifArr.length()) {
                    val wi = ifArr.optJSONObject(j) ?: continue
                    val ifname = wi.optString("ifname")
                    val cfg = wi.optJSONObject("config")
                    val ssid = cfg?.optString("ssid").orEmpty()
                    val enc = cfg?.optString("encryption").orEmpty()
                    val key = cfg?.optString("key").orEmpty()
                    val mode = cfg?.optString("mode", "ap") ?: "ap"
                    val disabled = cfg?.optBoolean("disabled", false) ?: false
                    val up = ifname.isNotBlank() && !disabled
                    var cnt = 0
                    if (up) {
                        val assoc = call("iwinfo", "assoclist", JSONObject().put("device", ifname))
                        val res = assoc?.optJSONArray("results")
                        if (res != null) {
                            cnt = res.length()
                            for (k in 0 until res.length()) {
                                val sta = res.optJSONObject(k) ?: continue
                                val smac = sta.optString("mac").uppercase(Locale.US)
                                val sig = if (sta.has("signal")) sta.optInt("signal") else null
                                wifiClientMap[smac] = Triple(ssid, sig, band.ifBlank { "WiFi" })
                            }
                        }
                    }
                    wifiList.add(
                        WifiIface(
                            section = wi.optString("section"),
                            radio = rName,
                            ifname = ifname,
                            ssid = ssid,
                            band = band,
                            channel = ch,
                            mode = mode,
                            up = up,
                            disabled = disabled,
                            encryption = enc,
                            key = key,
                            clientsCount = cnt
                        )
                    )
                }
            }
        }

        // Ports
        val ports = mutableListOf<PortInfo>()
        val portArr = portsObj?.optJSONArray("result")
        if (portArr != null) {
            for (i in 0 until portArr.length()) {
                val p = portArr.optJSONObject(i) ?: continue
                val dev = p.optString("device")
                val dInfo = devsObj?.optJSONObject(dev)
                val link = dInfo?.optJSONObject("link")
                val stats = dInfo?.optJSONObject("stats")
                ports.add(
                    PortInfo(
                        device = dev,
                        label = p.optString("role").ifBlank { dev }.uppercase(Locale.US),
                        up = dInfo?.optBoolean("up", false) ?: false,
                        speedMbps = link?.optInt("speed", 0) ?: 0,
                        rxBytes = stats?.optLong("rx_bytes", 0L) ?: 0L,
                        txBytes = stats?.optLong("tx_bytes", 0L) ?: 0L
                    )
                )
            }
        }

        // DHCP leases list
        val leaseNames = mutableMapOf<String, Pair<String, String>>()
        val leaseList = mutableListOf<DhcpLeaseInfo>()
        val dhcpArr = leasesObj?.optJSONArray("dhcp_leases")
        if (dhcpArr != null) {
            for (i in 0 until dhcpArr.length()) {
                val l = dhcpArr.optJSONObject(i) ?: continue
                val mac = l.optString("macaddr").uppercase(Locale.US)
                val host = l.optString("hostname")
                val ip = l.optString("ipaddr")
                val exp = l.optLong("expires", 0L)
                if (mac.isNotBlank()) {
                    leaseNames[mac] = host to ip
                    leaseList.add(DhcpLeaseInfo(host.ifBlank { mac }, ip, mac, exp))
                }
            }
        }
        // Adopted AP MACs (primary, mesh_macs, and port MACs) should not appear as clients
        val apMacs = mutableSetOf<String>()
        val apsArr = apsObj?.optJSONArray("aps")
        if (apsArr != null) {
            for (i in 0 until apsArr.length()) {
                val ap = apsArr.optJSONObject(i) ?: continue
                ap.optString("mac").trim().uppercase(Locale.US).takeIf { it.isNotBlank() }?.let { apMacs.add(it) }
                val meshArr = ap.optJSONArray("mesh_macs")
                if (meshArr != null) {
                    for (j in 0 until meshArr.length()) {
                        meshArr.optString(j).trim().uppercase(Locale.US).takeIf { it.isNotBlank() }?.let { apMacs.add(it) }
                    }
                }
                val pArr = ap.optJSONArray("ports")
                if (pArr != null) {
                    for (j in 0 until pArr.length()) {
                        pArr.optJSONObject(j)?.optString("mac")?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotBlank() }?.let { apMacs.add(it) }
                    }
                }
            }
        }

        // Ignore shared wildcard ISP reverse-DNS PTR hints (same dotted FQDN across multiple MACs)
        val hintFqdns = mutableMapOf<String, MutableSet<String>>()
        if (hintsObj != null) {
            val fKeys = hintsObj.keys()
            while (fKeys.hasNext()) {
                val mac = fKeys.next().uppercase(Locale.US)
                val n = hintsObj.optJSONObject(mac)?.optString("name")?.trim()?.lowercase(Locale.US).orEmpty()
                if (n.indexOf('.') > 0) {
                    hintFqdns.getOrPut(n) { mutableSetOf() }.add(mac)
                }
            }
        }

        val clientsByMac = mutableMapOf<String, ClientInfo>()
        // Active bridge FDB entries so unplugged wired devices don't stay "online" from stale DHCP leases.
        val activeFdbMacs = mutableSetOf<String>()
        val fdbOut = execCommand("bridge", listOf("fdb", "show"), readTimeoutMs = 4000)
        if (fdbOut.isNotBlank()) {
            fdbOut.lineSequence().forEach { line ->
                val l = line.trim().lowercase(Locale.US)
                if (l.isNotBlank() && "permanent" !in l && "static" !in l && "self" !in l) {
                    val mac = l.substringBefore(' ').uppercase(Locale.US)
                    if (mac.length == 17 && mac.count { it == ':' } == 5 && mac != "00:00:00:00:00:00") {
                        activeFdbMacs.add(mac)
                    }
                }
            }
        }
        val fdbKnown = activeFdbMacs.isNotEmpty()
        if (hintsObj != null) {
            val hKeys = hintsObj.keys()
            while (hKeys.hasNext()) {
                val mac = hKeys.next().uppercase(Locale.US)
                if (mac in apMacs) continue
                val h = hintsObj.optJSONObject(mac) ?: continue
                val lease = leaseNames[mac]
                val ip = lease?.second?.ifBlank { null } ?: h.optJSONArray("ipaddrs")?.optString(0).orEmpty()
                val hintNameRaw = h.optString("name").trim()
                val isSharedPtr = hintNameRaw.indexOf('.') > 0 && (hintFqdns[hintNameRaw.lowercase(Locale.US)]?.size ?: 0) > 1
                val hintName = if (isSharedPtr) "" else hintNameRaw
                val rawName = lease?.first?.ifBlank { null } ?: hintName.ifBlank { ip.ifBlank { mac } }
                val wifi = wifiClientMap[mac]
                val rate = nlbw[mac]
                val isOnline = if (fdbKnown) (wifi != null || mac in activeFdbMacs) else (wifi != null || ip.isNotBlank())
                clientsByMac[mac] = ClientInfo(
                    mac = mac,
                    name = rawName,
                    ip = ip,
                    vendor = brandFromHost(rawName),
                    via = if (wifi != null) "${wifi.first} · ${wifi.third}" else "Wired",
                    wireless = wifi != null,
                    ssid = wifi?.first.orEmpty(),
                    signalDbm = wifi?.second,
                    online = isOnline,
                    downBps = rate?.first?.first ?: 0.0,
                    upBps = rate?.first?.second ?: 0.0,
                    rxBytes = rate?.second?.first ?: 0L,
                    txBytes = rate?.second?.second ?: 0L
                )
            }
        }
        // Ensure nlbw/wifi clients not in hints appear too
        for ((mac, wifi) in wifiClientMap) {
            if (mac in apMacs) continue
            if (!clientsByMac.containsKey(mac)) {
                val lease = leaseNames[mac]
                val rate = nlbw[mac]
                val name = lease?.first?.ifBlank { null } ?: lease?.second?.ifBlank { null } ?: mac
                clientsByMac[mac] = ClientInfo(
                    mac = mac, name = name, ip = lease?.second.orEmpty(), vendor = brandFromHost(name),
                    via = "${wifi.first} · ${wifi.third}", wireless = true, ssid = wifi.first,
                    signalDbm = wifi.second, online = true,
                    downBps = rate?.first?.first ?: 0.0, upBps = rate?.first?.second ?: 0.0,
                    rxBytes = rate?.second?.first ?: 0L, txBytes = rate?.second?.second ?: 0L
                )
            }
        }

        // adblock-lean-plus stats (matches dashw.js exactly)
        val abState = adblockSt?.optString("state").orEmpty()
        val abMode = adblockStats?.optString("mode").orEmpty()
        val abInstalled = if (adblockSt?.has("installed") == true) {
            adblockSt.optBoolean("installed", false)
        } else {
            adblockSt != null || adblockStats != null
        }
        val abHours = adblockStats?.optJSONArray("hours")
        var abQueries = 0L
        var abBlocked = 0L
        val qSeries = mutableListOf<Long>()
        val bSeries = mutableListOf<Long>()
        if (abHours != null) {
            val byHour = mutableMapOf<Long, Pair<Long, Long>>()
            for (i in 0 until abHours.length()) {
                val h = abHours.optJSONArray(i) ?: continue
                val ts = h.optLong(0, 0L)
                val q = h.optLong(1, 0L)
                val b = h.optLong(2, 0L)
                abQueries += q
                abBlocked += b
                byHour[ts] = q to b
            }
            val nowSec = adblockStats?.optLong("now", System.currentTimeMillis() / 1000L)
                ?: (System.currentTimeMillis() / 1000L)
            val h0 = (nowSec / 3600L) * 3600L
            for (t in (h0 - 23L * 3600L)..h0 step 3600L) {
                val pair = byHour[t]
                qSeries.add(pair?.first ?: 0L)
                bSeries.add(pair?.second ?: 0L)
            }
        }
        val abRunning = abState.equals("active", ignoreCase = true) ||
            abMode == "counts" || abMode == "log" ||
            (adblockSt?.optBoolean("running", false) == true)
        val adblock = AdblockStats(
            installed = abInstalled,
            running = abRunning,
            state = abState.ifBlank { if (abRunning) "active" else "stopped" },
            mode = abMode,
            totalQueries = abQueries,
            blockedQueries = abBlocked,
            blocklistEntries = adblockSt?.optLong("entries", 0L) ?: 0L,
            listsCount = adblockSt?.optJSONArray("lists")?.length() ?: 0,
            avgLatencyUs = adblockStats?.optLong("local_us", 0L) ?: 0L,
            qSeries = qSeries,
            bSeries = bSeries
        )

        // SQM
        var sqm = SqmInfo()
        val sqmValues = sqmUci?.optJSONObject("values")
        if (sqmValues != null) {
            val sKeys = sqmValues.keys()
            while (sKeys.hasNext()) {
                val k = sKeys.next()
                val s = sqmValues.optJSONObject(k) ?: continue
                if (s.optString(".type") == "queue") {
                    sqm = SqmInfo(
                        installed = true,
                        enabled = s.optString("enabled") == "1",
                        iface = s.optString("interface", "wan"),
                        downKbps = s.optString("download").toIntOrNull() ?: 0,
                        upKbps = s.optString("upload").toIntOrNull() ?: 0,
                        qdisc = s.optString("qdisc", "cake")
                    )
                    break
                }
            }
        }

        // mwan3 status (only populated if mwan3 is installed & active)
        val mwanList = mutableListOf<MwanIfaceInfo>()
        val mwanIfs = mwanObj?.optJSONObject("interfaces")
        if (mwanIfs != null) {
            val mKeys = mwanIfs.keys()
            while (mKeys.hasNext()) {
                val name = mKeys.next()
                val mo = mwanIfs.optJSONObject(name) ?: continue
                val status = mo.optString("status").ifBlank { if (mo.optBoolean("enabled", false)) "online" else "disabled" }
                val onlineSec = mo.optLong("online", 0L)
                val offlineSec = mo.optLong("offline", 0L)
                val trackArr = mo.optJSONArray("track_ip")
                var trackSummary = ""
                if (trackArr != null && trackArr.length() > 0) {
                    var okCount = 0
                    for (t in 0 until trackArr.length()) {
                        if (trackArr.optJSONObject(t)?.optString("status") == "online") okCount++
                    }
                    trackSummary = "$okCount/${trackArr.length()} up"
                }
                mwanList.add(
                    MwanIfaceInfo(
                        name = name,
                        status = status,
                        uptimeSec = if (status == "online") onlineSec else offlineSec,
                        onlineTracking = trackSummary,
                        score = mo.optInt("score", 0)
                    )
                )
            }
        }

        val liveDevs = liveSample?.second?.keys?.sorted().orEmpty()
        val sortedClients = clientsByMac.values.sortedWith(
            compareByDescending<ClientInfo> { it.online }
                .thenByDescending { it.totalBps }
                .thenBy { it.name.lowercase(Locale.US) }
        )

        val activityObj = call("easywrt.activity", "snapshot")
        val topApps = mutableListOf<Pair<String, Long>>()
        fun takeRows(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until minOf(arr.length(), 8)) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").ifBlank { o.optString("app") }
                val q = o.optLong("queries", 0L)
                if (name.isNotBlank() && q > 0L) topApps.add(name to q)
            }
        }
        takeRows(activityObj?.optJSONArray("apps"))
        if (topApps.isEmpty()) takeRows(activityObj?.optJSONArray("sites"))
        if (topApps.isEmpty()) takeRows(activityObj?.optJSONArray("domains"))

        // Top services (CPU & memory) via cortex.hw.processes
        val topServices = mutableListOf<ServiceUsage>()
        val hwProcsObj = call("cortex.hw", "processes")
        val procArr = hwProcsObj?.optJSONArray("processes")
            ?: hwProcsObj?.optJSONArray("items")
            ?: hwProcsObj?.optJSONArray("list")
        if (procArr != null) {
            for (i in 0 until procArr.length()) {
                val p = procArr.optJSONObject(i) ?: continue
                val name = p.optString("name").ifBlank { p.optString("service").ifBlank { p.optString("comm") } }
                if (name.isBlank()) continue
                val cpu = p.optDouble("cpu", p.optDouble("cpu_pct", 0.0)).coerceAtLeast(0.0)
                val rssBytes = when {
                    p.has("rss_bytes") -> p.optLong("rss_bytes", 0L)
                    p.has("mem_bytes") -> p.optLong("mem_bytes", 0L)
                    p.has("rss_kb") -> p.optLong("rss_kb", 0L) * 1024L
                    p.has("rss") -> p.optLong("rss", 0L) * 1024L
                    else -> 0L
                }
                topServices.add(ServiceUsage(name = name, cpuPct = cpu, memBytes = rssBytes))
            }
        }

        // USB devices (storage, speed, mountpoints, read/write I/O, power)
        val usbDevices = mutableListOf<UsbDeviceInfo>()
        val usbObj = call("easywrt.storage", "usbDevices")
        val usbArr = usbObj?.optJSONArray("devices")
        if (usbArr != null) {
            for (i in 0 until usbArr.length()) {
                val u = usbArr.optJSONObject(i) ?: continue
                val mArr = u.optJSONArray("mounts")
                val mounts = mutableListOf<UsbMountInfo>()
                if (mArr != null) {
                    for (j in 0 until mArr.length()) {
                        val m = mArr.optJSONObject(j) ?: continue
                        mounts.add(
                            UsbMountInfo(
                                device = m.optString("device"),
                                mountpoint = m.optString("mountpoint"),
                                fstype = m.optString("fstype"),
                                totalBytes = m.optLong("total_bytes", 0L),
                                usedBytes = m.optLong("used_bytes", 0L),
                                freeBytes = m.optLong("free_bytes", 0L),
                                usedPct = m.optInt("used_pct", 0)
                            )
                        )
                    }
                }
                usbDevices.add(
                    UsbDeviceInfo(
                        id = u.optString("id"),
                        name = u.optString("name").ifBlank { "USB Device" },
                        className = u.optString("class_name", "USB Device"),
                        speedMbps = u.optDouble("speed_mbps", 0.0),
                        speedLabel = u.optString("speed_label"),
                        maxPower = u.optString("max_power"),
                        block = u.optString("block"),
                        sizeBytes = u.optLong("size_bytes", 0L),
                        usedBytes = u.optLong("used_bytes", 0L),
                        freeBytes = u.optLong("free_bytes", 0L),
                        usedPct = u.optInt("used_pct", 0),
                        readBytes = u.optLong("read_bytes", 0L),
                        writtenBytes = u.optLong("written_bytes", 0L),
                        mounts = mounts
                    )
                )
            }
        }

        return DashboardSnapshot(
            board = board,
            wan = wan,
            wifiIfaces = wifiList,
            ports = ports,
            clients = sortedClients,
            adblock = adblock,
            sqm = sqm,
            networks = networksList,
            dhcpLeases = leaseList,
            mwanIfaces = mwanList.sortedBy { it.name },
            connections = healthObj?.optInt("connections", 0) ?: 0,
            conntrackLimit = healthObj?.optInt("limit", 16384)?.takeIf { it > 0 } ?: 16384,
            rootUsedPct = if (rootTotal > 0) ((rootUsed * 100) / rootTotal).toInt() else 0,
            tmpUsedPct = if (tmpTotal > 0) ((tmpUsed * 100) / tmpTotal).toInt() else 0,
            rootFreeBytes = (rootFs?.optLong("avail", rootFs.optLong("free", 0L)) ?: 0L) * 1024L,
            tmpFreeBytes = (tmpFs?.optLong("avail", tmpFs.optLong("free", 0L)) ?: 0L) * 1024L,
            liveDevices = liveDevs,
            topApps = topApps,
            topServices = topServices.sortedByDescending { it.memBytes }.take(8),
            usbDevices = usbDevices,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun fetchConntrack(): List<ConntrackFlow> {
        val res = call("luci", "getConntrackList")?.optJSONArray("result") ?: return emptyList()
        val list = mutableListOf<ConntrackFlow>()
        for (i in 0 until minOf(res.length(), 150)) {
            val c = res.optJSONObject(i) ?: continue
            list.add(
                ConntrackFlow(
                    src = c.optString("src"),
                    dst = c.optString("dst"),
                    proto = c.optString("layer4").uppercase(Locale.US),
                    bytes = c.optLong("bytes", 0L),
                    packets = c.optLong("packets", 0L)
                )
            )
        }
        return list.sortedByDescending { it.bytes }
    }

    suspend fun setWifiEnabled(section: String, enabled: Boolean): Boolean {
        val set = JSONObject()
            .put("config", "wireless")
            .put("section", section)
            .put("values", JSONObject().put("disabled", if (enabled) "0" else "1"))
        val ok = call("uci", "set", set) != null
        if (ok) {
            call("uci", "commit", JSONObject().put("config", "wireless"))
            call("network", "reload")
        }
        return ok
    }

    suspend fun setSqmEnabled(enabled: Boolean): Boolean {
        val sqmValues = call("uci", "get", JSONObject().put("config", "sqm"))?.optJSONObject("values")
            ?: return false
        val keys = sqmValues.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (sqmValues.optJSONObject(k)?.optString(".type") == "queue") {
                val set = JSONObject()
                    .put("config", "sqm")
                    .put("section", k)
                    .put("values", JSONObject().put("enabled", if (enabled) "1" else "0"))
                val ok = call("uci", "set", set) != null
                if (ok) call("uci", "commit", JSONObject().put("config", "sqm"))
                return ok
            }
        }
        return false
    }

    suspend fun scanWifi(ifname: String, radioFallback: String = ""): List<AirViewAp> {
        val candidates = listOf(ifname, radioFallback).filter { it.isNotBlank() }.distinct()
        for (dev in candidates) {
            val arr = call("iwinfo", "scan", JSONObject().put("device", dev), readTimeoutMs = 20000)
                ?.optJSONArray("results")
            if (arr != null && arr.length() > 0) {
                return parseScanJson(arr)
            }
        }
        // Fallback: run iwinfo <dev> scan via file.exec
        for (dev in candidates) {
            val out = execCommand("/usr/bin/iwinfo", listOf(dev, "scan"), readTimeoutMs = 20000)
            if (out.isNotBlank()) {
                val parsed = parseIwinfoText(out)
                if (parsed.isNotEmpty()) return parsed
            }
        }
        return emptyList()
    }

    private fun parseScanJson(arr: JSONArray): List<AirViewAp> {
        val out = mutableListOf<AirViewAp>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val ch = o.optInt("channel", 0)
            val band = when {
                ch in 1..14 -> "2.4 GHz"
                ch in 32..177 -> "5 GHz"
                ch > 177 -> "6 GHz"
                else -> ""
            }
            val encObj = o.optJSONObject("encryption")
            val enc = when {
                encObj == null -> "Open"
                encObj.optBoolean("enabled", false) -> {
                    val wpa = encObj.optJSONArray("wpa")
                    if (wpa != null && wpa.length() > 0) "WPA${wpa.optInt(wpa.length() - 1)}" else "Encrypted"
                }
                else -> "Open"
            }
            out.add(
                AirViewAp(
                    ssid = o.optString("ssid").ifBlank { "(Hidden)" },
                    bssid = o.optString("bssid").uppercase(Locale.US),
                    channel = ch,
                    band = band,
                    signalDbm = o.optInt("signal", -90),
                    encryption = enc,
                    mode = o.optString("mode")
                )
            )
        }
        return out.sortedByDescending { it.signalDbm }
    }

    private fun parseIwinfoText(text: String): List<AirViewAp> {
        val out = mutableListOf<AirViewAp>()
        val cells = text.split(Regex("(?=Cell\\s+\\d+\\s+-\\s+Address:)"))
        for (cell in cells) {
            val bssid = Regex("Address:\\s*([0-9A-Fa-f:]{17})").find(cell)?.groupValues?.get(1)?.uppercase(Locale.US) ?: continue
            val ssid = Regex("ESSID:\\s*\"([^\"]*)\"").find(cell)?.groupValues?.get(1).orEmpty().ifBlank { "(Hidden)" }
            val ch = Regex("Channel:\\s*(\\d+)").find(cell)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val sig = Regex("Signal:\\s*(-?\\d+)\\s*dBm").find(cell)?.groupValues?.get(1)?.toIntOrNull() ?: -90
            val enc = Regex("Encryption:\\s*([^\\n]+)").find(cell)?.groupValues?.get(1)?.trim().orEmpty().ifBlank { "Open" }
            val band = when {
                ch in 1..14 -> "2.4 GHz"
                ch in 32..177 -> "5 GHz"
                ch > 177 -> "6 GHz"
                else -> ""
            }
            out.add(AirViewAp(ssid, bssid, ch, band, sig, enc))
        }
        return out.sortedByDescending { it.signalDbm }
    }

    suspend fun execCommand(cmd: String, params: List<String> = emptyList(), readTimeoutMs: Int = 10000): String {
        val args = JSONObject()
            .put("command", cmd)
            .put("params", JSONArray(params))
        return call("file", "exec", args, readTimeoutMs = readTimeoutMs)?.optString("stdout").orEmpty()
    }

    suspend fun readFile(path: String): String {
        return call("file", "read", JSONObject().put("path", path))?.optString("data").orEmpty()
    }

    suspend fun updateWifiCredentials(section: String, ssid: String, key: String, channel: String): Boolean {
        val vals = JSONObject().put("ssid", ssid)
        if (key.isNotBlank()) vals.put("key", key)
        val ok = call("uci", "set", JSONObject().put("config", "wireless").put("section", section).put("values", vals)) != null
        if (ok) {
            call("uci", "commit", JSONObject().put("config", "wireless"))
            call("network", "reload")
        }
        return ok
    }

    suspend fun restartInterface(name: String): Boolean {
        val down = call("network.interface.$name", "down")
        val up = call("network.interface.$name", "up")
        return down != null || up != null
    }

    suspend fun fetchFirewallRules(): List<FirewallRuleInfo> {
        val values = call("uci", "get", JSONObject().put("config", "firewall"))?.optJSONObject("values")
            ?: return emptyList()
        val list = mutableListOf<FirewallRuleInfo>()
        val keys = values.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val o = values.optJSONObject(k) ?: continue
            val t = o.optString(".type")
            if (t == "rule" || t == "redirect") {
                list.add(
                    FirewallRuleInfo(
                        section = k,
                        name = o.optString("name").ifBlank { k },
                        src = o.optString("src").ifBlank { "*" },
                        dest = o.optString("dest").ifBlank { "*" },
                        target = o.optString("target").ifBlank { if (t == "redirect") "DNAT" else "ACCEPT" },
                        enabled = o.optString("enabled", "1") != "0"
                    )
                )
            }
        }
        return list
    }

    suspend fun toggleFirewallRule(section: String, enabled: Boolean): Boolean {
        val ok = call(
            "uci", "set",
            JSONObject().put("config", "firewall").put("section", section)
                .put("values", JSONObject().put("enabled", if (enabled) "1" else "0"))
        ) != null
        if (ok) call("uci", "commit", JSONObject().put("config", "firewall"))
        return ok
    }

    suspend fun setHostname(hostname: String): Boolean {
        val vals = call("uci", "get", JSONObject().put("config", "system"))?.optJSONObject("values") ?: return false
        val keys = vals.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (vals.optJSONObject(k)?.optString(".type") == "system") {
                val ok = call(
                    "uci", "set",
                    JSONObject().put("config", "system").put("section", k)
                        .put("values", JSONObject().put("hostname", hostname))
                ) != null
                if (ok) call("uci", "commit", JSONObject().put("config", "system"))
                return ok
            }
        }
        return false
    }

    suspend fun fetchInstalledPackages(): Pair<String, List<Pair<String, String>>> {
        // 1. Official OpenWrt LuCI helper (supports both APK and OPKG)
        val pmOut = execCommand("/usr/libexec/package-manager-call", listOf("list-installed"), readTimeoutMs = 15000)
        if (pmOut.isNotBlank()) {
            val list = parsePackageLines(pmOut)
            if (list.isNotEmpty()) return "package-manager" to list
        }
        // 2. Direct apk fallbacks
        for (args in listOf(listOf("list", "--installed"), listOf("list", "-I"), listOf("info"))) {
            val out = execCommand("/usr/bin/apk", args, readTimeoutMs = 15000)
            if (out.isNotBlank()) {
                val list = parsePackageLines(out)
                if (list.isNotEmpty()) return "apk" to list
            }
        }
        // 3. Direct opkg fallbacks
        for (bin in listOf("/bin/opkg", "/usr/bin/opkg")) {
            val out = execCommand(bin, listOf("list-installed"), readTimeoutMs = 15000)
            if (out.isNotBlank()) {
                val list = parsePackageLines(out)
                if (list.isNotEmpty()) return "opkg" to list
            }
        }
        // 4. Fallback: read apk/opkg database directly
        val apkDb = readFile("/lib/apk/db/installed")
        if (apkDb.isNotBlank()) {
            val pkgs = mutableListOf<Pair<String, String>>()
            var name = ""
            var ver = ""
            for (line in apkDb.lineSequence()) {
                when {
                    line.startsWith("P:") -> name = line.substring(2).trim()
                    line.startsWith("V:") -> ver = line.substring(2).trim()
                    line.isBlank() && name.isNotBlank() -> {
                        pkgs.add(name to ver)
                        name = ""; ver = ""
                    }
                }
            }
            if (name.isNotBlank()) pkgs.add(name to ver)
            if (pkgs.isNotEmpty()) return "apk" to pkgs.sortedBy { it.first.lowercase(Locale.US) }
        }
        return "" to emptyList()
    }

    private fun parsePackageLines(raw: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        for (line in raw.lineSequence()) {
            val t = line.trim()
            if (t.isBlank()) continue
            // opkg / package-manager-call: "name - version"
            if (t.contains(" - ")) {
                val parts = t.split(" - ", limit = 2)
                out.add(parts[0].trim() to parts.getOrElse(1) { "" }.trim())
            } else {
                // apk list --installed: "pkg-1.2.3-r1 aarch64 {origin} (license) [installed]"
                val first = t.substringBefore(' ').trim()
                val m = Regex("^(.+?)-([0-9][^- ]*(?:-r[0-9]+)?)$").find(first)
                if (m != null) out.add(m.groupValues[1] to m.groupValues[2])
                else out.add(first to "")
            }
        }
        return out.distinctBy { it.first }.sortedBy { it.first.lowercase(Locale.US) }
    }

    suspend fun fetchWireGuardStatus(): List<WgInterfaceStatus> {
        val raw = execCommand("/usr/bin/wg", listOf("show"))
        if (raw.isBlank()) return emptyList()
        val result = mutableListOf<WgInterfaceStatus>()
        var curName = ""
        var curPub = ""
        var curPort = ""
        var curPeers = mutableListOf<WireGuardPeer>()
        var pKey = ""; var pEnd = ""; var pAllowed = ""; var pHs = ""; var pTx = ""; var pKa = ""

        fun flushPeer() {
            if (pKey.isNotBlank()) {
                curPeers.add(WireGuardPeer(curName, pKey, pEnd, pAllowed, pHs, pTx, pKa))
            }
            pKey = ""; pEnd = ""; pAllowed = ""; pHs = ""; pTx = ""; pKa = ""
        }
        fun flushIface() {
            flushPeer()
            if (curName.isNotBlank()) {
                result.add(WgInterfaceStatus(curName, curPub, curPort, curPeers.toList()))
            }
            curName = ""; curPub = ""; curPort = ""; curPeers = mutableListOf()
        }

        for (line in raw.lineSequence()) {
            val t = line.trim()
            when {
                t.startsWith("interface:") -> { flushIface(); curName = t.substringAfter(':').trim() }
                t.startsWith("public key:") && pKey.isBlank() -> curPub = t.substringAfter(':').trim()
                t.startsWith("listening port:") -> curPort = t.substringAfter(':').trim()
                t.startsWith("peer:") -> { flushPeer(); pKey = t.substringAfter(':').trim() }
                t.startsWith("endpoint:") -> pEnd = t.substringAfter(':').trim()
                t.startsWith("allowed ips:") -> pAllowed = t.substringAfter(':').trim()
                t.startsWith("latest handshake:") -> pHs = t.substringAfter(':').trim()
                t.startsWith("transfer:") -> pTx = t.substringAfter(':').trim()
                t.startsWith("persistent keepalive:") -> pKa = t.substringAfter(':').trim()
            }
        }
        flushIface()
        return result
    }

    suspend fun fetchTailscaleDevices(): List<TailscaleDevice> {
        val raw = execCommand("/usr/sbin/tailscale", listOf("status"))
        if (raw.isBlank()) return emptyList()
        val out = mutableListOf<TailscaleDevice>()
        for (line in raw.lineSequence()) {
            val t = line.trim()
            if (t.isBlank() || t.startsWith("#")) continue
            val parts = t.split(Regex("\\s+"), limit = 5)
            if (parts.size < 4) continue
            val ip = parts[0]
            if (!ip.contains('.') && !ip.contains(':')) continue
            val name = parts[1]
            val owner = parts[2]
            val os = parts[3]
            val rest = parts.getOrElse(4) { "" }.trim()
            val online = rest.isBlank() || rest == "-" || rest.startsWith("active") || rest.startsWith("direct") || rest.startsWith("relay")
            out.add(TailscaleDevice(ip, name, owner, os, if (rest == "-" || rest.isBlank()) "Online" else rest, online))
        }
        return out
    }

    suspend fun fetchAvailablePackages(query: String = ""): List<Pair<String, String>> {
        val safeQ = query.trim().replace(Regex("[^a-zA-Z0-9._+-]"), "")
        val cmd = if (safeQ.isNotBlank()) {
            "(apk search -v '$safeQ' 2>/dev/null || apk list --available '*$safeQ*' 2>/dev/null || opkg list '*$safeQ*' 2>/dev/null) | head -n 200"
        } else {
            "(apk list --available 2>/dev/null || apk search -v 2>/dev/null || opkg list 2>/dev/null) | head -n 200"
        }
        val out = execCommand("/bin/sh", listOf("-c", cmd), readTimeoutMs = 20000)
        if (out.isNotBlank()) {
            return parsePackageLines(out)
        }
        return emptyList()
    }

    suspend fun fetchUpgradablePackages(): List<Pair<String, String>> {
        val pm = execCommand("/usr/libexec/package-manager-call", listOf("list-upgradable"), readTimeoutMs = 15000)
        if (pm.isNotBlank()) {
            val list = parsePackageLines(pm)
            if (list.isNotEmpty()) return list
        }
        val apk = execCommand("/usr/bin/apk", listOf("list", "-u"), readTimeoutMs = 15000)
        if (apk.isNotBlank()) {
            val list = parsePackageLines(apk)
            if (list.isNotEmpty()) return list
        }
        return parsePackageLines(execCommand("/bin/opkg", listOf("list-upgradable"), readTimeoutMs = 15000))
    }

    suspend fun upgradePackage(pkg: String): String {
        val apk = execCommand("/usr/bin/apk", listOf("upgrade", pkg), readTimeoutMs = 45000)
        if (apk.isNotBlank()) return apk
        return execCommand("/bin/opkg", listOf("upgrade", pkg), readTimeoutMs = 45000)
    }

    suspend fun updatePackageLists(): String {
        val out = execCommand("/bin/sh", listOf("-c", "apk update 2>&1 || opkg update 2>&1"), readTimeoutMs = 45000)
        return out.ifBlank { "No output from package manager." }
    }

    suspend fun writeFile(path: String, data: String): Boolean {
        return call("file", "write", JSONObject().put("path", path).put("data", data)) != null
    }

    suspend fun uciCommit(config: String): Boolean =
        call("uci", "commit", JSONObject().put("config", config)) != null

    suspend fun updateWifiFull(
        section: String,
        ssid: String,
        key: String,
        encryption: String,
        hidden: Boolean
    ): Boolean {
        val vals = JSONObject()
            .put("ssid", ssid)
            .put("hidden", if (hidden) "1" else "0")
        if (encryption.isNotBlank()) vals.put("encryption", encryption)
        if (key.isNotBlank()) vals.put("key", key)
        val ok = call("uci", "set", JSONObject().put("config", "wireless").put("section", section).put("values", vals)) != null
        if (ok) {
            uciCommit("wireless")
            call("network", "reload")
        }
        return ok
    }

    suspend fun updateInterfaceConfig(
        name: String,
        proto: String,
        ipaddr: String,
        netmask: String,
        gateway: String,
        dns: String
    ): Boolean {
        val vals = JSONObject().put("proto", proto.lowercase(Locale.US))
        if (proto.equals("static", ignoreCase = true)) {
            if (ipaddr.isNotBlank()) vals.put("ipaddr", ipaddr)
            if (netmask.isNotBlank()) vals.put("netmask", netmask)
            if (gateway.isNotBlank()) vals.put("gateway", gateway)
        }
        if (dns.isNotBlank()) {
            vals.put("dns", JSONArray(dns.split(Regex("[\\s,]+")).filter { it.isNotBlank() }))
        }
        val ok = call("uci", "set", JSONObject().put("config", "network").put("section", name).put("values", vals)) != null
        if (ok) {
            uciCommit("network")
            call("network", "reload")
        }
        return ok
    }

    suspend fun addStaticLease(hostname: String, mac: String, ip: String): Boolean {
        val vals = JSONObject()
            .put("name", hostname)
            .put("mac", mac)
            .put("ip", ip)
            .put("leasetime", "infinite")
        val ok = call(
            "uci", "add",
            JSONObject().put("config", "dhcp").put("type", "host").put("values", vals)
        ) != null
        if (ok) {
            uciCommit("dhcp")
            execCommand("/etc/init.d/dnsmasq", listOf("reload"))
        }
        return ok
    }

    suspend fun addPortForward(name: String, proto: String, extPort: String, destIp: String, destPort: String): Boolean {
        val vals = JSONObject()
            .put("name", name)
            .put("src", "wan")
            .put("dest", "lan")
            .put("proto", proto)
            .put("src_dport", extPort)
            .put("dest_ip", destIp)
            .put("dest_port", destPort)
            .put("target", "DNAT")
            .put("enabled", "1")
        val ok = call(
            "uci", "add",
            JSONObject().put("config", "firewall").put("type", "redirect").put("values", vals)
        ) != null
        if (ok) {
            uciCommit("firewall")
            execCommand("/etc/init.d/firewall", listOf("reload"))
        }
        return ok
    }

    suspend fun deleteFirewallRule(section: String): Boolean {
        val ok = call("uci", "delete", JSONObject().put("config", "firewall").put("section", section)) != null
        if (ok) {
            uciCommit("firewall")
            execCommand("/etc/init.d/firewall", listOf("reload"))
        }
        return ok
    }

    suspend fun serviceAction(service: String, action: String): String {
        return execCommand("/etc/init.d/$service", listOf(action), readTimeoutMs = 15000)
    }

    suspend fun saveCrontab(content: String): Boolean {
        val normalized = content.replace("\r\n", "\n").trimEnd() + "\n"
        val ok = writeFile("/etc/crontabs/root", normalized)
        if (ok) execCommand("/etc/init.d/cron", listOf("restart"))
        return ok
    }

    suspend fun installPackage(pkg: String): String {
        val pm = execCommand("/usr/libexec/package-manager-call", listOf("install", pkg), readTimeoutMs = 45000)
        if (pm.isNotBlank()) return pm
        val apk = execCommand("/usr/bin/apk", listOf("add", pkg), readTimeoutMs = 45000)
        if (apk.isNotBlank()) return apk
        return execCommand("/bin/opkg", listOf("install", pkg), readTimeoutMs = 45000)
    }

    suspend fun removePackage(pkg: String): String {
        val pm = execCommand("/usr/libexec/package-manager-call", listOf("remove", pkg), readTimeoutMs = 30000)
        if (pm.isNotBlank()) return pm
        val apk = execCommand("/usr/bin/apk", listOf("del", pkg), readTimeoutMs = 30000)
        if (apk.isNotBlank()) return apk
        return execCommand("/bin/opkg", listOf("remove", pkg), readTimeoutMs = 30000)
    }

    suspend fun updateSystemConfig(hostname: String, timezone: String): Boolean {
        val vals = call("uci", "get", JSONObject().put("config", "system"))?.optJSONObject("values") ?: return false
        val keys = vals.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (vals.optJSONObject(k)?.optString(".type") == "system") {
                val u = JSONObject()
                if (hostname.isNotBlank()) u.put("hostname", hostname)
                if (timezone.isNotBlank()) u.put("timezone", timezone)
                val ok = call("uci", "set", JSONObject().put("config", "system").put("section", k).put("values", u)) != null
                if (ok) uciCommit("system")
                return ok
            }
        }
        return false
    }

    suspend fun updateSqmConfig(enabled: Boolean, downKbps: Int, upKbps: Int): Boolean {
        val sqmValues = call("uci", "get", JSONObject().put("config", "sqm"))?.optJSONObject("values") ?: return false
        val keys = sqmValues.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (sqmValues.optJSONObject(k)?.optString(".type") == "queue") {
                val u = JSONObject()
                    .put("enabled", if (enabled) "1" else "0")
                    .put("download", downKbps.coerceAtLeast(0).toString())
                    .put("upload", upKbps.coerceAtLeast(0).toString())
                val ok = call("uci", "set", JSONObject().put("config", "sqm").put("section", k).put("values", u)) != null
                if (ok) {
                    uciCommit("sqm")
                    execCommand("/etc/init.d/sqm", listOf("restart"))
                }
                return ok
            }
        }
        return false
    }

    suspend fun disconnectWifiClient(mac: String, ifnames: List<String>): Boolean {
        var ok = false
        for (ifn in ifnames.filter { it.isNotBlank() }) {
            val res = call(
                "hostapd.$ifn",
                "del_client",
                JSONObject().put("addr", mac).put("reason", 5).put("deauth", true).put("ban_time", 5000)
            )
            if (res != null) ok = true
        }
        return ok
    }

    suspend fun runSpeedTest(): Result<SpeedTestResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cmd = "curl -o /dev/null -s -w '%{speed_download}' --max-time 12 'https://speed.cloudflare.com/__down?bytes=10000000' 2>/dev/null || echo 0"
            val out = execCommand("/bin/sh", listOf("-c", cmd), readTimeoutMs = 20000).trim()
            val bytesPerSec = out.toDoubleOrNull() ?: 0.0
            if (bytesPerSec <= 0.0) throw IllegalStateException("Router curl speed test failed or curl is missing.")
            val mbps = (bytesPerSec * 8.0) / 1_000_000.0
            SpeedTestResult(System.currentTimeMillis(), mbps, "Cloudflare")
        }
    }

    suspend fun createConfigBackupBase64(): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            execCommand("/sbin/sysupgrade", listOf("-b", "/tmp/easywrt-backup.tar.gz"), readTimeoutMs = 20000)
            val b64 = call("file", "read", JSONObject().put("path", "/tmp/easywrt-backup.tar.gz").put("base64", true), readTimeoutMs = 20000)
                ?.optString("data").orEmpty()
            execCommand("/bin/rm", listOf("-f", "/tmp/easywrt-backup.tar.gz"))
            if (b64.isBlank()) throw IllegalStateException("Could not read backup archive.")
            android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
        }
    }

    suspend fun wakeOnLan(mac: String): String {
        val out = execCommand("/usr/bin/etherwake", listOf("-b", mac))
        return out.ifBlank { "Magic packet sent to $mac" }
    }

    suspend fun blockClientMac(name: String, mac: String): Boolean {
        val vals = JSONObject()
            .put("name", "Block-${name.take(18)}")
            .put("src", "lan")
            .put("dest", "wan")
            .put("src_mac", mac)
            .put("target", "REJECT")
            .put("enabled", "1")
        val ok = call("uci", "add", JSONObject().put("config", "firewall").put("type", "rule").put("values", vals)) != null
        if (ok) {
            uciCommit("firewall")
            execCommand("/etc/init.d/firewall", listOf("reload"))
        }
        return ok
    }

    suspend fun applyWifiChannel(radio: String, channel: Int): Boolean {
        if (radio.isBlank() || channel <= 0) return false
        val ok = call(
            "uci", "set",
            JSONObject().put("config", "wireless").put("section", radio)
                .put("values", JSONObject().put("channel", channel.toString()))
        ) != null
        if (ok) {
            uciCommit("wireless")
            call("network", "reload")
        }
        return ok
    }

    suspend fun mwan3Action(iface: String, action: String): String {
        return execCommand("/sbin/mwan3", listOf(action, iface), readTimeoutMs = 15000)
            .ifBlank { "Executed mwan3 $action $iface" }
    }

    suspend fun runConsoleCommand(cmd: String): String {
        return execCommand("/bin/sh", listOf("-c", "$cmd 2>&1"), readTimeoutMs = 20000)
            .ifBlank { "(no output)" }
    }

    suspend fun fetchModemStatus(): String {
        val mm = execCommand("/bin/sh", listOf("-c", "mmcli -m 0 2>/dev/null || uqmi -d /dev/cdc-wdm0 --get-signal-info 2>/dev/null"), readTimeoutMs = 10000)
        return mm.ifBlank { "No cellular 4G/5G modem detected on this router." }
    }

    suspend fun generateQrText(payload: String): String {
        val safe = payload.replace("'", "'\\''")
        val qr = execCommand("/bin/sh", listOf("-c", "qrencode -t UTF8 '$safe' 2>/dev/null"), readTimeoutMs = 10000)
        return qr
    }

    suspend fun runAdblockAction(action: String): String {
        return execCommand("/etc/init.d/adblock-lean", listOf(action), readTimeoutMs = 15000)
    }

    suspend fun fetchAdblockDetails(): AdblockDetails {
        val st = call("luci.adblock-lean", "status")
        val stats = call("luci.adblock-lean", "get_stats")
        val lists = mutableListOf<AdblockListEntry>()
        val listsArr = st?.optJSONArray("lists")
        if (listsArr != null) {
            for (i in 0 until listsArr.length()) {
                val o = listsArr.optJSONObject(i) ?: continue
                lists.add(
                    AdblockListEntry(
                        name = o.optString("name").ifBlank { o.optString("url") },
                        url = o.optString("url"),
                        entries = o.optLong("entries", 0L),
                        unique = o.optLong("unique", -1L),
                        sizeBytes = o.optLong("bytes", o.optLong("size", 0L)),
                        ok = o.optBoolean("ok", true)
                    )
                )
            }
        }
        fun topPairs(arr: JSONArray?): List<Pair<String, Long>> {
            if (arr == null) return emptyList()
            val out = mutableListOf<Pair<String, Long>>()
            for (i in 0 until minOf(arr.length(), 15)) {
                val a = arr.optJSONArray(i)
                if (a != null && a.length() >= 2) {
                    out.add(a.optString(0) to a.optLong(1, 0L))
                } else {
                    val o = arr.optJSONObject(i) ?: continue
                    val k = o.optString("domain").ifBlank { o.optString("name").ifBlank { o.optString("client") } }
                    val v = o.optLong("count", o.optLong("hits", o.optLong("queries", 0L)))
                    if (k.isNotBlank()) out.add(k to v)
                }
            }
            return out
        }
        val cronOut = execCommand("/bin/sh", listOf("-c", "crontab -l 2>/dev/null | grep -i adblock-lean | head -n 1")).trim()
        val memOut = execCommand("/bin/sh", listOf("-c", "df -h /overlay 2>/dev/null | tail -n 1")).trim()
        val bootEnabled = execCommand("/etc/init.d/adblock-lean", listOf("enabled")).let { true }
        val bootCheck = call("file", "exec", JSONObject().put("command", "/etc/init.d/adblock-lean").put("params", JSONArray().put("enabled")))
        val enabledAtBoot = (bootCheck?.optInt("code", -1) == 0) && bootEnabled
        return AdblockDetails(
            version = st?.optString("version").orEmpty(),
            dnsmasqState = st?.optString("dnsmasq").orEmpty(),
            lastUpdate = st?.optString("last_update").orEmpty().ifBlank { st?.optString("updated").orEmpty() },
            schedule = cronOut,
            enabledAtBoot = enabledAtBoot,
            dohEnabled = st?.optBoolean("doh", false) == true,
            bypassBlocked = st?.optBoolean("block_bypass", false) == true,
            upstreamMs = stats?.optLong("upstream_ms", 0L) ?: 0L,
            flashLine = memOut,
            lists = lists,
            topBlocked = topPairs(stats?.optJSONArray("top_blocked")),
            topAllowed = topPairs(stats?.optJSONArray("top_allowed")),
            topClients = topPairs(stats?.optJSONArray("top_clients"))
        )
    }

    suspend fun fetchAdblockLog(): String {
        val rpc = call("luci.adblock-lean", "get_log")?.optString("log").orEmpty()
        if (rpc.isNotBlank()) return rpc
        return execCommand("/bin/sh", listOf("-c", "logread 2>/dev/null | grep -i adblock-lean | tail -n 120"))
            .ifBlank { "No adblock-lean log entries found." }
    }

    suspend fun checkAdblockDomain(domain: String): String {
        val clean = domain.trim().lowercase().removePrefix("http://").removePrefix("https://").substringBefore("/")
        if (clean.isBlank()) return "Enter a domain name."
        val rpc = call("luci.adblock-lean", "check", JSONObject().put("domain", clean))
        if (rpc != null) {
            val blocked = rpc.optBoolean("blocked", false)
            val list = rpc.optString("list")
            return if (blocked) "BLOCKED${if (list.isNotBlank()) " by $list" else ""}" else "Not blocked"
        }
        val safe = clean.replace(Regex("[^a-z0-9.-]"), "")
        val res = execCommand("/bin/sh", listOf("-c", "nslookup $safe 127.0.0.1 2>&1 | tail -n 6"))
        return when {
            res.contains("0.0.0.0") || res.contains("::") || res.contains("NXDOMAIN", ignoreCase = true) ->
                "BLOCKED (resolved to sinkhole/NXDOMAIN)\n$res"
            res.isNotBlank() -> "Allowed / resolved:\n$res"
            else -> "No response from router DNS."
        }
    }

    suspend fun fetchDataMap(): DataMapSnapshot {
        val raw = call("easywrt.map", "data") ?: return DataMapSnapshot()
        val source = raw.optString("source").ifBlank { "lookout" }
        val days = raw.optJSONObject("days")
        val now = raw.optJSONObject("now")
        val nowTop = mutableListOf<MapPlacement>()
        val topArr = now?.optJSONArray("top")
        if (topArr != null) {
            for (i in 0 until minOf(topArr.length(), 25)) {
                val o = topArr.optJSONObject(i) ?: continue
                val dm = o.optString("d")
                if (dm.isBlank()) continue
                nowTop.add(
                    MapPlacement(
                        domain = dm,
                        countryCode = o.optString("cc", "--"),
                        ms = if (o.has("ms") && !o.isNull("ms")) o.optDouble("ms") else null,
                        how = o.optString("h")
                    )
                )
            }
        }
        return DataMapSnapshot(
            source = source,
            daysJson = days?.toString().orEmpty(),
            nowJson = now?.toString().orEmpty(),
            placements = nowTop
        )
    }

    suspend fun reboot(): Boolean = call("system", "reboot") != null
}

data class MapPlacement(
    val domain: String,
    val countryCode: String,
    val ms: Double? = null,
    val how: String = ""
)

data class DataMapSnapshot(
    val source: String = "",
    val daysJson: String = "",
    val nowJson: String = "",
    val placements: List<MapPlacement> = emptyList()
)

data class AdblockListEntry(
    val name: String,
    val url: String = "",
    val entries: Long = 0L,
    val unique: Long = -1L,
    val sizeBytes: Long = 0L,
    val ok: Boolean = true
)

data class AdblockDetails(
    val version: String = "",
    val dnsmasqState: String = "",
    val lastUpdate: String = "",
    val schedule: String = "",
    val enabledAtBoot: Boolean = true,
    val dohEnabled: Boolean = false,
    val bypassBlocked: Boolean = false,
    val upstreamMs: Long = 0L,
    val flashLine: String = "",
    val lists: List<AdblockListEntry> = emptyList(),
    val topBlocked: List<Pair<String, Long>> = emptyList(),
    val topAllowed: List<Pair<String, Long>> = emptyList(),
    val topClients: List<Pair<String, Long>> = emptyList()
)
