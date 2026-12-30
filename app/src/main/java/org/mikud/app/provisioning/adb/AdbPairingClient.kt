package org.mikud.app.provisioning.adb

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.mikud.app.R
import org.mikud.app.diag.DiagLog
import org.mikud.app.util.AppText
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import javax.crypto.AEADBadTagException

/**
 * Wireless ADB pairing client (Android 11+, `_adb-tls-pairing._tcp`).
 *
 * Exactly compatible with `adbd` (AOSP `pairing_connection.cpp`):
 * 1. TLS 1.3 with an X.509 certificate for Mikud's persistent RSA-2048 key pair.
 * 2. Export 64 bytes of keying material (`adb-label\0`).
 * 3. SPAKE2 (Ed25519) as the client with `password = pairingCode || ekm` (`adb pair client\0`).
 * 4. `PeerInfo` exchange (8192 bytes) encrypted with AES-128-GCM (HKDF-SHA256).
 */
object AdbPairingClient {

    private const val TAG = "WirelessAdb"
    private val ROLE_CLIENT = "adb pair client\u0000".toByteArray(StandardCharsets.UTF_8)
    private val ROLE_SERVER = "adb pair server\u0000".toByteArray(StandardCharsets.UTF_8)

    data class ParsedPairingInput(
        val code: String,
        val host: String? = null,
        val port: Int? = null
    )

    sealed class PairingResult {
        data class Success(val pairedPublicKeyLine: String) : PairingResult()
        data class InvalidCodeOrRejected(val message: String) : PairingResult()
        data class TransportError(
            val message: String,
            val isConnectFailure: Boolean = false,
            val stage: String = "transport"
        ) : PairingResult()
    }

    suspend fun pair(
        context: Context,
        host: String,
        port: Int,
        pairingCode: String,
        connectTimeoutMs: Int = 5_000,
        ioTimeoutMs: Int = 20_000
    ): PairingResult = withContext(Dispatchers.IO) {
        val cleanCode = normalizePairingCode(pairingCode)
        if (cleanCode.isEmpty()) {
            return@withContext PairingResult.InvalidCodeOrRejected(
                AppText.get(R.string.adb_pair_empty_code)
            )
        }
        val authKey = try {
            AdbAuthKey.loadOrCreate(context)
        } catch (e: Exception) {
            val msg = "Could not load local ADB key: ${e.message ?: e.javaClass.simpleName}"
            DiagLog.w(TAG, msg, e)
            return@withContext PairingResult.TransportError(
                message = msg,
                isConnectFailure = false,
                stage = "key"
            )
        }

        val socket = Socket()
        try {
            socket.use { sock ->
                sock.tcpNoDelay = true
                try {
                    sock.connect(InetSocketAddress(host, port), connectTimeoutMs)
                } catch (e: IOException) {
                    val msg = "Could not open TCP to $host:$port (${e.message ?: e.javaClass.simpleName})"
                    DiagLog.w(TAG, "pair[connect] $msg")
                    return@withContext PairingResult.TransportError(
                        message = msg,
                        isConnectFailure = true,
                        stage = "connect"
                    )
                }
                sock.soTimeout = ioTimeoutMs

                val tls = try {
                    AdbTlsChannel.handshake(
                        socket = sock,
                        authKey = authKey,
                        exportKeyingMaterialLabel = AdbTlsChannel.PAIRING_EKM_LABEL,
                        exportKeyingMaterialLength = AdbTlsChannel.PAIRING_EKM_LENGTH
                    )
                } catch (e: Exception) {
                    val msg = "TLS 1.3 handshake failed during pairing ($host:$port): ${e.message ?: e.javaClass.simpleName}"
                    DiagLog.w(TAG, "pair[tls] $msg", e)
                    return@withContext PairingResult.TransportError(
                        message = msg,
                        isConnectFailure = false,
                        stage = "tls"
                    )
                }

                tls.use { session ->
                    val ekm = session.exportedKeyingMaterial
                        ?: return@withContext PairingResult.TransportError(
                            message = "Missing TLS keying material.",
                            isConnectFailure = false,
                            stage = "tls"
                        )
                    val res = performPairingOverTls(
                        inputStream = session.inputStream,
                        outputStream = session.outputStream,
                        exportedKeyingMaterial = ekm,
                        pairingCode = cleanCode,
                        publicKeyLine = authKey.publicKeyLine(),
                        tlsAlertProvider = { session.lastAlertDetail() }
                    )
                    when (res) {
                        is PairingResult.Success ->
                            DiagLog.i(TAG, "pair[ok] Paired with $host:$port")
                        is PairingResult.InvalidCodeOrRejected ->
                            DiagLog.w(TAG, "pair[rejected] $host:$port: ${res.message}")
                        is PairingResult.TransportError ->
                            DiagLog.w(TAG, "pair[${res.stage}] $host:$port: ${res.message}")
                    }
                    res
                }
            }
        } catch (e: Exception) {
            val msg = "ADB pairing error ($host:$port): ${e.message ?: e.javaClass.simpleName}"
            DiagLog.w(TAG, "pair[transport] $msg", e)
            PairingResult.TransportError(
                message = msg,
                isConnectFailure = false,
                stage = "transport"
            )
        }
    }

