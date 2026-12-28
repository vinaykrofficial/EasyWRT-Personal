import Foundation

private final class SelfSignedDelegate: NSObject, URLSessionDelegate {
    let trust: Bool
    init(trust: Bool) { self.trust = trust }
    func urlSession(_ session: URLSession, didReceive challenge: URLAuthenticationChallenge,
                    completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void) {
        if trust,
           challenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust,
           let serverTrust = challenge.protectionSpace.serverTrust {
            completionHandler(.useCredential, URLCredential(trust: serverTrust))
        } else {
            completionHandler(.performDefaultHandling, nil)
        }
    }
}

actor UbusClient {
    let config: RouterConfig
    private(set) var sessionId: String?
    private(set) var activeHost: String
    private let session: URLSession
    private var prevWan: (time: Date, rx: Int64, tx: Int64)?

    var isRemote: Bool {
        let r = config.remoteHost.trimmingCharacters(in: .whitespacesAndNewlines)
        return !r.isEmpty && activeHost.caseInsensitiveCompare(r) == .orderedSame &&
            activeHost.caseInsensitiveCompare(config.host.trimmingCharacters(in: .whitespacesAndNewlines)) != .orderedSame
    }

    init(config: RouterConfig) {
        self.config = config
        self.activeHost = config.host
        let delegate = SelfSignedDelegate(trust: config.trustSelfSigned)
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForRequest = 8
        cfg.timeoutIntervalForResource = 12
        self.session = URLSession(configuration: cfg, delegate: delegate, delegateQueue: nil)
    }

    private func post(_ body: [String: Any], host: String, timeout: TimeInterval = 8) async throws -> [String: Any] {
        guard let url = config.url(for: host) else { throw URLError(.badURL) }
        var req = URLRequest(url: url, timeoutInterval: timeout)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.httpBody = try JSONSerialization.data(withJSONObject: body)
        let (data, _) = try await session.data(for: req)
        guard let json = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw URLError(.cannotParseResponse)
        }
        return json
    }

    func login() async throws -> String {
        var candidates: [String] = []
        let primary = config.host.trimmingCharacters(in: .whitespacesAndNewlines)
        let remote = config.remoteHost.trimmingCharacters(in: .whitespacesAndNewlines)
        if !primary.isEmpty { candidates.append(primary) }
        if !remote.isEmpty && remote.caseInsensitiveCompare(primary) != .orderedSame {
            candidates.append(remote)
        }
        var lastError: Error = URLError(.cannotConnectToHost)
        for (idx, host) in candidates.enumerated() {
            let timeout: TimeInterval = (candidates.count > 1 && idx == 0) ? 3.5 : 8.0
            let body: [String: Any] = [
                "jsonrpc": "2.0",
                "id": 1,
                "method": "call",
                "params": [
                    "00000000000000000000000000000000",
                    "session", "login",
                    ["username": config.username, "password": config.password]
                ]
            ]
            do {
                let resp = try await post(body, host: host, timeout: timeout)
                guard let result = resp["result"] as? [Any], let code = result.first as? Int else {
                    throw NSError(domain: "EasyWRT", code: -1, userInfo: [NSLocalizedDescriptionKey: "Invalid ubus response"])
                }
                if code != 0 {
                    throw NSError(domain: "EasyWRT", code: code, userInfo: [NSLocalizedDescriptionKey: "Invalid username or password"])
                }
                guard let payload = result.dropFirst().first as? [String: Any],
                      let sid = payload["ubus_rpc_session"] as? String, !sid.isEmpty else {
                    throw NSError(domain: "EasyWRT", code: -2, userInfo: [NSLocalizedDescriptionKey: "Empty session token"])
                }
                self.activeHost = host
                self.sessionId = sid
                return sid
            } catch {
                lastError = error
                if (error as NSError).localizedDescription == "Invalid username or password" { throw error }
            }
        }
        throw lastError
    }

    func call(_ obj: String, _ method: String, _ args: [String: Any] = [:], timeout: TimeInterval = 8) async -> [String: Any]? {
        let sid: String
        if let existing = sessionId {
            sid = existing
        } else if let logged = try? await login() {
            sid = logged
        } else {
            return nil
        }
        let body: [String: Any] = [
            "jsonrpc": "2.0", "id": 1, "method": "call",
            "params": [sid, obj, method, args]
        ]
        guard let resp = try? await post(body, host: activeHost, timeout: timeout),
              let result = resp["result"] as? [Any],
              (result.first as? Int) == 0 else {
            return nil
        }
        return (result.dropFirst().first as? [String: Any]) ?? [:]
    }

    func execCommand(_ command: String, _ params: [String] = []) async -> String {
        guard let res = await call("file", "exec", ["command": command, "params": params], timeout: 15) else {
            return ""
        }
        return (res["stdout"] as? String) ?? ""
    }

    func fetchSnapshot() async -> DashboardSnapshot {
        async let boardObj = call("system", "board")
        async let infoObj = call("system", "info")
        async let ifaceObj = call("network.interface", "dump")
        async let portsObj = call("luci", "getBuiltinEthernetPorts")
        async let devsObj = call("luci-rpc", "getNetworkDevices")
        async let hintsObj = call("luci-rpc", "getHostHints")
        async let wifiObj = call("network.wireless", "status")
        async let ispObj = call("cortex.isp", "status")
        async let abObj = call("luci.adblock-lean", "status")
        async let abStats = call("luci.adblock-lean", "get_stats")
        async let actObj = call("easywrt.activity", "snapshot")
        async let sqmObj = call("uci", "get", ["config": "sqm"])

        var snap = DashboardSnapshot(updatedAt: Date(), isRemote: isRemote)

        if let b = await boardObj {
            snap.board.hostname = (b["hostname"] as? String) ?? "Router"
            snap.board.model = (b["model"] as? String) ?? ""
            snap.board.kernel = (b["kernel"] as? String) ?? ""
            snap.board.release = ((b["release"] as? [String: Any])?["description"] as? String) ?? ""
        }
        if let i = await infoObj {
            snap.board.uptimeSec = (i["uptime"] as? NSNumber)?.int64Value ?? 0
            if let mem = i["memory"] as? [String: Any] {
                snap.board.memTotal = (mem["total"] as? NSNumber)?.int64Value ?? 0
                snap.board.memFree = (mem["available"] as? NSNumber)?.int64Value
                    ?? (mem["free"] as? NSNumber)?.int64Value ?? 0
            }
            if let root = i["root"] as? [String: Any] {
                snap.board.rootTotal = (root["total"] as? NSNumber)?.int64Value ?? 0
                snap.board.rootFree = (root["free"] as? NSNumber)?.int64Value ?? 0
            }
            if let load = i["load"] as? [NSNumber], let l1 = load.first {
                snap.board.load1m = l1.doubleValue / 65536.0
            }
        }
        if let dump = await ifaceObj, let list = dump["interface"] as? [[String: Any]] {
            snap.interfaces = list.map { it in
                let addrs = it["ipv4-address"] as? [[String: Any]]
                let ip = (addrs?.first?["address"] as? String) ?? ""
                return NetInterfaceInfo(
                    name: (it["interface"] as? String) ?? "",
                    device: (it["l3_device"] as? String) ?? (it["device"] as? String) ?? "",
                    proto: (it["proto"] as? String) ?? "",
                    ipv4: ip,
                    up: (it["up"] as? Bool) ?? false,
                    uptimeSec: (it["uptime"] as? NSNumber)?.int64Value ?? 0
                )
            }
            if let wan = list.first(where: { ($0["interface"] as? String)?.hasPrefix("wan") == true }) {
                snap.wan.iface = (wan["interface"] as? String) ?? "wan"
                snap.wan.device = (wan["device"] as? String) ?? (wan["l3_device"] as? String) ?? "wan"
                snap.wan.proto = (wan["proto"] as? String) ?? ""
                snap.wan.up = (wan["up"] as? Bool) ?? false
                snap.wan.uptimeSec = (wan["uptime"] as? NSNumber)?.int64Value ?? 0
                if let addrs = wan["ipv4-address"] as? [[String: Any]], let a = addrs.first {
                    snap.wan.ipv4 = (a["address"] as? String) ?? ""
                }
            }
        }
        if let isp = await ispObj {
            snap.wan.ispName = (isp["isp"] as? String) ?? (isp["org"] as? String) ?? ""
            snap.wan.pingMs = (isp["ping_ms"] as? NSNumber)?.doubleValue ?? 0
        }

        // Ports
        let devs = await devsObj ?? [:]
        if let arr = (await portsObj)?["result"] as? [[String: Any]] {
            snap.ports = arr.map { p in
                let dev = (p["device"] as? String) ?? ""
                let info = devs[dev] as? [String: Any]
                let link = info?["link"] as? [String: Any]
                let stats = info?["stats"] as? [String: Any]
                return PortInfo(
                    device: dev,
                    label: ((p["role"] as? String) ?? dev).uppercased(),
                    up: (info?["up"] as? Bool) ?? false,
                    speedMbps: (link?["speed"] as? NSNumber)?.intValue ?? 0,
                    rxBytes: (stats?["rx_bytes"] as? NSNumber)?.int64Value ?? 0,
                    txBytes: (stats?["tx_bytes"] as? NSNumber)?.int64Value ?? 0
                )
            }
        }

        // WAN live rate delta
        if let wanPort = snap.ports.first(where: { $0.device.lowercased().hasPrefix("wan") || $0.label == "WAN" }) {
            let now = Date()
            if let prev = prevWan {
                let dt = now.timeIntervalSince(prev.time)
                if dt >= 0.5 && wanPort.rxBytes >= prev.rx && wanPort.txBytes >= prev.tx {
                    snap.downBps = Double(wanPort.rxBytes - prev.rx) * 8.0 / dt
                    snap.upBps = Double(wanPort.txBytes - prev.tx) * 8.0 / dt
                }
            }
            prevWan = (now, wanPort.rxBytes, wanPort.txBytes)
        }

        // WiFi interfaces + wireless client signal map
        var wifiClients: [String: (ssid: String, signal: Int)] = [:]
        if let w = await wifiObj {
            var ifaces: [WifiIface] = []
            for (radio, raw) in w {
                guard let rObj = raw as? [String: Any],
                      let rCfg = rObj["config"] as? [String: Any],
                      let list = rObj["interfaces"] as? [[String: Any]] else { continue }
                let band = (rCfg["band"] as? String) ?? ""
                let ch = Int((rCfg["channel"] as? String) ?? "") ?? 0
                for item in list {
                    let cfg = item["config"] as? [String: Any] ?? [:]
                    let ifname = (item["ifname"] as? String) ?? ""
                    let ssid = (cfg["ssid"] as? String) ?? ""
                    var count = 0
                    if !ifname.isEmpty,
                       let assoc = await call("iwinfo", "assoclist", ["device": ifname]),
                       let results = assoc["results"] as? [[String: Any]] {
                        count = results.count
                        for r in results {
                            if let mac = (r["mac"] as? String)?.uppercased() {
                                let sig = (r["signal"] as? NSNumber)?.intValue ?? 0
                                wifiClients[mac] = (ssid, sig)
                            }
                        }
                    }
                    ifaces.append(WifiIface(
                        section: (item["section"] as? String) ?? "",
                        radio: radio,
                        ifname: ifname,
                        ssid: ssid,
                        band: band,
                        channel: ch,
                        up: (rObj["up"] as? Bool) ?? false,
                        disabled: (cfg["disabled"] as? Bool) ?? false,
                        encryption: (cfg["encryption"] as? String) ?? "",
                        clientsCount: count
                    ))
                }
            }
            snap.wifiIfaces = ifaces.sorted { $0.ssid < $1.ssid }
        }

        // Clients
        if let hints = await hintsObj {
            snap.clients = hints.compactMap { mac, raw in
                guard let obj = raw as? [String: Any] else { return nil }
                let ips = obj["ipaddrs"] as? [String] ?? []
                let ip = ips.first ?? ""
                if ip.isEmpty { return nil }
                let name = (obj["name"] as? String) ?? ip
                let wc = wifiClients[mac.uppercased()]
                return ClientInfo(
                    name: name, ip: ip, mac: mac.uppercased(), online: true,
                    wireless: wc != nil, ssid: wc?.ssid ?? "", signalDbm: wc?.signal ?? 0
                )
            }.sorted { $0.name.lowercased() < $1.name.lowercased() }
        }

        // Adblock
        if let ab = await abObj {
            snap.adblock.installed = (ab["installed"] as? Bool) ?? false
            snap.adblock.running = (ab["running"] as? Bool) ?? false
            snap.adblock.version = (ab["version"] as? String) ?? ""
            snap.adblock.blocklistEntries = (ab["entries"] as? NSNumber)?.int64Value ?? 0
            if let lists = ab["lists"] as? [[String: Any]] {
                snap.adblock.lists = lists.map {
                    AdblockListItem(
                        name: ($0["name"] as? String) ?? "List",
                        entries: ($0["entries"] as? NSNumber)?.int64Value ?? 0,
                        ok: ($0["ok"] as? Bool) ?? true
                    )
                }
            }
        }
        if let st = await abStats, let hours = st["hours"] as? [[NSNumber]] {
            let total = hours.reduce(Int64(0)) { $0 + ($1.count > 1 ? $1[1].int64Value : 0) }
            let blocked = hours.reduce(Int64(0)) { $0 + ($1.count > 2 ? $1[2].int64Value : 0) }
            snap.adblock.totalQueries = total
            snap.adblock.blockedQueries = blocked
            snap.adblock.blockedPct = total > 0 ? Int(blocked * 100 / total) : 0
        }

        // SQM
        if let sq = await sqmObj, let vals = sq["values"] as? [String: Any],
           let queue = vals["eth1"] as? [String: Any] ?? vals.values.compactMap({ $0 as? [String: Any] }).first(where: { ($0[".type"] as? String) == "queue" }) {
            snap.sqm.installed = true
            snap.sqm.enabled = (queue["enabled"] as? String) == "1"
            snap.sqm.downloadKbps = Int((queue["download"] as? String) ?? "") ?? 0
            snap.sqm.uploadKbps = Int((queue["upload"] as? String) ?? "") ?? 0
            snap.sqm.iface = (queue["interface"] as? String) ?? "wan"
        }

        // Top Apps
        if let act = await actObj, let apps = act["apps"] as? [[String: Any]] {
            snap.topApps = apps.prefix(8).compactMap { a in
                guard let name = (a["name"] as? String) ?? (a["n"] as? String) else { return nil }
                let cnt = (a["count"] as? NSNumber)?.int64Value ?? (a["c"] as? NSNumber)?.int64Value ?? 0
                let pct = (a["pct"] as? NSNumber)?.intValue ?? 0
                return TopAppItem(name: name, count: cnt, sharePct: pct)
            }
        }

        return snap
    }

    func fetchDataMap() async -> DataMapSnapshot {
        guard let obj = await call("easywrt.map", "data"),
              let now = obj["now"] as? [String: Any] else { return DataMapSnapshot() }
        var res = DataMapSnapshot()
        if let cMap = now["c"] as? [String: NSNumber] {
            let total = cMap.values.reduce(0.0) { $0 + $1.doubleValue }
            res.countries = cMap.map { code, num in
                let name = Locale.current.localizedString(forRegionCode: code) ?? code
                return DataMapCountry(code: code, name: name, sharePct: total > 0 ? num.doubleValue * 100 / total : 0)
            }.sorted { $0.sharePct > $1.sharePct }
        }
        if let oMap = now["o"] as? [String: NSNumber] {
            res.carriers = oMap.map { ($0.key, $0.value.intValue) }.sorted { $0.1 > $1.1 }
        }
        if let top = now["top"] as? [[String: Any]] {
            res.probes = top.compactMap { p in
                guard let d = p["d"] as? String else { return nil }
                return DataMapProbe(
                    domain: d,
                    country: (p["cc"] as? String) ?? "",
                    ms: (p["ms"] as? NSNumber)?.doubleValue,
                    method: (p["h"] as? String) ?? ""
                )
            }
        }
        return res
    }

    func scanWifi(device: String) async -> [AirViewAp] {
        guard let obj = await call("iwinfo", "scan", ["device": device], timeout: 15),
              let results = obj["results"] as? [[String: Any]] else { return [] }
        return results.map { r in
            let enc = (r["encryption"] as? [String: Any])?["enabled"] as? Bool == true ? "WPA/Secured" : "Open"
            return AirViewAp(
                ssid: ((r["ssid"] as? String) ?? "").isEmpty ? "<Hidden>" : (r["ssid"] as? String ?? ""),
                bssid: (r["bssid"] as? String) ?? "",
                channel: (r["channel"] as? NSNumber)?.intValue ?? 0,
                signalDbm: (r["signal"] as? NSNumber)?.intValue ?? -100,
                encryption: enc
            )
        }.sorted { $0.signalDbm > $1.signalDbm }
    }

    func applyWifiChannel(radio: String, channel: Int) async {
        _ = await call("uci", "set", ["config": "wireless", "section": radio, "values": ["channel": "\(channel)"]])
        _ = await call("uci", "commit", ["config": "wireless"])
        _ = await call("network", "reload")
    }

    func fetchConntrack() async -> [ConntrackFlow] {
        let out = await execCommand("cat", ["/proc/net/nf_conntrack"])
        guard !out.isEmpty else { return [] }
        var flows: [ConntrackFlow] = []
        for line in out.split(separator: "\n").prefix(60) {
            let s = String(line)
            let proto = s.contains("tcp") ? "TCP" : (s.contains("udp") ? "UDP" : "IP")
            func extract(_ key: String) -> String {
                guard let r = s.range(of: "\(key)=") else { return "" }
                return String(s[r.upperBound...].prefix { $0 != " " })
            }
            let src = extract("src")
            let dst = extract("dst")
            let dport = Int(extract("dport")) ?? 0
            let bytes = Int64(extract("bytes")) ?? 0
            if !src.isEmpty && !dst.isEmpty {
                flows.append(ConntrackFlow(proto: proto, src: src, dst: dst, dstPort: dport, bytes: bytes))
            }
        }
        return flows.sorted { $0.bytes > $1.bytes }
    }

    func fetchMwanStatus() async -> [MwanMember] {
        let out = await execCommand("mwan3", ["interfaces"])
        return out.split(separator: "\n").compactMap { raw in
            let s = raw.trimmingCharacters(in: .whitespaces)
            guard s.hasPrefix("interface ") else { return nil }
            let parts = s.split(separator: " ")
            let name = parts.count > 1 ? String(parts[1]) : ""
            let online = s.lowercased().contains("online")
            return MwanMember(name: name, online: online, tracking: s)
        }
    }

    func fetchVpnText() async -> (wireguard: String, tailscale: String) {
        let wg = await execCommand("wg", ["show"])
        let ts = await execCommand("tailscale", ["status"])
        return (wg.trimmingCharacters(in: .whitespacesAndNewlines),
                ts.trimmingCharacters(in: .whitespacesAndNewlines))
    }

    func fetchPackages(installed: Bool) async -> [PackageItem] {
        let cmd = installed ? "list-installed" : "list-available"
        let out = await execCommand("/usr/libexec/package-manager-call", [cmd])
        return out.split(separator: "\n").prefix(120).compactMap { line in
            let parts = line.split(separator: " - ", maxSplits: 1)
            let name = parts.first.map { String($0).trimmingCharacters(in: .whitespaces) } ?? ""
            let ver = parts.count > 1 ? String(parts[1]).trimmingCharacters(in: .whitespaces) : ""
            return name.isEmpty ? nil : PackageItem(name: name, version: ver)
        }
    }

    func fetchLogs() async -> String {
        await execCommand("logread", ["-l", "80"])
    }

    func wakeOnLan(mac: String) async {
        _ = await execCommand("etherwake", [mac])
    }

    func disconnectWifiClient(mac: String, ifnames: [String]) async {
        for ifn in ifnames {
            _ = await call("hostapd.\(ifn)", "del_client", ["addr": mac, "reason": 5, "deauth": true, "ban_time": 10000])
        }
    }

    func blockClientMac(name: String, mac: String) async {
        _ = await execCommand("uci", ["add", "firewall", "rule"])
        _ = await execCommand("uci", ["set", "firewall.@rule[-1].name=Block \(name)"])
        _ = await execCommand("uci", ["set", "firewall.@rule[-1].src=lan"])
        _ = await execCommand("uci", ["set", "firewall.@rule[-1].src_mac=\(mac)"])
        _ = await execCommand("uci", ["set", "firewall.@rule[-1].dest=wan"])
        _ = await execCommand("uci", ["set", "firewall.@rule[-1].target=REJECT"])
        _ = await execCommand("uci", ["commit", "firewall"])
        _ = await execCommand("/etc/init.d/firewall", ["reload"])
    }

    func addStaticLease(name: String, mac: String, ip: String) async {
        _ = await execCommand("uci", ["add", "dhcp", "host"])
        _ = await execCommand("uci", ["set", "dhcp.@host[-1].name=\(name)"])
        _ = await execCommand("uci", ["set", "dhcp.@host[-1].mac=\(mac)"])
        _ = await execCommand("uci", ["set", "dhcp.@host[-1].ip=\(ip)"])
        _ = await execCommand("uci", ["commit", "dhcp"])
        _ = await execCommand("/etc/init.d/dnsmasq", ["restart"])
    }

    func setSqmEnabled(_ enabled: Bool) async {
        _ = await execCommand("uci", ["set", "sqm.@queue[0].enabled=\(enabled ? "1" : "0")"])
        _ = await execCommand("uci", ["commit", "sqm"])
        _ = await execCommand("/etc/init.d/sqm", ["restart"])
    }

    func setSqmLimits(downKbps: Int, upKbps: Int) async {
        _ = await execCommand("uci", ["set", "sqm.@queue[0].download=\(downKbps)"])
        _ = await execCommand("uci", ["set", "sqm.@queue[0].upload=\(upKbps)"])
        _ = await execCommand("uci", ["commit", "sqm"])
        _ = await execCommand("/etc/init.d/sqm", ["restart"])
    }

    func runAdblockAction(_ action: String) async {
        _ = await call("luci.adblock-lean", action)
    }

    func setWifiEnabled(section: String, enabled: Bool) async {
        _ = await call("uci", "set", ["config": "wireless", "section": section, "values": ["disabled": enabled ? "0" : "1"]])
        _ = await call("uci", "commit", ["config": "wireless"])
        _ = await call("network", "reload")
    }

    func restartInterface(_ name: String) async {
        _ = await call("network.interface.\(name)", "down")
        _ = await call("network.interface.\(name)", "up")
    }

    func reboot() async {
        _ = await call("system", "reboot")
    }
}
