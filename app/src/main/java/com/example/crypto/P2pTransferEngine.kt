package com.example.crypto

import android.annotation.SuppressLint
import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.util.Base64
import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.params.X25519KeyGenerationParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class DiscoveredP2pPeer(
    val id: String,
    val name: String,
    val host: String?,
    val port: Int,
    val transport: String // "Wi-Fi P2P" or "Local LAN/Hotspot"
)

data class P2pReceivedPacket(
    val label: String,
    val payload: String,
    val senderPeer: String,
    val receivedAtMs: Long
)

/**
 * Offline Peer-to-Peer Encrypted Transfer Engine.
 * Supports:
 * - Zero-internet local Wi-Fi/Hotspot NSD discovery (_ciphervault._tcp.) + Wi-Fi Direct peer scan
 * - Ephemeral X25519 Diffie-Hellman handshake + HKDF-SHA256 + AES-256-GCM encrypted TCP framing
 */
class P2pTransferEngine(private val context: Context) {

    companion object {
        private const val SERVICE_TYPE = "_ciphervault._tcp."
        private const val WIRE_INFO = "CIPHERVAULT-P2P-SESSION-V1"
        private const val MAX_PACKET_BYTES = 16 * 1024 * 1024
        private val random = SecureRandom()

        /**
         * Pure ephemeral X25519 handshake + AES-256-GCM wire packet builder for local testing or socket transport.
         */
        fun sealWireEnvelope(label: String, payload: String, peerPubBytes: ByteArray): ByteArray {
            val peerPub = X25519PublicKeyParameters(peerPubBytes, 0)
            val gen = X25519KeyPairGenerator().apply { init(X25519KeyGenerationParameters(random)) }
            val ephPair = gen.generateKeyPair()
            val ephPriv = ephPair.private as X25519PrivateKeyParameters
            val ephPub = (ephPair.public as X25519PublicKeyParameters).encoded

            val shared = ByteArray(32)
            var key: ByteArray? = null
            val bodyJson = JSONObject().apply {
                put("label", label)
                put("payload", payload)
                put("ts", System.currentTimeMillis())
            }.toString().toByteArray(Charsets.UTF_8)

            return try {
                X25519Agreement().apply {
                    init(ephPriv)
                    calculateAgreement(peerPub, shared, 0)
                }
                val hkdf = HKDFBytesGenerator(SHA256Digest())
                hkdf.init(HKDFParameters(shared, ephPub + peerPubBytes, WIRE_INFO.toByteArray()))
                key = ByteArray(32).also { hkdf.generateBytes(it, 0, it.size) }

                val iv = CryptoEngine.generateRandomBytes(12)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                cipher.updateAAD(ephPub)
                val ct = cipher.doFinal(bodyJson)

                // Wire format: [32B ephPub][12B iv][ciphertext]
                ephPub + iv + ct
            } finally {
                SecureMemory.zeroize(shared, key, bodyJson)
            }
        }

        fun openWireEnvelope(
            packet: ByteArray,
            ownPrivBytes: ByteArray,
            ownPubBytes: ByteArray
        ): Pair<String, String> {
            require(packet.size > 32 + 12 + 16) { "Truncated P2P packet." }
            val ephPub = packet.copyOfRange(0, 32)
            val iv = packet.copyOfRange(32, 44)
            val ct = packet.copyOfRange(44, packet.size)

            val shared = ByteArray(32)
            var key: ByteArray? = null
            var plain: ByteArray? = null
            return try {
                X25519Agreement().apply {
                    init(X25519PrivateKeyParameters(ownPrivBytes, 0))
                    calculateAgreement(X25519PublicKeyParameters(ephPub, 0), shared, 0)
                }
                val hkdf = HKDFBytesGenerator(SHA256Digest())
                hkdf.init(HKDFParameters(shared, ephPub + ownPubBytes, WIRE_INFO.toByteArray()))
                key = ByteArray(32).also { hkdf.generateBytes(it, 0, it.size) }

                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                cipher.updateAAD(ephPub)
                plain = cipher.doFinal(ct)
                val obj = JSONObject(String(plain, Charsets.UTF_8))
                obj.getString("label") to obj.getString("payload")
            } finally {
                SecureMemory.zeroize(shared, key, plain)
            }
        }
    }

    private var serverSocket: ServerSocket? = null
    private var nsdManager: NsdManager? = null
    private var regListener: NsdManager.RegistrationListener? = null
    private var discListener: NsdManager.DiscoveryListener? = null
    private var activePort: Int = 0