    internal fun normalizePairingCode(rawCode: String): String =
        rawCode.filter { !it.isWhitespace() && it != '-' }

    /**
     * Parses manual or `RemoteInput` pairing entries:
     * - `"123456"`, `"123 456"`, `"123-456"` -> code only.
     * - `"37421 123456"`, `"37421:123456"`, `"123456 37421"`, `"123456:37421"` -> port + code.
     * - `"192.168.1.50:37421 123456"`, `"192.168.1.50:37421:123456"` -> host + port + code.
     */
    internal fun parsePairingInput(rawInput: String): ParsedPairingInput? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null

        // Case 1: "host:port code" or "code host:port"
        if (tokens.size == 2) {
            val a = tokens[0]
            val b = tokens[1]
            parseHostPort(a)?.let { (h, p) ->
                val code = normalizePairingCode(b)
                if (code.length == 6 && code.all { it.isDigit() }) {
                    return ParsedPairingInput(code = code, host = h, port = p)
                }
            }
            parseHostPort(b)?.let { (h, p) ->
                val code = normalizePairingCode(a)
                if (code.length == 6 && code.all { it.isDigit() }) {
                    return ParsedPairingInput(code = code, host = h, port = p)
                }
            }
            // Case 2: "123 456" (6-digit code separated by whitespace)
            val joined = normalizePairingCode(trimmed)
            if (joined.length == 6 && joined.all { it.isDigit() }) {
                return ParsedPairingInput(code = joined)
            }
            // Case 3: "port code" or "code port"
            val aClean = normalizePairingCode(a)
            val bClean = normalizePairingCode(b)
            if (aClean.all { it.isDigit() } && bClean.all { it.isDigit() }) {
                val aPort = aClean.toIntOrNull()
                val bPort = bClean.toIntOrNull()
                if (bClean.length == 6 && aPort != null && aPort in 1024..65535 && aClean.length != 6) {
                    return ParsedPairingInput(code = bClean, port = aPort)
                }
                if (aClean.length == 6 && bPort != null && bPort in 1024..65535 && bClean.length != 6) {
                    return ParsedPairingInput(code = aClean, port = bPort)
                }
                if (aClean.length == 6 && bClean.length == 6) {
                    return null
                }
                if (bClean.length == 6 && aPort != null && aPort in 1024..65535) {
                    return ParsedPairingInput(code = bClean, port = aPort)
                }
                if (aClean.length == 6 && bPort != null && bPort in 1024..65535) {
                    return ParsedPairingInput(code = aClean, port = bPort)
                }
            }
        }

        // Case 4: "port:code" or "code:port" or "host:port:code"
        if (tokens.size == 1 && trimmed.contains(':')) {
            val parts = trimmed.split(':')
            if (parts.size == 2) {
                val p0 = normalizePairingCode(parts[0])
                val p1 = normalizePairingCode(parts[1])
                if (p0.all { it.isDigit() } && p1.all { it.isDigit() }) {
                    val v0 = p0.toIntOrNull()
                    val v1 = p1.toIntOrNull()
                    if (p1.length == 6 && v0 != null && v0 in 1..65535) {
                        return ParsedPairingInput(code = p1, port = v0)
                    }
                    if (p0.length == 6 && v1 != null && v1 in 1..65535) {
                        return ParsedPairingInput(code = p0, port = v1)
                    }
                }
            } else if (parts.size == 3) {
                val host = parts[0].trim().takeIf { it.isNotEmpty() }
                val port = parts[1].trim().toIntOrNull()?.takeIf { it in 1..65535 }
                val code = normalizePairingCode(parts[2])
                if (host != null && port != null && code.length == 6 && code.all { it.isDigit() }) {
                    return ParsedPairingInput(code = code, host = host, port = port)
                }
            }
        }

