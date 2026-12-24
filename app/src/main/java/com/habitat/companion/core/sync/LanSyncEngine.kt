package com.habitat.companion.core.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.habitat.companion.core.diag.HabitatDiag
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.NoRouteToHostException
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay

@Serializable
private data class LanHealthResponse(
    val deviceId: String,
    val deviceLabel: String,
    val protocolVersion: Int = 1,
)

/**
 * Layer 1 Instant LAN Sync engine advertising & discovering `_habitat-sync._tcp.` via Android
 * [NsdManager] and exchanging **AES-256-GCM** encrypted frames over an ephemeral local TCP port.
 *
 * Lifecycle rules:
 * - Only advertises & discovers when active in foreground on Wi-Fi / Ethernet.
 * - Cleanly releases NSD listeners, registrations, and the local server socket on [stop].
 * - Degrades gracefully on AP / client isolation (`ConnectException` / `SocketTimeoutException`),
 *   keeping Drive `appDataFolder` & SAF/Syncthing unaffected.
 */
class LanSyncEngine(
    private val context: Context,
    private val ioScope: CoroutineScope,
    private val prefsStore: SyncPrefsStore,
    private val onBuildOutboundEnvelope: suspend () -> SyncDeltaEnvelope,
    private val onReceiveRemoteEnvelope: suspend (SyncDeltaEnvelope) -> SyncRunSummary,
) {
    private val appContext = context.applicationContext
    private val nsdManager: NsdManager? by lazy {
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val replayGuard = LanReplayGuard()
    private val lifecycleLock = Any()
    private val resolveMutex = Mutex()
    private val discoveredMap = ConcurrentHashMap<String, LanDiscoveredPeer>()

    private val _incomingVaults = MutableStateFlow<List<PairingVaultBlob>>(emptyList())
    val incomingVaults: StateFlow<List<PairingVaultBlob>> = _incomingVaults.asStateFlow()

    private val _snapshot = MutableStateFlow(
        LanSyncSnapshot(pairedPeers = prefsStore.getPairedLanPeers()),
    )
    val snapshot: StateFlow<LanSyncSnapshot> = _snapshot.asStateFlow()

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var scanCountdownJob: Job? = null
    private var scanRemainingSec: Int = 0
    private var regListener: NsdManager.RegistrationListener? = null
    private var discListener: NsdManager.DiscoveryListener? = null
    private var localPort: Int = 0
    private var localIp: String = ""
    private var registeredServiceName: String = ""

    fun refreshPairedPeers() {
        val paired = prefsStore.getPairedLanPeers()
        discoveredMap.entries.forEach { (k, peer) ->
            discoveredMap[k] = peer.copy(isPaired = paired.any { it.peerDeviceId == peer.deviceId })
        }
        publishSnapshot(
            state = _snapshot.value.state,
            statusDetail = _snapshot.value.statusDetail,
        )
    }

    /** Starts the encrypted LAN server on deterministic port 47821 & `_habitat-sync._tcp.` discovery if on Wi-Fi. */
    fun startIfOnWifi() {
        if (!isOnWifi()) {
            stop()
            publishSnapshot(
                state = LanTransportState.NO_WIFI,
                statusDetail = "Waiting for Wi-Fi · Cloud Sync & Folder Sync work everywhere",
            )
            return
        }
        if (!running.compareAndSet(false, true)) {
            refreshPairedPeers()
            return
        }
        synchronized(lifecycleLock) {
            try {
                // Deterministic fixed port so UI never flashes changing ephemeral numbers.
                val sock = try {
                    ServerSocket(DEFAULT_LAN_SYNC_PORT).also { it.reuseAddress = true }
                } catch (_: java.net.BindException) {
                    ServerSocket(DEFAULT_LAN_SYNC_PORT + 1).also { it.reuseAddress = true }
                }
                serverSocket = sock
                localPort = sock.localPort
                localIp = getLocalIpv4Address()
                acceptJob = ioScope.launch { acceptLoop(sock) }
                registerNsdService(localPort)
                startNsdDiscovery()
                startScanCountdown()
                val endpoint = if (localIp.isNotBlank()) "$localIp:$localPort" else ":$localPort"
                publishSnapshot(
                    state = LanTransportState.DISCOVERING,
                    statusDetail = "Scanning… ${SCAN_WINDOW_SECONDS}s left · Listening on $endpoint",
                )
                HabitatDiag.log("LAN", "Started _habitat-sync._tcp. on $endpoint")
            } catch (t: Throwable) {
                HabitatDiag.log("LAN", "Start failed: ${t.javaClass.simpleName}: ${t.message}")
                stopLocked()
                publishSnapshot(
                    state = LanTransportState.ISOLATED_OR_UNAVAILABLE,
                    statusDetail = "LAN unavailable (${t.javaClass.simpleName}) · Try manual IP:Port or Cloud Sync",
                )
            }
        }
    }

    private fun startScanCountdown() {
        scanCountdownJob?.cancel()
        scanRemainingSec = SCAN_WINDOW_SECONDS
        scanCountdownJob = ioScope.launch {
            while (scanRemainingSec > 0 && running.get()) {
                delay(1_000L)
                scanRemainingSec = (scanRemainingSec - 1).coerceAtLeast(0)
                if (_snapshot.value.state == LanTransportState.DISCOVERING) {
                    val endpoint = if (localIp.isNotBlank()) "$localIp:$localPort" else ":$localPort"
                    val detail = if (scanRemainingSec > 0) {
                        "Scanning… ${scanRemainingSec}s left · Listening on $endpoint"
                    } else {
                        "No nearby peer replied yet · Enter IP:Port manually or use Cloud Sync"
                    }
                    publishSnapshot(LanTransportState.DISCOVERING, detail)
                }
            }
        }
    }

    /** Manually probes a peer by `IP:Port` when routers block mDNS / multicast discovery. */
    suspend fun connectManualPeer(rawHostPort: String): Result<LanDiscoveredPeer> = withContext(Dispatchers.IO) {
        val parsed = parseManualHostPort(rawHostPort, defaultPort = DEFAULT_LAN_SYNC_PORT)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Enter a valid address like 192.168.1.42:$DEFAULT_LAN_SYNC_PORT"),
            )
        try {
            val conn = (URL("http://${parsed.host}:${parsed.port}/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
            }
            try {
                if (conn.responseCode !in 200..299) {
                    return@withContext Result.failure(
                        IllegalStateException("Device replied with HTTP ${conn.responseCode}. Check IP & port."),
                    )
                }
                val body = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                val health = json.decodeFromString(LanHealthResponse.serializer(), body)
                if (health.deviceId == prefsStore.deviceId) {
                    return@withContext Result.failure(
                        IllegalArgumentException("That address points to this device."),
                    )
                }
                val paired = prefsStore.getPairedLanPeer(health.deviceId) != null
                val key = "manual-${health.deviceId.take(8)}"
                val peer = LanDiscoveredPeer(
                    serviceName = key,
                    deviceId = health.deviceId,
                    deviceLabel = health.deviceLabel.ifBlank { parsed.host },
                    host = parsed.host,
                    port = parsed.port,
                    isPaired = paired,
                    lastSeenMs = System.currentTimeMillis(),
                )
                discoveredMap[key] = peer
                publishSnapshot(
                    state = LanTransportState.PEERS_FOUND,
                    statusDetail = "Connected to ${peer.deviceLabel} (${peer.host}:${peer.port})",
                )
                Result.success(peer)
            } finally {
                conn.disconnect()
            }
        } catch (t: Throwable) {
            val msg = if (isIsolationOrReachabilityError(t)) {
                "Your Wi-Fi router may be blocking device-to-device discovery (AP isolation). Try Cloud Sync or confirm both devices are on the same network."
            } else {
                "Could not reach ${parsed.host}:${parsed.port} (${t.javaClass.simpleName})."
            }
            publishSnapshot(LanTransportState.ISOLATED_OR_UNAVAILABLE, msg)
            Result.failure(IllegalStateException(msg, t))
        }
    }

    /** Best-effort local LAN IPv4 address for display inside the pairing tab & QR payload. */
    fun getLocalIpv4Address(): String = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList()?.forEach { iface ->
            if (!iface.isUp || iface.isLoopback) return@forEach
            iface.inetAddresses?.toList()?.forEach { addr ->
                if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                    return@runCatching addr.hostAddress.orEmpty()
                }
            }
        }
        ""
    }.getOrDefault("")

    /** Releases all NSD listeners, registrations, and the local server socket cleanly. */
    fun stop() {
        if (!running.getAndSet(false)) {
            if (_snapshot.value.state != LanTransportState.STOPPED &&
                _snapshot.value.state != LanTransportState.NO_WIFI
            ) {
                publishSnapshot(LanTransportState.STOPPED, "LAN sync paused in background")
            }
            return
        }
        synchronized(lifecycleLock) {
            stopLocked()
        }
        publishSnapshot(
            state = LanTransportState.STOPPED,
            statusDetail = "LAN sync paused in background",
        )
    }

    private fun stopLocked() {
        running.set(false)
        scanCountdownJob?.cancel()
        scanCountdownJob = null
        scanRemainingSec = 0
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        localPort = 0
        localIp = ""

        val mgr = nsdManager
        regListener?.let { l -> runCatching { mgr?.unregisterService(l) } }
        regListener = null
        discListener?.let { l -> runCatching { mgr?.stopServiceDiscovery(l) } }
        discListener = null
        discoveredMap.clear()
    }

    fun isOnWifi(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun registerNsdService(port: Int) {
        val mgr = nsdManager ?: return
        val serviceName = "habitat-${prefsStore.deviceId.take(8)}"
        val info = NsdServiceInfo().apply {
            this.serviceName = serviceName
            this.serviceType = SERVICE_TYPE
            this.port = port
            runCatching { setAttribute("deviceId", prefsStore.deviceId) }
            runCatching { setAttribute("label", prefsStore.getDeviceLabel().take(24)) }
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                registeredServiceName = serviceInfo.serviceName
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                HabitatDiag.log("LAN", "NSD register failed code=$errorCode")
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit

            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        regListener = listener
        runCatching {
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure { t ->
            HabitatDiag.log("LAN", "registerService err: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    private fun startNsdDiscovery() {
        val mgr = nsdManager ?: return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!running.get()) return
                if (!serviceInfo.serviceType.contains("habitat-sync")) return
                val ownSuffix = prefsStore.deviceId.take(8)
                if (serviceInfo.serviceName == registeredServiceName ||
                    serviceInfo.serviceName.endsWith(ownSuffix)
                ) {
                    return
                }
                ioScope.launch { resolveDiscoveredService(serviceInfo) }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val removed = discoveredMap.remove(serviceInfo.serviceName)
                if (removed != null) {
                    val peers = discoveredMap.values.sortedByDescending { it.lastSeenMs }
                    publishSnapshot(
                        state = if (peers.isNotEmpty()) LanTransportState.PEERS_FOUND else LanTransportState.DISCOVERING,
                        statusDetail = if (peers.isNotEmpty()) "${peers.size} device(s) on same Wi-Fi" else "Scanning Wi-Fi (_habitat-sync._tcp.)…",
                    )
                }
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                HabitatDiag.log("LAN", "NSD startDiscoveryFailed code=$errorCode")
                publishSnapshot(
                    state = LanTransportState.ISOLATED_OR_UNAVAILABLE,
                    statusDetail = "LAN discovery unavailable (code=$errorCode) · Drive/SAF active",
                )
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        discListener = listener
        runCatching {
            mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure { t ->
            HabitatDiag.log("LAN", "discoverServices err: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveDiscoveredService(serviceInfo: NsdServiceInfo) {
        val mgr = nsdManager ?: return
        resolveMutex.withLock {
            if (!running.get()) return
            kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                try {
                    mgr.resolveService(
                        serviceInfo,
                        object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                                if (cont.isActive) cont.resumeWith(Result.success(Unit))
                            }

                            override fun onServiceResolved(resolved: NsdServiceInfo) {
                                val host = resolved.host?.hostAddress.orEmpty()
                                val port = resolved.port
                                if (host.isNotBlank() && port > 0 && resolved.host is Inet4Address || host.contains(".")) {
                                    ioScope.launch { probePeerHealth(resolved.serviceName, host, port) }
                                } else if (host.isNotBlank() && port > 0) {
                                    ioScope.launch { probePeerHealth(resolved.serviceName, host, port) }
                                }
                                if (cont.isActive) cont.resumeWith(Result.success(Unit))
                            }
                        },
                    )
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resumeWith(Result.success(Unit))
                }
            }
        }
    }

    private suspend fun probePeerHealth(serviceName: String, host: String, port: Int) = withContext(Dispatchers.IO) {
        try {
            val urlHost = if (host.contains(":") && !host.startsWith("[")) "[$host]" else host
            val conn = (URL("http://$urlHost:$port/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
            }
            try {
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                    val health = json.decodeFromString(LanHealthResponse.serializer(), body)
                    if (health.deviceId == prefsStore.deviceId || health.deviceId.isBlank()) return@withContext
                    val paired = prefsStore.getPairedLanPeer(health.deviceId) != null
                    val peer = LanDiscoveredPeer(
                        serviceName = serviceName,
                        deviceId = health.deviceId,
                        deviceLabel = health.deviceLabel.ifBlank { serviceName },
                        host = urlHost,
                        port = port,
                        isPaired = paired,
                        lastSeenMs = System.currentTimeMillis(),
                    )
                    discoveredMap[serviceName] = peer
                    publishSnapshot(
                        state = LanTransportState.PEERS_FOUND,
                        statusDetail = "${discoveredMap.size} device(s) visible on Wi-Fi",
                    )
                }
            } finally {
                conn.disconnect()
            }
        } catch (t: Throwable) {
            if (isIsolationOrReachabilityError(t)) {
                HabitatDiag.log("LAN", "AP/client isolation probe failure: ${t.javaClass.simpleName}")
                publishSnapshot(
                    state = LanTransportState.ISOLATED_OR_UNAVAILABLE,
                    statusDetail = "Wi-Fi AP isolation blocked peer probe · Drive & SAF remain active",
                )
            }
        }
    }

    /** Sends an encrypted [PairingVaultBlob] directly over LAN to [peer]. */
    suspend fun sendPairingVaultToPeer(
        peer: LanDiscoveredPeer,
        blob: PairingVaultBlob,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val payload = json.encodeToString(PairingVaultBlob.serializer(), blob)
                .toByteArray(StandardCharsets.UTF_8)
            val res = postJson("http://${peer.host}:${peer.port}/pair-vault", payload)
            if (res.first in 200..299) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Peer returned HTTP ${res.first}"))
            }
        } catch (t: Throwable) {
            if (isIsolationOrReachabilityError(t)) {
                publishSnapshot(
                    state = LanTransportState.ISOLATED_OR_UNAVAILABLE,
                    statusDetail = "Router isolation blocked direct LAN transfer · Use Drive encrypted vault fallback",
                )
            }
            Result.failure(t)
        }
    }

    /** Runs a mutually authenticated AES-256-GCM delta exchange with a paired [peer]. */
    suspend fun syncWithPeer(peer: LanDiscoveredPeer): Result<SyncRunSummary> = withContext(Dispatchers.IO) {
        val paired = prefsStore.getPairedLanPeer(peer.deviceId)
            ?: return@withContext Result.failure(IllegalStateException("Pair device first before LAN sync."))
        try {
            val outbound = onBuildOutboundEnvelope()
            val frame = LanSyncCrypto.encryptFrame(
                sharedKeyB64 = paired.sharedKeyB64,
                senderDeviceId = prefsStore.deviceId,
                plaintext = json.encodeToString(SyncDeltaEnvelope.serializer(), outbound),
            )
            val reqBytes = json.encodeToString(LanEncryptedFrame.serializer(), frame)
                .toByteArray(StandardCharsets.UTF_8)
            val (code, respBody) = postJson("http://${peer.host}:${peer.port}/sync", reqBytes)
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("LAN sync rejected (HTTP $code)"))
            }
            val respFrame = json.decodeFromString(LanEncryptedFrame.serializer(), respBody)
            when (val decrypted = LanSyncCrypto.decryptFrame(paired.sharedKeyB64, respFrame, replayGuard)) {
                is LanDecryptOutcome.Rejected -> {
                    Result.failure(IllegalStateException(decrypted.reason))
                }
                is LanDecryptOutcome.Verified -> {
                    val remoteEnv = json.decodeFromString(SyncDeltaEnvelope.serializer(), decrypted.plaintext)
                    val summary = onReceiveRemoteEnvelope(remoteEnv)
                    publishSnapshot(
                        state = LanTransportState.SYNCED,
                        statusDetail = "LAN synced with ${peer.deviceLabel} (AES-256-GCM)",
                    )
                    Result.success(summary)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (isIsolationOrReachabilityError(t)) {
                publishSnapshot(
                    state = LanTransportState.ISOLATED_OR_UNAVAILABLE,
                    statusDetail = "AP/client isolation blocked LAN sync · Drive & SAF remain active",
                )
            }
            Result.failure(t)
        }
    }

    /** Clears expired incoming LAN pairing vaults from memory. */
    fun pruneExpiredIncomingVaults(nowMs: Long = System.currentTimeMillis()) {
        val filtered = _incomingVaults.value.filterNot { it.isExpiredAt(nowMs) }
        if (filtered.size != _incomingVaults.value.size) {
            _incomingVaults.value = filtered
            publishSnapshot(_snapshot.value.state, _snapshot.value.statusDetail)
        }
    }

    /** Removes a consumed incoming LAN vault blob after successful decryption or lockout. */
    fun consumeIncomingVault(vaultId: String) {
        _incomingVaults.value = _incomingVaults.value.filterNot { it.vaultId == vaultId }
        publishSnapshot(_snapshot.value.state, _snapshot.value.statusDetail)
    }

    private suspend fun acceptLoop(sock: ServerSocket) = withContext(Dispatchers.IO) {
        while (isActive && running.get() && !sock.isClosed) {
            val client = try {
                sock.accept()
            } catch (_: Throwable) {
                break
            }
            ioScope.launch { handleClientSocket(client) }
        }
    }

    private suspend fun handleClientSocket(socket: Socket) = withContext(Dispatchers.IO) {
        socket.use { sock ->
            runCatching {
                sock.soTimeout = SOCKET_TIMEOUT_MS
                val input = DataInputStream(BufferedInputStream(sock.getInputStream()))
                val requestLine = readAsciiLine(input) ?: return@runCatching
                val parts = requestLine.split(" ")
                if (parts.size < 2) {
                    writeHttpResponse(sock, 400, """{"error":"Bad request"}""")
                    return@runCatching
                }
                val method = parts[0].uppercase()
                val path = parts[1].substringBefore("?")
                var contentLength = 0
                while (true) {
                    val header = readAsciiLine(input) ?: break
                    if (header.isEmpty()) break
                    val colon = header.indexOf(':')
                    if (colon > 0) {
                        val key = header.substring(0, colon).trim().lowercase()
                        val value = header.substring(colon + 1).trim()
                        if (key == "content-length") {
                            contentLength = value.toIntOrNull()?.coerceIn(0, MAX_HTTP_BODY_BYTES) ?: 0
                        }
                    }
                }
                val body = if (contentLength > 0) {
                    ByteArray(contentLength).also { input.readFully(it) }
                } else {
                    ByteArray(0)
                }

                when {
                    method == "GET" && path == "/health" -> {
                        val payload = json.encodeToString(
                            LanHealthResponse.serializer(),
                            LanHealthResponse(
                                deviceId = prefsStore.deviceId,
                                deviceLabel = prefsStore.getDeviceLabel(),
                            ),
                        )
                        writeHttpResponse(sock, 200, payload)
                    }
                    method == "POST" && path == "/pair-vault" -> {
                        val blob = runCatching {
                            json.decodeFromString(
                                PairingVaultBlob.serializer(),
                                String(body, StandardCharsets.UTF_8),
                            )
                        }.getOrNull()
                        if (blob == null || blob.isExpiredAt(System.currentTimeMillis())) {
                            writeHttpResponse(sock, 400, """{"error":"Invalid or expired pairing vault"}""")
                        } else {
                            val updated = (_incomingVaults.value.filterNot { it.vaultId == blob.vaultId } + blob)
                                .filterNot { it.isExpiredAt(System.currentTimeMillis()) }
                            _incomingVaults.value = updated
                            publishSnapshot(_snapshot.value.state, "Received encrypted pairing vault from ${blob.senderDeviceLabel}")
                            writeHttpResponse(sock, 200, """{"ok":true}""")
                        }
                    }
                    method == "POST" && path == "/sync" -> {
                        val frame = runCatching {
                            json.decodeFromString(
                                LanEncryptedFrame.serializer(),
                                String(body, StandardCharsets.UTF_8),
                            )
                        }.getOrNull()
                        if (frame == null) {
                            writeHttpResponse(sock, 400, """{"error":"Malformed LAN frame"}""")
                            return@runCatching
                        }
                        val existingPeer = prefsStore.getPairedLanPeer(frame.senderDeviceId)
                        val resolvedOutcome = if (existingPeer != null) {
                            LanSyncCrypto.decryptFrame(existingPeer.sharedKeyB64, frame, replayGuard) to existingPeer.sharedKeyB64
                        } else {
                            var matched: Pair<LanDecryptOutcome, String>? = null
                            for ((vaultId, candidateKey) in prefsStore.getPendingPairingLanKeys()) {
                                val res = LanSyncCrypto.decryptFrame(candidateKey, frame, replayGuard)
                                if (res is LanDecryptOutcome.Verified) {
                                    prefsStore.removePendingPairingLanKey(vaultId)
                                    matched = res to candidateKey
                                    break
                                }
                            }
                            matched
                        }
                        if (resolvedOutcome == null) {
                            writeHttpResponse(sock, 403, """{"error":"Unpaired peer"}""")
                            return@runCatching
                        }
                        val (decrypted, activeKey) = resolvedOutcome
                        when (decrypted) {
                            is LanDecryptOutcome.Rejected -> {
                                writeHttpResponse(sock, 403, """{"error":"${decrypted.reason}"}""")
                            }
                            is LanDecryptOutcome.Verified -> {
                                val remoteEnv = json.decodeFromString(SyncDeltaEnvelope.serializer(), decrypted.plaintext)
                                val resolvedPeer = existingPeer ?: LanPairedPeer(
                                    peerDeviceId = frame.senderDeviceId,
                                    peerLabel = remoteEnv.originDeviceLabel.ifBlank { frame.senderDeviceId.take(8) },
                                    sharedKeyB64 = activeKey,
                                    pairedAtMs = System.currentTimeMillis(),
                                ).also { prefsStore.savePairedLanPeer(it) }
                                onReceiveRemoteEnvelope(remoteEnv)
                                val replyEnv = onBuildOutboundEnvelope()
                                val replyFrame = LanSyncCrypto.encryptFrame(
                                    sharedKeyB64 = resolvedPeer.sharedKeyB64,
                                    senderDeviceId = prefsStore.deviceId,
                                    plaintext = json.encodeToString(SyncDeltaEnvelope.serializer(), replyEnv),
                                )
                                writeHttpResponse(
                                    sock,
                                    200,
                                    json.encodeToString(LanEncryptedFrame.serializer(), replyFrame),
                                )
                                publishSnapshot(
                                    state = LanTransportState.SYNCED,
                                    statusDetail = "LAN synced with ${resolvedPeer.peerLabel} (AES-256-GCM)",
                                )
                            }
                        }
                    }
                    else -> writeHttpResponse(sock, 404, """{"error":"Not found"}""")
                }
            }.onFailure { t ->
                HabitatDiag.log("LAN", "Client socket error: ${t.javaClass.simpleName}: ${t.message}")
            }
        }
    }

    private fun postJson(url: String, body: ByteArray): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setFixedLengthStreamingMode(body.size)
        }
        return try {
            BufferedOutputStream(conn.outputStream).use { it.write(body) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } finally {
            conn.disconnect()
        }
    }

    private fun readAsciiLine(input: DataInputStream): String? {
        val buf = ByteArrayOutputStream(128)
        while (true) {
            val b = input.read()
            if (b == -1) return if (buf.size() == 0) null else buf.toString(StandardCharsets.UTF_8.name()).trimEnd('\r')
            if (b == '\n'.code) break
            if (buf.size() < 8192) buf.write(b)
        }
        return buf.toString(StandardCharsets.UTF_8.name()).trimEnd('\r')
    }

    private fun writeHttpResponse(sock: Socket, code: Int, jsonBody: String) {
        val bodyBytes = jsonBody.toByteArray(StandardCharsets.UTF_8)
        val statusText = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            403 -> "Forbidden"
            else -> "Not Found"
        }
        val headers = buildString {
            append("HTTP/1.1 ").append(code).append(' ').append(statusText).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(StandardCharsets.US_ASCII)
        val out = BufferedOutputStream(sock.getOutputStream())
        out.write(headers)
        out.write(bodyBytes)
        out.flush()
    }

    private fun publishSnapshot(state: LanTransportState, statusDetail: String) {
        val paired = prefsStore.getPairedLanPeers()
        val peers = discoveredMap.values.map { p ->
            p.copy(isPaired = paired.any { it.peerDeviceId == p.deviceId })
        }.sortedByDescending { it.lastSeenMs }
        _snapshot.value = LanSyncSnapshot(
            state = state,
            port = localPort,
            localIp = localIp,
            scanRemainingSeconds = scanRemainingSec,
            statusDetail = statusDetail,
            discoveredPeers = peers,
            pairedPeers = paired,
            incomingVaultsCount = _incomingVaults.value.size,
        )
    }

    private fun isIsolationOrReachabilityError(t: Throwable): Boolean =
        t is SocketTimeoutException || t is ConnectException || t is NoRouteToHostException

    companion object {
        const val SERVICE_TYPE = "_habitat-sync._tcp."
        private const val SCAN_WINDOW_SECONDS = 45
        private const val CONNECT_TIMEOUT_MS = 3_000
        private const val READ_TIMEOUT_MS = 8_000
        private const val SOCKET_TIMEOUT_MS = 8_000
        private const val MAX_HTTP_BODY_BYTES = 2 * 1024 * 1024
    }
}
