package org.mikud.app.provisioning.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.mikud.app.diag.DiagLog
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/**
 * Discovers, through mDNS (`NsdManager`), the local Wireless debugging services
 * (`_adb-tls-pairing._tcp` and `_adb-tls-connect._tcp`) introduced in Android 11 (API 30).
 *
 * - Uses a **shared global queue** for `resolveService` with retry on `FAILURE_ALREADY_ACTIVE`
 *   (on Android 11–13 the system resolver is single-flight process-wide).
 * - Strictly filters against this device's own network addresses so Mikud never targets another
 *   phone on the same Wi-Fi.
 * - Optionally verifies (`requireListening = true`) that the resolved port is still bound via
 *   `ServerSocket.bind` (`reuseAddress = false`), discarding stale ports cached by `mdnsd`
 *   without opening a TCP connection against `adbd`'s pairing server.
 */
object WirelessDebugLocator {

    private const val TAG = "WirelessAdb"
    const val SERVICE_TYPE_PAIRING = "_adb-tls-pairing._tcp"
    const val SERVICE_TYPE_CONNECT = "_adb-tls-connect._tcp"

    private const val MAX_RESOLVE_QUEUE = 24
    private const val MAX_RESOLVE_ATTEMPTS = 4
    private val RETRY_DELAYS_MS = longArrayOf(150L, 300L, 500L, 800L)

    private data class ResolveRequest(
        val nsdManager: NsdManager,
        val serviceInfo: NsdServiceInfo,
        val serviceType: String,
        val requireListening: Boolean,
        val stopped: AtomicBoolean,
        val attempt: Int,
        val onResolved: (DiscoveredService) -> Unit
    )