        val clean = normalizePairingCode(trimmed)
        return if (clean.length == 6 && clean.all { it.isDigit() }) {
            ParsedPairingInput(code = clean)
        } else {
            null
        }
    }

    private fun parseHostPort(token: String): Pair<String, Int>? {
        val cleaned = token.trim()
        val idx = cleaned.lastIndexOf(':')
        if (idx <= 0 || idx >= cleaned.lastIndex) return null
        val host = cleaned.substring(0, idx).removePrefix("[").removeSuffix("]").trim()
        val port = cleaned.substring(idx + 1).toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        // Require a host/IP separator ('.' or ':') so "37421:123456" is not misparsed as host:port.
        if (!host.contains('.') && !host.contains(':')) return null
        return host to port
    }

    internal fun performPairingOverTls(
        inputStream: InputStream,
        outputStream: OutputStream,
        exportedKeyingMaterial: ByteArray,
        pairingCode: String,
        publicKeyLine: String,
        tlsAlertProvider: () -> String? = { null }
    ): PairingResult {
        val cleanCode = normalizePairingCode(pairingCode)
        val password = cleanCode.toByteArray(StandardCharsets.UTF_8) + exportedKeyingMaterial
        val spake2 = Spake2Context(
            role = Spake2Context.Role.ALICE,
            myName = ROLE_CLIENT,
            theirName = ROLE_SERVER
        )
        val myMsg = spake2.generateMsg(password)
        try {
            AdbPairingCodec.writePacket(
                outputStream,
                AdbPairingCodec.Packet(
                    AdbPairingCodec.PROTOCOL_VERSION,
                    AdbPairingCodec.PACKET_TYPE_SPAKE2_MSG,
                    myMsg
                )
            )
        } catch (e: IOException) {
            val alert = tlsAlertProvider()
            val suffix = if (alert != null) " [$alert]" else ""
            return PairingResult.TransportError(
                message = "Could not send SPAKE2 (${e.message ?: e.javaClass.simpleName})$suffix",
                isConnectFailure = false,
                stage = "spake2"
            )
        }

        val serverSpake = try {
            AdbPairingCodec.readPacket(inputStream)
        } catch (e: IOException) {
            val alert = tlsAlertProvider()
            val suffix = if (alert != null) " [$alert]" else ""
            return PairingResult.TransportError(
                message = "No SPAKE2 response received (${e.message ?: e.javaClass.simpleName})$suffix",
                isConnectFailure = false,
                stage = "spake2"
            )
        }
        if (serverSpake.version != AdbPairingCodec.PROTOCOL_VERSION ||
            serverSpake.type != AdbPairingCodec.PACKET_TYPE_SPAKE2_MSG
        ) {
            return PairingResult.TransportError(
                message = "Unexpected SPAKE2 packet (v=${serverSpake.version}, type=${serverSpake.type}).",
                isConnectFailure = false,
                stage = "spake2"
            )
        }

        val sharedSecret = try {
            spake2.processMsg(serverSpake.payload)
        } catch (e: Exception) {
            return PairingResult.TransportError(
                message = "Invalid SPAKE2 message from device: ${e.message ?: e.javaClass.simpleName}",
                isConnectFailure = false,
                stage = "spake2"
            )
        }
        val cipher = AdbPairingCipher(sharedSecret)

        val myPeerInfo = AdbPairingCodec.encodePeerInfo(publicKeyLine)
        val encryptedPeerInfo = cipher.encrypt(myPeerInfo)
        try {
            AdbPairingCodec.writePacket(
                outputStream,
                AdbPairingCodec.Packet(
                    AdbPairingCodec.PROTOCOL_VERSION,
                    AdbPairingCodec.PACKET_TYPE_PEER_INFO,
                    encryptedPeerInfo
                )
            )
        } catch (e: IOException) {
            val alert = tlsAlertProvider()
            val suffix = if (alert != null) " [$alert]" else ""
            return PairingResult.InvalidCodeOrRejected(
                "Device closed session while sending PeerInfo (${e.message ?: "TLS close"})$suffix"
            )
        }

        val serverPeerPacket = try {
            AdbPairingCodec.readPacket(inputStream)
        } catch (_: EOFException) {
            val alert = tlsAlertProvider()
            val suffix = if (alert != null) " [$alert]" else ""
            return PairingResult.InvalidCodeOrRejected(
                AppText.get(R.string.adb_pair_wrong_code) + suffix
            )
        } catch (e: IOException) {
            val alert = tlsAlertProvider()
            val suffix = if (alert != null) " [$alert]" else ""
            // When PeerInfo validation fails because of a wrong code, adbd closes the TLS session (close_notify / RST) before replying.
            return PairingResult.InvalidCodeOrRejected(
                AppText.get(R.string.adb_pair_wrong_code_closed, e.message ?: "TLS close") + suffix
            )
        }
        if (serverPeerPacket.version != AdbPairingCodec.PROTOCOL_VERSION ||
            serverPeerPacket.type != AdbPairingCodec.PACKET_TYPE_PEER_INFO
        ) {
            return PairingResult.InvalidCodeOrRejected(
                AppText.get(R.string.adb_pair_peer_rejected)
            )
        }

        val decryptedPeer = try {
            cipher.decrypt(serverPeerPacket.payload)
        } catch (_: AEADBadTagException) {
            return PairingResult.InvalidCodeOrRejected(
                AppText.get(R.string.adb_pair_crypto_failed)
            )
        } catch (e: Exception) {
            return PairingResult.InvalidCodeOrRejected(
                AppText.get(R.string.adb_pair_bad_response, e.message ?: "")
            )
        }

        if (decryptedPeer.size != AdbPairingCodec.PEER_INFO_SIZE) {
            return PairingResult.TransportError(
                message = AppText.get(R.string.adb_pair_bad_size, decryptedPeer.size),
                isConnectFailure = false,
                stage = "peer_info"
            )
        }

        return PairingResult.Success(publicKeyLine)
    }
}
