package org.mikud.app.ui.dashboard

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.mikud.app.R
import org.mikud.app.mdm.AppController
import org.mikud.app.mdm.CookidooMediaPolicy
import org.mikud.app.mdm.MyHeritageMediaPolicy
import org.mikud.app.mdm.PerAppInternetBlockPolicy
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.mdm.ShopAppsNoImagesPolicy
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudFilterChip
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.MikudSwitchRow
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudTextFieldColors

private enum class AppBlockFilter { ALL, ACTIVE, INSTALLED, NO_IMAGES, OFFLINE }

private data class AppBlockToggle(
    val label: String,
    val subtitle: String? = null,
    val checked: Boolean,
    val onToggle: (Boolean) -> Boolean
)

private data class AppBlockCardModel(
    val id: String,
    val title: String,
    val summary: String,
    val note: String? = null,
    val packages: List<String>,
    val icon: ImageVector,
    val iconTint: Color,
    val isNoImages: Boolean = false,
    val isOffline: Boolean = false,
    val showAllFilesButton: Boolean = false,
    val toggles: List<AppBlockToggle>
) {
    val activeCount: Int get() = toggles.count { it.checked }
    val isAnyActive: Boolean get() = activeCount > 0
}

/**
 * Dedicated per-app protection screen modeled after modern App Blocks UX, adapted cleanly
 * for Mikud's Material You design, HE/EN languages, and international/kosher scope.
 */