    private val resolveLock = Any()
    private val resolveQueue = ArrayDeque<ResolveRequest>()
    private var resolveInFlight = false
    private val retryScheduler = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "Mikud-NsdRetry").apply { isDaemon = true }
    }

    data class DiscoveredService(
        val serviceName: String,
        val serviceType: String,
        val host: String,
        val port: Int,
        val resolvedAtMs: Long = System.currentTimeMillis()
    )

    fun isSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt >= Build.VERSION_CODES.R

    /**
     * Checks whether [port] is actively bound (listening) on this device without opening a TCP
     * connection that could disturb `adbd`'s ephemeral pairing dialog.
     */
    internal fun isLocalPortListening(host: String?, port: Int): Boolean {
        if (port !in 1..65535) return false
        if (isBindRejectedOnAddress("127.0.0.1", port)) return true
        if (isBindRejectedOnAddress("::1", port)) return true
        val norm = normalizeIpHost(host)
        if (norm != null && norm != "127.0.0.1" && norm != "::1") {
            if (isBindRejectedOnAddress(norm, port)) return true
        }
        return false
    }

    private fun isBindRejectedOnAddress(addr: String, port: Int): Boolean {
        return try {
            ServerSocket().use { ss ->
                ss.reuseAddress = false
                ss.bind(InetSocketAddress(addr, port), 1)
                false
            }
        } catch (e: IOException) {
            val msg = (e.message ?: "").lowercase(Locale.ROOT)
            when {
                msg.contains("eaddrinuse") || msg.contains("already in use") -> true
                msg.contains("eaddrnotavail") || msg.contains("cannot assign") -> false
                msg.contains("eacces") || msg.contains("permission denied") -> true
                else -> true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun enqueueResolve(req: ResolveRequest) {
        if (req.stopped.get()) return
        synchronized(resolveLock) {
            if (resolveQueue.size < MAX_RESOLVE_QUEUE) {
                resolveQueue.addLast(req)
            }
        }
        pumpGlobalResolveQueue()
    }

    private fun scheduleRetry(req: ResolveRequest, errorCode: Int) {
        if (req.stopped.get() || req.attempt >= MAX_RESOLVE_ATTEMPTS) return
        val delayIdx = (req.attempt - 1).coerceIn(0, RETRY_DELAYS_MS.lastIndex)
        val delayMs = RETRY_DELAYS_MS[delayIdx]
        try {
            retryScheduler.schedule(
                {
                    if (!req.stopped.get()) {
                        enqueueResolve(req.copy(attempt = req.attempt + 1))
                    }
                },
                delayMs,
                TimeUnit.MILLISECONDS
            )
        } catch (_: Exception) {
            DiagLog.w(TAG, "Could not reschedule resolveService (${req.serviceType}, err=$errorCode)")
        }
    }

    private fun pumpGlobalResolveQueue() {
        val nextReq: ResolveRequest?
        synchronized(resolveLock) {
            if (resolveInFlight) return
            var found: ResolveRequest? = null
            while (resolveQueue.isNotEmpty()) {
                val cand = resolveQueue.removeFirst()
                if (!cand.stopped.get()) {
                    resolveInFlight = true
                    found = cand
                    break
                }
            }
            nextReq = found
        }
        processResolveRequest(nextReq ?: return)
    }

    private fun processResolveRequest(req: ResolveRequest) {
        if (req.stopped.get()) {
            finishResolveSlot()
            return
        }
        try {
            @Suppress("DEPRECATION")
            req.nsdManager.resolveService(
                req.serviceInfo,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        finishResolveSlot()
                        if (req.stopped.get()) return
                        // On Android 11–13 FAILURE_ALREADY_ACTIVE (3) occurs when another resolveService ran concurrently.
                        if (errorCode == NsdManager.FAILURE_ALREADY_ACTIVE || req.attempt < MAX_RESOLVE_ATTEMPTS) {
                            scheduleRetry(req, errorCode)
                        } else {
                            DiagLog.w(
                                TAG,
                                "resolveService failed (${req.serviceType}/${serviceInfo.serviceName}, err=$errorCode)"
                            )
                        }
                    }

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        finishResolveSlot()
                        if (req.stopped.get()) return
                        val port = serviceInfo.port
                        val addresses = extractAddresses(serviceInfo)
                        val localHosts = localDeviceAddresses()
                        val matchingAddr = findLocalMatchingAddress(addresses, localHosts)
                        if (port !in 1..65535 || matchingAddr == null) {
                            return
                        }
                        if (req.requireListening && !isLocalPortListening(matchingAddr, port)) {
                            DiagLog.i(
                                TAG,
                                "mDNS stale port ignored (${req.serviceType}/${serviceInfo.serviceName} $matchingAddr:$port)"
                            )
                            return
                        }
                        val discovered = DiscoveredService(
                            serviceName = serviceInfo.serviceName ?: "",
                            serviceType = req.serviceType,
                            host = matchingAddr,
                            port = port,
                            resolvedAtMs = System.currentTimeMillis()
                        )
                        DiagLog.i(
                            TAG,
                            "mDNS resolved (${req.serviceType}/${discovered.serviceName} $matchingAddr:$port)"
                        )
                        req.onResolved(discovered)
                    }
                }
            )
        } catch (e: Exception) {
            finishResolveSlot()
            DiagLog.w(TAG, "resolveService threw (${req.serviceType}): ${e.message}")
            scheduleRetry(req, -1)
        }
    }

    private fun finishResolveSlot() {
        val nextReq: ResolveRequest?
        synchronized(resolveLock) {
            resolveInFlight = false
            var found: ResolveRequest? = null
            while (resolveQueue.isNotEmpty()) {
                val cand = resolveQueue.removeFirst()
                if (!cand.stopped.get()) {
                    resolveInFlight = true
                    found = cand
                    break
                }
            }
            nextReq = found
        }
        if (nextReq != null) {
            processResolveRequest(nextReq)
        }
    }

    /**
     * Starts continuous mDNS discovery for [serviceType], calling [onResolved] when a service
     * that belongs to this same device appears, and [onLost] when it disappears.
     */
    fun startDiscovery(
        context: Context,
        serviceType: String,
        onResolved: (DiscoveredService) -> Unit,
        onLost: (String) -> Unit = {},
        onFailure: (String) -> Unit = {},
        requireListening: Boolean = true
    ): Closeable {
        if (!isSupported()) {
            onFailure("Wireless debugging mDNS requires Android 11 or higher.")
            return Closeable { }
        }
        val nsdManager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        if (nsdManager == null) {
            onFailure("NsdManager is not available on this device.")
            return Closeable { }
        }

        val stopped = AtomicBoolean(false)

        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (stopped.get()) return
                enqueueResolve(
                    ResolveRequest(
                        nsdManager = nsdManager,
                        serviceInfo = serviceInfo,
                        serviceType = serviceType,
                        requireListening = requireListening,
                        stopped = stopped,
                        attempt = 1,
                        onResolved = onResolved
                    )
                )
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                if (!stopped.get()) {
                    onLost(serviceInfo.serviceName ?: "")
                }
            }

            override fun onDiscoveryStopped(regType: String) = Unit

            override fun onStartDiscoveryFailed(regType: String, errorCode: Int) {
                if (stopped.compareAndSet(false, true)) {
                    val msg = "Could not start the mDNS search ($regType, code $errorCode)."
                    DiagLog.w(TAG, msg)
                    onFailure(msg)
                }
            }

            override fun onStopDiscoveryFailed(regType: String, errorCode: Int) {
                stopped.set(true)
            }
        }

        try {
            nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        } catch (e: Exception) {
            stopped.set(true)
            val msg = "Error starting mDNS discovery: ${e.message}"
            DiagLog.w(TAG, msg, e)
            onFailure(msg)
            return Closeable { }
        }

        return Closeable {
            if (stopped.compareAndSet(false, true)) {
                synchronized(resolveLock) {
                    resolveQueue.removeAll { it.stopped === stopped }
                }
                try {
                    nsdManager.stopServiceDiscovery(discoveryListener)
                } catch (_: Exception) {
                }
            }
        }
    }

    /** Waits up to [timeoutMs] for the first valid local service of type [serviceType]. */
    suspend fun discoverFirstLocalService(
        context: Context,
        serviceType: String,
        timeoutMs: Long = 10_000L,
        requireListening: Boolean = true
    ): DiscoveredService? = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            val completed = AtomicBoolean(false)
            val closed = AtomicBoolean(false)
            val sessionRef = AtomicReference<Closeable?>(null)
            fun closeSession() {
                if (closed.compareAndSet(false, true)) {
                    try {
                        sessionRef.get()?.close()
                    } catch (_: Exception) {
                    }
                }
            }
            val created = startDiscovery(
                context = context,
                serviceType = serviceType,
                requireListening = requireListening,
                onResolved = { found ->
                    if (completed.compareAndSet(false, true)) {
                        closeSession()
                        if (cont.isActive) cont.resume(found)
                    }
                },
                onFailure = {
                    if (completed.compareAndSet(false, true)) {
                        closeSession()
                        if (cont.isActive) cont.resume(null)
                    }
                }
            )
            sessionRef.set(created)
            if (completed.get()) {
                closeSession()
            }
            cont.invokeOnCancellation {
                completed.set(true)
                closeSession()
            }
        }
    }

    private fun extractAddresses(serviceInfo: NsdServiceInfo): List<InetAddress> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val multi = serviceInfo.hostAddresses
            if (multi.isNotEmpty()) return multi
        }
        @Suppress("DEPRECATION")
        val legacy = serviceInfo.host
        return if (legacy != null) listOf(legacy) else emptyList()
    }

    internal fun findLocalMatchingAddress(
        candidates: List<InetAddress>,
        localHosts: Set<String>
    ): String? {
        // Prefer IPv4 or loopback first when the daemon listens dual-stack, avoiding fragile IPv6 zones.
        val sorted = candidates.sortedBy { if (it.address.size == 4) 0 else 1 }
        for (addr in sorted) {
            val normalized = normalizeIpHost(addr.hostAddress) ?: continue
            if (addr.isLoopbackAddress || normalized in localHosts) {
                return normalized
            }
        }
        return null
    }

    internal fun matchesLocalAddress(
        candidateHosts: Collection<String>,
        localHosts: Set<String>
    ): Boolean {
        return candidateHosts.any { raw ->
            val norm = normalizeIpHost(raw) ?: return@any false
            norm == "127.0.0.1" || norm == "::1" || norm in localHosts
        }
    }

    internal fun normalizeIpHost(rawHost: String?): String? {
        if (rawHost.isNullOrBlank()) return null
        val cleaned = rawHost
            .trim()
            .removePrefix("[")
            .removeSuffix("]")
            .substringBefore('%')
            .lowercase(Locale.ROOT)
        return cleaned.ifEmpty { null }
    }

    internal fun localDeviceAddresses(): Set<String> {
        val out = linkedSetOf("127.0.0.1", "::1")
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return out
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    normalizeIpHost(addrs.nextElement().hostAddress)?.let { out.add(it) }
                }
            }
        } catch (_: Exception) {
        }
        return out
    }
}
