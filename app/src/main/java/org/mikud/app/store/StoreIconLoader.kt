package org.mikud.app.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.mikud.app.mdm.DefaultStoreCatalog.Category
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Memory + 7-day disk cache loader for real app icons (installed package icons or public mirrors:
 * Aptoide, APKPure, F-Droid / IzzyOnDroid), with graceful gradient category fallback.
 */
object StoreIconLoader {

    private const val CACHE_DIR = "mikud_store_icons"
    private const val DISK_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    private const val RETRY_AFTER_MS = 2L * 60L * 1000L
    private const val TARGET_PX = 144

    private val memory = LruCache<String, ImageBitmap>(180)
    private val failedAt = ConcurrentHashMap<String, Long>()
    private val netSemaphore = Semaphore(4)

    fun getMemoryCached(packageName: String): ImageBitmap? = memory.get(packageName)

    fun evictMemory(packageName: String) {
        memory.remove(packageName)
        failedAt.remove(packageName)
    }

    suspend fun loadIcon(
        context: Context,
        packageName: String,
        isInstalled: Boolean,
        knownIconUrl: String? = null,
        allowNetwork: Boolean = true
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        memory.get(packageName)?.let { return@withContext it }

        // 1. Installed app icon directly from PackageManager
        if (isInstalled) {
            val installedBmp = loadInstalledIcon(context, packageName)
            if (installedBmp != null) {
                val img = installedBmp.asImageBitmap()
                memory.put(packageName, img)
                return@withContext img
            }
        }

        // 2. Local cached icon from LocalStoreApkRepository (uploaded APK or allow-only icon)
        val localIconFile = try {
            LocalStoreApkRepository.getLocalIconFile(context, packageName)
        } catch (_: Throwable) {
            null
        }
        if (localIconFile != null) {
            val localBmp = try { decodeSampled(localIconFile.readBytes(), TARGET_PX) } catch (_: Throwable) { null }
            if (localBmp != null) {
                val img = localBmp.asImageBitmap()
                memory.put(packageName, img)
                return@withContext img
            }
        }

        // 3. Persistent 7-day disk cache
        val dir = File(context.cacheDir, CACHE_DIR)
        val file = File(dir, sha256(packageName) + ".bin")
        if (file.isFile && System.currentTimeMillis() - file.lastModified() in 0..DISK_TTL_MS) {
            val cached = try { decodeSampled(file.readBytes(), TARGET_PX) } catch (_: Throwable) { null }
            if (cached != null) {
                val img = cached.asImageBitmap()
                memory.put(packageName, img)
                return@withContext img
            } else {
                try { file.delete() } catch (_: Throwable) { }
            }
        }

        if (!allowNetwork) return@withContext null

        val lastFail = failedAt[packageName]
        if (lastFail != null && System.currentTimeMillis() - lastFail in 0..RETRY_AFTER_MS) {
            return@withContext null
        }

        // 3. Public mirrors (bounded concurrency)
        netSemaphore.withPermit {
            memory.get(packageName)?.let { return@withPermit it }
            val url = knownIconUrl?.takeIf { PublicStorePolicy.validateIconUrl(it) }
                ?: PublicStoreClient.fetchIconUrlFromPublicMirrors(context, packageName)
            val bytes = if (!url.isNullOrBlank()) PublicStoreClient.downloadIconBytes(url) else null
            val bmp = bytes?.let { decodeSampled(it, TARGET_PX) }
            if (bmp != null) {
                try {
                    if (!dir.exists()) dir.mkdirs()
                    val tmp = File(dir, file.name + ".tmp")
                    tmp.writeBytes(bytes)
                    if (!tmp.renameTo(file)) tmp.delete()
                } catch (_: Throwable) { }
                val img = bmp.asImageBitmap()
                memory.put(packageName, img)
                failedAt.remove(packageName)
                img
            } else {
                failedAt[packageName] = System.currentTimeMillis()
                null
            }
        }
    }

    private fun loadInstalledIcon(context: Context, packageName: String): Bitmap? = try {
        val drawable = context.packageManager.getApplicationIcon(packageName)
        drawableToBitmap(drawable, TARGET_PX)
    } catch (_: Throwable) {
        null
    }

    private fun drawableToBitmap(drawable: Drawable, maxPx: Int): Bitmap? = try {
        if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            drawable.bitmap
        } else {
            val w = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(maxPx) ?: maxPx
            val h = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(maxPx) ?: maxPx
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bmp
        }
    } catch (_: Throwable) {
        null
    }

    private fun decodeSampled(bytes: ByteArray, targetPx: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetPx && bounds.outHeight / (sample * 2) >= targetPx) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    } catch (_: Throwable) {
        null
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            if (v < 16) sb.append('0')
            sb.append(Integer.toHexString(v))
        }
        return sb.toString()
    }
}

private val ICON_GRADIENTS = listOf(
    Color(0xFF0284C7) to Color(0xFF0369A1),
    Color(0xFF0D9488) to Color(0xFF0F766E),
    Color(0xFF4F46E5) to Color(0xFF4338CA),
    Color(0xFF7C3AED) to Color(0xFF6D28D9),
    Color(0xFF059669) to Color(0xFF047857),
    Color(0xFFD97706) to Color(0xFFB45309),
    Color(0xFF2563EB) to Color(0xFF1D4ED8),
    Color(0xFF0891B2) to Color(0xFF0E7490)
)

private fun categoryIcon(category: Category): ImageVector = when (category) {
    Category.TRANSPORT -> Icons.Rounded.DirectionsCar
    Category.BANKING -> Icons.Rounded.AccountBalance
    Category.HEALTH -> Icons.Rounded.LocalHospital
    Category.GOVERNMENT -> Icons.Rounded.Gavel
    Category.JEWISH -> Icons.Rounded.AutoStories
    Category.UTILITIES -> Icons.Rounded.Build
    Category.WORK -> Icons.Rounded.Work
    Category.MEDIA -> Icons.Rounded.MusicNote
    Category.SHOPPING -> Icons.Rounded.ShoppingCart
    Category.MESSAGING -> Icons.AutoMirrored.Rounded.Chat
    Category.ARGENTINA -> Icons.Rounded.Public
}

@Composable
fun StoreAppIcon(
    packageName: String,
    label: String,
    category: Category,
    isInstalled: Boolean = false,
    iconUrl: String? = null,
    allowNetwork: Boolean = true,
    size: Dp = 52.dp,
    cornerRadius: Dp = 15.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var bitmap by remember(packageName) { mutableStateOf(StoreIconLoader.getMemoryCached(packageName)) }

    LaunchedEffect(packageName, isInstalled, iconUrl, allowNetwork) {
        if (bitmap == null || (isInstalled && iconUrl.isNullOrBlank())) {
            val loaded = StoreIconLoader.loadIcon(
                context = context,
                packageName = packageName,
                isInstalled = isInstalled,
                knownIconUrl = iconUrl,
                allowNetwork = allowNetwork
            )
            if (loaded != null) bitmap = loaded
        }
    }

    val pair = remember(packageName) {
        val h = packageName.hashCode()
        val idx = ((h % ICON_GRADIENTS.size) + ICON_GRADIENTS.size) % ICON_GRADIENTS.size
        ICON_GRADIENTS[idx]
    }
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .border(0.6.dp, Color.Black.copy(alpha = 0.08f), shape),
        contentAlignment = Alignment.Center
    ) {
        Crossfade(targetState = bitmap, label = "storeIcon") { bmp ->
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(pair.first, pair.second))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(category),
                        contentDescription = label,
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.48f)
                    )
                }
            }
        }
    }
}