@Composable
fun AppBlocksTabContent(context: Context) {
    val mk = mikudColors()
    val policyManager = remember { PolicyManager(context) }
    val appController = remember { AppController(context) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(AppBlockFilter.ALL) }
    var expandedIds by rememberSaveable { mutableStateOf(setOf("whatsapp", "maps")) }

    val iconCache = remember { mutableStateMapOf<String, ImageBitmap?>() }
    val installedSet = remember { mutableStateMapOf<String, Boolean>() }

    fun togglePackageSuspend(pkg: String, suspend: Boolean): Boolean {
        val ok = appController.suspendApp(pkg, suspend)
        if (suspend && policyManager.isHideSuspendedApps()) {
            appController.hideApp(pkg, true)
        } else if (!suspend) {
            appController.hideApp(pkg, false)
        }
        refreshKey++
        return ok
    }

    fun isPkgBlocked(pkg: String): Boolean = try {
        appController.isAppSuspended(pkg) || appController.isAppHidden(pkg)
    } catch (_: Throwable) {
        false
    }

    fun openAllFilesPermission() {
        DashboardActivity.isLaunchingInternalFlow = true
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + context.packageName)
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        } catch (_: Throwable) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Throwable) {
                DashboardActivity.isLaunchingInternalFlow = false
            }
        }
    }

    val cards = remember(refreshKey) {
        val waVideoOn = policyManager.isWhatsAppBlockVideoGifEnabled()
        val needsStorage = waVideoOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()
        listOf(
            AppBlockCardModel(
                id = "whatsapp",
                title = context.getString(R.string.ab_whatsapp_title),
                summary = context.getString(R.string.ab_whatsapp_summary),
                packages = listOf("com.whatsapp", "com.whatsapp.w4b"),
                icon = Icons.AutoMirrored.Rounded.Chat,
                iconTint = Color(0xFF16A34A),
                isNoImages = true,
                showAllFilesButton = needsStorage,
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_block_status_whatsapp),
                        checked = policyManager.isWhatsAppBlockStatusEnabled(),
                        onToggle = { policyManager.setWhatsAppBlockStatus(it); refreshKey++; true }
                    ),
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_block_channels_whatsapp),
                        checked = policyManager.isWhatsAppBlockChannelsEnabled(),
                        onToggle = { policyManager.setWhatsAppBlockChannels(it); refreshKey++; true }
                    ),
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_block_media_whatsapp),
                        checked = policyManager.isWhatsAppBlockMediaEnabled(),
                        onToggle = { policyManager.setWhatsAppBlockMedia(it).also { refreshKey++ } }
                    ),
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_block_video_gif_whatsapp),
                        subtitle = context.getString(R.string.ab_whatsapp_video_sub),
                        checked = waVideoOn,
                        onToggle = {
                            val ok = policyManager.setWhatsAppBlockVideoGif(it)
                            if (it && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
                                openAllFilesPermission()
                            }
                            refreshKey++
                            ok
                        }
                    ),
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_block_external_video_intents),
                        checked = policyManager.isWhatsAppBlockExternalVideoIntentsEnabled(),
                        onToggle = { policyManager.setWhatsAppBlockExternalVideoIntents(it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "maps",
                title = context.getString(R.string.ab_maps_title),
                summary = context.getString(R.string.ab_maps_summary),
                note = context.getString(R.string.ab_maps_cache_tip),
                packages = listOf("com.google.android.apps.maps"),
                icon = Icons.Rounded.Map,
                iconTint = Color(0xFF0284C7),
                isNoImages = true,
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_block_media_maps),
                        subtitle = context.getString(R.string.ab_maps_hosts_sub),
                        checked = policyManager.isMapsBlockMediaEnabled(),
                        onToggle = { policyManager.setMapsBlockMedia(it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "spotify",
                title = context.getString(R.string.ab_spotify_title),
                summary = context.getString(R.string.ab_spotify_summary),
                packages = listOf("com.spotify.music"),
                icon = Icons.Rounded.MusicNote,
                iconTint = Color(0xFF059669),
                isNoImages = true,
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_block_media_spotify),
                        checked = policyManager.isSpotifyBlockMediaEnabled(),
                        onToggle = { policyManager.setSpotifyBlockMedia(it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "shein",
                title = "SHEIN",
                summary = context.getString(R.string.ab_shop_no_images_summary),
                packages = listOf("com.zzkko"),
                icon = Icons.Rounded.ShoppingBag,
                iconTint = Color(0xFF334155),
                isNoImages = true,
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_block_media_shein),
                        checked = policyManager.isSheinImagesBlocked(),
                        onToggle = { policyManager.setSheinImagesBlocked(it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "aliexpress",
                title = "AliExpress",
                summary = context.getString(R.string.ab_shop_no_images_summary),
                packages = listOf("com.alibaba.aliexpresshd"),
                icon = Icons.Rounded.ShoppingCart,
                iconTint = Color(0xFFEA580C),
                isNoImages = true,
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_block_media_aliexpress),
                        checked = policyManager.isAliExpressImagesBlocked(),
                        onToggle = { policyManager.setAliExpressImagesBlocked(it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "cookidoo",
                title = "Cookidoo",
                summary = context.getString(R.string.ab_cookidoo_summary),
                packages = listOf(CookidooMediaPolicy.PACKAGE_NAME),
                icon = Icons.Rounded.Restaurant,
                iconTint = Color(0xFF15803D),
                isNoImages = true,
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ab_cookidoo_toggle),
                        checked = policyManager.isCookidooImagesBlocked(),
                        onToggle = { policyManager.setCookidooImagesBlocked(it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "myheritage",
                title = "MyHeritage",
                summary = context.getString(R.string.ab_myheritage_summary),
                packages = listOf(MyHeritageMediaPolicy.PACKAGE_NAME),
                icon = Icons.Rounded.FamilyRestroom,
                iconTint = Color(0xFF0E7490),
                isNoImages = true,
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ab_myheritage_toggle),
                        checked = policyManager.isMyHeritageImagesBlocked(),
                        onToggle = { policyManager.setMyHeritageImagesBlocked(it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "inshot",
                title = "InShot",
                summary = context.getString(R.string.ab_inshot_summary),
                packages = listOf(PerAppInternetBlockPolicy.INSHOT),
                icon = Icons.Rounded.MovieFilter,
                iconTint = Color(0xFFE11D48),
                isOffline = true,
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ab_offline_mode_toggle),
                        checked = policyManager.isPerAppInternetBlocked(PerAppInternetBlockPolicy.INSHOT),
                        onToggle = { policyManager.setPerAppInternetBlocked(PerAppInternetBlockPolicy.INSHOT, it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "pulsar",
                title = "Pulsar Music",
                summary = context.getString(R.string.ab_pulsar_summary),
                packages = listOf(PerAppInternetBlockPolicy.PULSAR_FREE, PerAppInternetBlockPolicy.PULSAR_PRO),
                icon = Icons.Rounded.MusicNote,
                iconTint = Color(0xFF4F46E5),
                isOffline = true,
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ab_offline_mode_toggle),
                        checked = policyManager.isPerAppInternetBlocked(PerAppInternetBlockPolicy.PULSAR_FREE),
                        onToggle = {
                            val ok1 = policyManager.setPerAppInternetBlocked(PerAppInternetBlockPolicy.PULSAR_FREE, it)
                            val ok2 = policyManager.setPerAppInternetBlocked(PerAppInternetBlockPolicy.PULSAR_PRO, it)
                            refreshKey++
                            ok1 || ok2
                        }
                    )
                )
            ),
            AppBlockCardModel(
                id = "subway",
                title = "Subway Surfers",
                summary = context.getString(R.string.ab_subway_summary),
                packages = listOf(PerAppInternetBlockPolicy.SUBWAY_SURFERS),
                icon = Icons.Rounded.SportsEsports,
                iconTint = Color(0xFFD97706),
                isOffline = true,
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ab_offline_mode_toggle),
                        checked = policyManager.isPerAppInternetBlocked(PerAppInternetBlockPolicy.SUBWAY_SURFERS),
                        onToggle = { policyManager.setPerAppInternetBlocked(PerAppInternetBlockPolicy.SUBWAY_SURFERS, it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "galaxy_themes",
                title = context.getString(R.string.ab_galaxy_themes_title),
                summary = context.getString(R.string.ab_galaxy_themes_summary),
                packages = listOf("com.samsung.android.themestore"),
                icon = Icons.Rounded.Palette,
                iconTint = Color(0xFF7C3AED),
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ab_suspend_app_toggle),
                        checked = isPkgBlocked("com.samsung.android.themestore"),
                        onToggle = { togglePackageSuspend("com.samsung.android.themestore", it) }
                    )
                )
            ),
            AppBlockCardModel(
                id = "canva",
                title = "Canva",
                summary = context.getString(R.string.ab_canva_summary),
                packages = listOf("com.canva.editor"),
                icon = Icons.Rounded.Brush,
                iconTint = Color(0xFF0891B2),
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ab_suspend_app_toggle),
                        checked = isPkgBlocked("com.canva.editor"),
                        onToggle = { togglePackageSuspend("com.canva.editor", it) }
                    )
                )
            ),
            AppBlockCardModel(
                id = "browsers",
                title = context.getString(R.string.ab_browsers_title),
                summary = context.getString(R.string.ab_browsers_summary),
                packages = listOf("com.android.chrome"),
                icon = Icons.Rounded.PublicOff,
                iconTint = Color(0xFFDC2626),
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_disable_web_browsers_chrome_firefox),
                        checked = policyManager.areBrowsersSuspended(),
                        onToggle = { policyManager.setBrowsersSuspended(it).also { refreshKey++ } }
                    ),
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_chrome_safe_policy),
                        checked = policyManager.isChromePolicyEnabled(),
                        onToggle = { policyManager.setChromePolicyEnabled(it).also { refreshKey++ } }
                    ),
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_embedded_browser_detector_iab),
                        checked = policyManager.isEmbeddedBrowserFinderEnabled(),
                        onToggle = { policyManager.setEmbeddedBrowserFinder(it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "play_store",
                title = "Google Play Store",
                summary = context.getString(R.string.ab_play_summary),
                packages = listOf("com.android.vending"),
                icon = Icons.Rounded.Storefront,
                iconTint = Color(0xFF0284C7),
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ab_suspend_app_toggle),
                        checked = isPkgBlocked("com.android.vending"),
                        onToggle = { togglePackageSuspend("com.android.vending", it) }
                    ),
                    AppBlockToggle(
                        label = context.getString(R.string.ab_play_open_no_images_toggle),
                        checked = policyManager.isPlayStoreOpenNoImagesEnabled(),
                        onToggle = { policyManager.setPlayStoreOpenNoImages(it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "messages",
                title = context.getString(R.string.ab_messages_title),
                summary = context.getString(R.string.ab_messages_summary),
                packages = listOf("com.google.android.apps.messaging"),
                icon = Icons.AutoMirrored.Rounded.Chat,
                iconTint = Color(0xFF2563EB),
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_block_gemini_in_messages),
                        checked = policyManager.isGeminiMessagesBlocked(),
                        onToggle = { policyManager.setGeminiMessagesBlocked(it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "contacts",
                title = context.getString(R.string.ab_contacts_title),
                summary = context.getString(R.string.ab_contacts_summary),
                packages = listOf("com.google.android.contacts"),
                icon = Icons.Rounded.Contacts,
                iconTint = Color(0xFF0F766E),
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ab_contacts_photo_toggle),
                        checked = policyManager.isContactPhotoPickerBlocked(),
                        onToggle = { policyManager.setContactPhotoPickerBlocked(it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "gifs",
                title = context.getString(R.string.ab_gifs_title),
                summary = context.getString(R.string.ab_gifs_summary),
                packages = listOf("com.google.android.inputmethod.latin"),
                icon = Icons.Rounded.GifBox,
                iconTint = Color(0xFF9333EA),
                isNoImages = true,
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_block_gifs_and_stickers_in),
                        checked = policyManager.isGifsBlocked(),
                        onToggle = { policyManager.setGifsBlocked(it).also { refreshKey++ } }
                    )
                )
            ),
            AppBlockCardModel(
                id = "google_ai",
                title = context.getString(R.string.ab_google_ai_title),
                summary = context.getString(R.string.ab_google_ai_summary),
                packages = listOf("com.google.android.googlequicksearchbox"),
                icon = Icons.Rounded.AutoAwesome,
                iconTint = Color(0xFF6366F1),
                toggles = listOf(
                    AppBlockToggle(
                        label = context.getString(R.string.ui_dash_block_assistant),
                        checked = policyManager.isBlockAssistantEnabled(),
                        onToggle = { policyManager.setBlockAssistant(it).also { refreshKey++ } }
                    ),
                    AppBlockToggle(
                        label = context.getString(R.string.ab_google_account_web_toggle),
                        checked = policyManager.isGoogleAccountWebBlocked(),
                        onToggle = { policyManager.setGoogleAccountWebBlocked(it).also { refreshKey++ } }
                    )
                )
            )
        )
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val allPkgs = cards.flatMap { it.packages }.distinct()
            val instMap = HashMap<String, Boolean>(allPkgs.size)
            val bmpMap = HashMap<String, ImageBitmap?>(allPkgs.size)
            for (pkg in allPkgs) {
                val installed = try {
                    pm.getPackageInfo(pkg, 0)
                    true
                } catch (_: Throwable) {
                    false
                }
                instMap[pkg] = installed
                if (installed) {
                    bmpMap[pkg] = try {
                        val d = pm.getApplicationIcon(pkg)
                        toBitmap(d)?.asImageBitmap()
                    } catch (_: Throwable) {
                        null
                    }
                }
            }
            withContext(Dispatchers.Main) {
                installedSet.putAll(instMap)
                iconCache.putAll(bmpMap)
            }
        }
    }

    val activeRuleCount = remember(cards) { cards.count { it.isAnyActive } }
    val filteredCards = remember(cards, query, filter, installedSet.toMap()) {
        val q = query.trim().lowercase()
        cards.filter { card ->
            val anyInstalled = card.packages.any { installedSet[it] == true }
            val matchesFilter = when (filter) {
                AppBlockFilter.ALL -> true
                AppBlockFilter.ACTIVE -> card.isAnyActive
                AppBlockFilter.INSTALLED -> anyInstalled
                AppBlockFilter.NO_IMAGES -> card.isNoImages
                AppBlockFilter.OFFLINE -> card.isOffline
            }
            val matchesQuery = q.isEmpty() ||
                card.title.lowercase().contains(q) ||
                card.summary.lowercase().contains(q) ||
                card.packages.any { it.lowercase().contains(q) }
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                color = mk.accSoft,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MikudIconBadge(
                        icon = Icons.Rounded.Security,
                        tint = mk.accText,
                        containerColor = mk.surface.copy(alpha = if (mk.isDark) 0.25f else 0.8f),
                        size = 40.dp,
                        cornerRadius = 14.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ab_header_title),
                            color = mk.accText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = stringResource(R.string.ab_header_sub),
                            color = mk.accText.copy(alpha = 0.8f),
                            fontSize = 12.sp
                        )
                    }
                    MikudStatusPill(
                        text = "$activeRuleCount/${cards.size}",
                        containerColor = mk.acc,
                        contentColor = mk.onAcc
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.ab_search_hint), fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = mk.muted) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = mk.muted)
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = mikudTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MikudFilterChip(stringResource(R.string.ab_filter_all), filter == AppBlockFilter.ALL, { filter = AppBlockFilter.ALL })
                MikudFilterChip(stringResource(R.string.ab_filter_active), filter == AppBlockFilter.ACTIVE, { filter = AppBlockFilter.ACTIVE })
                MikudFilterChip(stringResource(R.string.ab_filter_installed), filter == AppBlockFilter.INSTALLED, { filter = AppBlockFilter.INSTALLED })
                MikudFilterChip(stringResource(R.string.ab_filter_no_images), filter == AppBlockFilter.NO_IMAGES, { filter = AppBlockFilter.NO_IMAGES })
                MikudFilterChip(stringResource(R.string.ab_filter_offline), filter == AppBlockFilter.OFFLINE, { filter = AppBlockFilter.OFFLINE })
            }
        }

        items(filteredCards, key = { it.id }) { card ->
            val expanded = query.isNotBlank() || card.id in expandedIds
            val firstIcon = card.packages.firstNotNullOfOrNull { iconCache[it] }
            val anyInstalled = card.packages.any { installedSet[it] == true }

            MikudCard(cornerRadius = 22.dp) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                expandedIds = if (card.id in expandedIds) expandedIds - card.id else expandedIds + card.id
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (firstIcon != null) {
                            Image(
                                bitmap = firstIcon,
                                contentDescription = card.title,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            MikudIconBadge(
                                icon = card.icon,
                                tint = card.iconTint,
                                containerColor = card.iconTint.copy(alpha = 0.14f),
                                size = 42.dp,
                                cornerRadius = 12.dp
                            )
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = card.title,
                                    color = mk.ink,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (anyInstalled) {
                                    Text(
                                        text = stringResource(R.string.ab_installed_chip),
                                        color = mk.okText,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(mk.okSoft)
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = card.summary,
                                color = mk.muted,
                                fontSize = 12.sp,
                                maxLines = if (expanded) 3 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        MikudStatusPill(
                            text = if (card.isAnyActive) "${card.activeCount}/${card.toggles.size}" else stringResource(R.string.ui_dash_off),
                            containerColor = if (card.isAnyActive) mk.accSoft else mk.surfaceSub,
                            contentColor = if (card.isAnyActive) mk.accText else mk.muted
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = mk.muted
                        )
                    }

                    if (expanded) {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = mk.line, thickness = 0.8.dp)
                        Spacer(Modifier.height(6.dp))
                        card.toggles.forEach { t ->
                            MikudSwitchRow(
                                label = t.label,
                                subtitle = t.subtitle,
                                isChecked = t.checked,
                                onCheckedChange = t.onToggle
                            )
                        }
                        if (!card.note.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = card.note,
                                color = mk.muted,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(mk.surfaceSub)
                                    .padding(10.dp)
                            )
                        }
                        if (card.showAllFilesButton) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { openAllFilesPermission() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.ab_grant_files_permission), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

private fun toBitmap(drawable: Drawable): Bitmap? = try {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        drawable.bitmap
    } else {
        val w = drawable.intrinsicWidth.coerceAtLeast(1).coerceAtMost(128)
        val h = drawable.intrinsicHeight.coerceAtLeast(1).coerceAtMost(128)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        bmp
    }
} catch (_: Throwable) {
    null
}