    fun startServerAndAdvertise(
        deviceAlias: String,
        onPacketReceived: (P2pReceivedPacket) -> Unit,
        onStatus: (String) -> Unit
    ): Result<Int> = runCatching {
        stopAll()
        val ss = ServerSocket(0)
        serverSocket = ss
        activePort = ss.localPort

        // Accept loop on background thread
        Thread({
            while (!ss.isClosed) {
                try {
                    val client = ss.accept()
                    handleIncomingClient(client, onPacketReceived, onStatus)
                } catch (_: Exception) {
                    if (ss.isClosed) break
                }
            }
        }, "CipherVault-P2P-Server").start()

        // Advertise via NSD on local Wi-Fi / Hotspot
        val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        nsdManager = nsd
        if (nsd != null) {
            val info = NsdServiceInfo().apply {
                serviceName = "CipherVault-${deviceAlias.take(16).ifBlank { Build.MODEL }}"
                serviceType = SERVICE_TYPE
                port = activePort
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                    onStatus("Listening offline on port $activePort (${serviceInfo.serviceName})")
                }
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    onStatus("TCP listener ready on port $activePort (mDNS code $errorCode)")
                }
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            }
            regListener = listener
            runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
        }
        activePort
    }

    private fun handleIncomingClient(
        socket: Socket,
        onPacketReceived: (P2pReceivedPacket) -> Unit,
        onStatus: (String) -> Unit
    ) {
        Thread({
            val gen = X25519KeyPairGenerator().apply { init(X25519KeyGenerationParameters(random)) }
            val pair = gen.generateKeyPair()
            val ownPriv = (pair.private as X25519PrivateKeyParameters).encoded
            val ownPub = (pair.public as X25519PublicKeyParameters).encoded
            try {
                socket.soTimeout = 10_000
                val out = DataOutputStream(socket.getOutputStream())
                val inp = DataInputStream(socket.getInputStream())

                // Step 1: Send ephemeral X25519 session public key
                out.writeInt(ownPub.size)
                out.write(ownPub)
                out.flush()

                // Step 2: Receive sealed envelope
                val len = inp.readInt()
                require(len in 64..MAX_PACKET_BYTES) { "Invalid incoming P2P packet length: $len" }
                val packet = ByteArray(len)
                inp.readFully(packet)

                val (label, payload) = openWireEnvelope(packet, ownPriv, ownPub)
                out.writeBoolean(true)
                out.flush()

                val remote = socket.inetAddress?.hostAddress ?: "Nearby Peer"
                onPacketReceived(
                    P2pReceivedPacket(
                        label = label,
                        payload = payload,
                        senderPeer = remote,
                        receivedAtMs = System.currentTimeMillis()
                    )
                )
            } catch (e: Exception) {
                onStatus("P2P receive error: ${e.message}")
            } finally {
                SecureMemory.zeroize(ownPriv)
                runCatching { socket.close() }
            }
        }, "CipherVault-P2P-ClientHandler").start()
    }

    @SuppressLint("MissingPermission")
    fun scanNearbyPeers(
        onPeersUpdated: (List<DiscoveredP2pPeer>) -> Unit,
        onStatus: (String) -> Unit
    ) {
        val foundMap = linkedMapOf<String, DiscoveredP2pPeer>()

        // 1) Local mDNS/NSD discovery
        val nsd = (nsdManager ?: context.getSystemService(Context.NSD_SERVICE) as? NsdManager)
        nsdManager = nsd
        discListener?.let { old -> runCatching { nsd?.stopServiceDiscovery(old) } }

        if (nsd != null) {
            val dl = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (serviceInfo.serviceType.contains("ciphervault")) {
                        @Suppress("DEPRECATION")
                        nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(si: NsdServiceInfo, err: Int) {}
                            override fun onServiceResolved(si: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val host = si.host?.hostAddress
                                val peer = DiscoveredP2pPeer(
                                    id = "nsd_${si.serviceName}_$host",
                                    name = si.serviceName,
                                    host = host,
                                    port = si.port,
                                    transport = "Local Wi-Fi / Hotspot"
                                )
                                synchronized(foundMap) {
                                    foundMap[peer.id] = peer
                                    onPeersUpdated(foundMap.values.toList())
                                }
                            }
                        })
                    }
                }
                override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    onStatus("mDNS scan error $errorCode — direct IP:port send still available.")
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            }
            discListener = dl
            runCatching { nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, dl) }
        }

        // 2) Wi-Fi Direct peer scan
        runCatching {
            val mgr = context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
            val channel = mgr?.initialize(context, context.mainLooper, null)
            if (mgr != null && channel != null) {
                mgr.discoverPeers(channel, object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        mgr.requestPeers(channel) { peers ->
                            val p2pList: List<WifiP2pDevice> = peers.deviceList?.toList() ?: emptyList()
                            synchronized(foundMap) {
                                p2pList.forEach { dev ->
                                    val peer = DiscoveredP2pPeer(
                                        id = "p2p_${dev.deviceAddress}",
                                        name = dev.deviceName.ifBlank { dev.deviceAddress },
                                        host = null,
                                        port = activePort,
                                        transport = "Wi-Fi Direct"
                                    )
                                    foundMap[peer.id] = peer
                                }
                                onPeersUpdated(foundMap.values.toList())
                            }
                        }
                    }
                    override fun onFailure(reason: Int) {
                        // Wi-Fi Direct might require Wi-Fi enabled; LAN NSD still operates
                    }
                })
            }
        }
    }

    fun sendToPeerHost(
        host: String,
        port: Int,
        label: String,
        payload: String
    ): Result<String> = runCatching {
        val cleanHost = host.trim()
        require(cleanHost.isNotEmpty() && port in 1..65535) { "Valid peer IP/hostname and port required." }
        val socket = Socket()
        socket.connect(InetSocketAddress(cleanHost, port), 5000)
        socket.soTimeout = 10_000
        socket.use { s ->
            val inp = DataInputStream(s.getInputStream())
            val out = DataOutputStream(s.getOutputStream())
            val pubLen = inp.readInt()
            require(pubLen == 32) { "Unexpected peer handshake key length." }
            val peerPub = ByteArray(32).also { inp.readFully(it) }

            val sealed = sealWireEnvelope(label, payload, peerPub)
            out.writeInt(sealed.size)
            out.write(sealed)
            out.flush()

            val ack = inp.readBoolean()
            require(ack) { "Peer rejected packet." }
            "Encrypted P2P packet delivered (${sealed.size} bytes) to $cleanHost:$port"
        }
    }

    fun stopAll() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        regListener?.let { l -> runCatching { nsdManager?.unregisterService(l) } }
        regListener = null
        discListener?.let { l -> runCatching { nsdManager?.stopServiceDiscovery(l) } }
        discListener = null
    }
}
