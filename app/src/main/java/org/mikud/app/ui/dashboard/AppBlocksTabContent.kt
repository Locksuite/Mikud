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
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.mikud.app.R
import org.mikud.app.mdm.AppController
import org.mikud.app.mdm.CookidooMediaPolicy
import org.mikud.app.mdm.MyHeritageMediaPolicy
import org.mikud.app.mdm.PerAppInternetBlockPolicy
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.mdm.ShopAppsNoImagesPolicy
import org.mikud.app.mdm.TempInstallWindowClock
import org.mikud.app.mdm.TempInstallWindowManager
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudFilterChip
import org.mikud.app.ui.theme.MikudHelpIconButton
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
    var expandedIds by rememberSaveable { mutableStateOf(setOf("maps")) }
    var waExpanded by rememberSaveable { mutableStateOf(true) }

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
        listOf(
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
            val allPkgs = (
                listOf("com.android.vending", "com.whatsapp", "com.whatsapp.w4b") +
                    cards.flatMap { it.packages }
                ).distinct()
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

    val playActive = remember(refreshKey) {
        policyManager.isPlayStoreAccessibilityBlocked() || policyManager.isPlayStoreAppBlocked()
    }
    val waActive = remember(refreshKey) {
        policyManager.isWhatsAppBlockStatusEnabled() ||
            policyManager.isWhatsAppBlockChannelsEnabled() ||
            policyManager.isWhatsAppBlockMediaEnabled() ||
            policyManager.isWhatsAppBlockGroupLinksEnabled() ||
            policyManager.isWhatsAppBlockVideoGifEnabled() ||
            policyManager.isWhatsAppBlockExternalVideoIntentsEnabled()
    }
    val totalCardCount = cards.size + 2
    val activeRuleCount = remember(cards, playActive, waActive) {
        cards.count { it.isAnyActive } + (if (playActive) 1 else 0) + (if (waActive) 1 else 0)
    }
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
        item(key = "header") {
            Surface(
                color = mk.accSoft,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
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
                            text = "$activeRuleCount/$totalCardCount",
                            containerColor = mk.acc,
                            contentColor = mk.onAcc
                        )
                    }
                    HorizontalDivider(
                        color = mk.accText.copy(alpha = 0.14f),
                        thickness = 0.8.dp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.appblocks_webview_help_title),
                            color = mk.accText,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        MikudHelpIconButton(
                            title = stringResource(R.string.appblocks_webview_help_title),
                            message = stringResource(R.string.appblocks_webview_help_body)
                        )
                    }
                }
            }
        }

        item(key = "featured_play_store") {
            FeaturedPlayStoreCard(
                context = context,
                policyManager = policyManager,
                icon = iconCache["com.android.vending"],
                installed = installedSet["com.android.vending"] == true,
                refreshKey = refreshKey,
                onChanged = { refreshKey++ }
            )
        }

        item(key = "featured_whatsapp") {
            FeaturedWhatsAppCard(
                policyManager = policyManager,
                icon = iconCache["com.whatsapp"] ?: iconCache["com.whatsapp.w4b"],
                installed = installedSet["com.whatsapp"] == true || installedSet["com.whatsapp.w4b"] == true,
                expanded = waExpanded,
                onToggleExpand = { waExpanded = !waExpanded },
                refreshKey = refreshKey,
                onChanged = { refreshKey++ },
                onOpenAllFilesPermission = { openAllFilesPermission() }
            )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeaturedPlayStoreCard(
    context: Context,
    policyManager: PolicyManager,
    icon: ImageBitmap?,
    installed: Boolean,
    refreshKey: Int,
    onChanged: () -> Unit,
) {
    val mk = mikudColors()
    val a11yBlocked = remember(refreshKey) { policyManager.isPlayStoreAccessibilityBlocked() }
    val totalBlocked = remember(refreshKey) { policyManager.isPlayStoreAppBlocked() }
    val activeCount = (if (a11yBlocked) 1 else 0) + (if (totalBlocked) 1 else 0)

    var tempStatus by remember(refreshKey) {
        mutableStateOf(TempInstallWindowManager.statusForSync(context))
    }
    var remainingMs by remember(tempStatus.active, tempStatus.deadlineWall, refreshKey) {
        mutableLongStateOf(tempStatus.remainingMs)
    }
    var showCustomDialog by remember { mutableStateOf(false) }
    var customMinutesText by remember { mutableStateOf("45") }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(tempStatus.active, tempStatus.deadlineWall, refreshKey, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (tempStatus.active) {
                val rem = TempInstallWindowManager.remainingMs(context)
                remainingMs = rem
                if (rem <= 0L) {
                    TempInstallWindowManager.checkAndExpire(context)
                    tempStatus = TempInstallWindowManager.statusForSync(context)
                    onChanged()
                    break
                }
                delay(1_000L)
            }
        }
    }

    fun startTempOpen(minutes: Long) {
        val durationMs = minutes * 60_000L
        if (!TempInstallWindowClock.validateDuration(durationMs)) {
            Toast.makeText(
                context,
                context.getString(R.string.ui_dash_choose_a_duration_between_1),
                Toast.LENGTH_LONG,
            ).show()
        } else {
            val ok = TempInstallWindowManager.start(context, durationMs, "phone")
            if (ok) {
                Toast.makeText(
                    context,
                    context.getString(
                        R.string.ui_dash_temp_enabled_for,
                        TempInstallWindowClock.formatRemaining(durationMs),
                    ),
                    Toast.LENGTH_LONG,
                ).show()
                onChanged()
            } else {
                Toast.makeText(
                    context,
                    context.getString(R.string.ui_dash_could_not_enable_it_is),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    if (showCustomDialog) {
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = stringResource(R.string.appblocks_play_temp_open_custom),
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                )
            },
            text = {
                OutlinedTextField(
                    value = customMinutesText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        if (digits.length <= 5) customMinutesText = digits
                    },
                    label = { Text(stringResource(R.string.ui_dash_min), fontSize = 12.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    colors = mikudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val mins = customMinutesText.toLongOrNull() ?: 0L
                        showCustomDialog = false
                        startTempOpen(mins)
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = mk.acc,
                        contentColor = mk.onAcc,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.ui_dash_allow_installing_apps),
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) {
                    Text(stringResource(R.string.ui_dash_cancel), color = mk.muted)
                }
            },
        )
    }

    val remainingMinutes = ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)

    MikudCard(
        containerColor = if (tempStatus.active) mk.okSoft else mk.surface,
        border = BorderStroke(
            width = 1.2.dp,
            color = if (tempStatus.active) mk.ok.copy(alpha = 0.45f) else mk.acc.copy(alpha = 0.34f),
        ),
        cornerRadius = 24.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = stringResource(R.string.appblocks_play_title),
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                } else {
                    MikudIconBadge(
                        icon = Icons.Rounded.Storefront,
                        tint = mk.acc,
                        containerColor = mk.accSoft,
                        size = 46.dp,
                        cornerRadius = 14.dp,
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.appblocks_play_title),
                            color = mk.ink,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (installed) {
                            Text(
                                text = stringResource(R.string.ab_installed_chip),
                                color = mk.okText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(mk.okSoft)
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.appblocks_play_sub),
                        color = mk.muted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }

                MikudStatusPill(
                    text = if (activeCount > 0) "$activeCount/2" else stringResource(R.string.ui_dash_off),
                    containerColor = if (activeCount > 0) mk.accSoft else mk.surfaceSub,
                    contentColor = if (activeCount > 0) mk.accText else mk.muted,
                )
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = mk.line, thickness = 0.8.dp)
            Spacer(Modifier.height(4.dp))

            MikudSwitchRow(
                label = stringResource(R.string.appblocks_play_a11y_label),
                subtitle = stringResource(R.string.appblocks_play_a11y_sub),
                helpTitle = stringResource(R.string.appblocks_play_a11y_help_title),
                helpMessage = stringResource(R.string.appblocks_play_a11y_help_body),
                isChecked = a11yBlocked,
                onCheckedChange = {
                    val ok = policyManager.setPlayStoreAccessibilityBlocked(it)
                    onChanged()
                    ok
                },
            )
            MikudSwitchRow(
                label = stringResource(R.string.appblocks_play_total_label),
                subtitle = stringResource(R.string.appblocks_play_total_sub),
                isChecked = totalBlocked,
                onCheckedChange = {
                    val ok = policyManager.setPlayStoreAppBlocked(it)
                    onChanged()
                    ok
                },
            )

            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (tempStatus.active) {
                    mk.surface.copy(alpha = if (mk.isDark) 0.25f else 0.78f)
                } else {
                    mk.surfaceSub
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = if (tempStatus.active) mk.ok else Color(0xFFD97706),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (tempStatus.active) {
                                stringResource(R.string.appblocks_play_temp_open_active, remainingMinutes)
                            } else {
                                stringResource(R.string.appblocks_play_temp_open_label)
                            },
                            color = if (tempStatus.active) mk.okText else mk.ink,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (tempStatus.active) {
                            Text(
                                text = TempInstallWindowClock.formatRemaining(remainingMs),
                                color = mk.okText.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val presets = listOf(
                            stringResource(R.string.ui_dash_preset_min, 15) to 15L,
                            stringResource(R.string.ui_dash_preset_min, 30) to 30L,
                            stringResource(R.string.ui_dash_preset_hour, 1) to 60L,
                        )
                        presets.forEach { (label, minutes) ->
                            FilterChip(
                                selected = false,
                                onClick = { startTempOpen(minutes) },
                                label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) },
                                shape = RoundedCornerShape(999.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = mk.surface,
                                    labelColor = mk.ink,
                                ),
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = { showCustomDialog = true },
                            label = {
                                Text(
                                    text = stringResource(R.string.appblocks_play_temp_open_custom),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = mk.accSoft,
                                labelColor = mk.accText,
                            ),
                        )
                    }

                    if (tempStatus.active) {
                        Button(
                            onClick = {
                                TempInstallWindowManager.stop(context, "cancelled from the phone")
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.ui_dash_temporary_installation_closed_restrictions_restored),
                                    Toast.LENGTH_SHORT,
                                ).show()
                                onChanged()
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = mk.danger,
                                contentColor = if (mk.isDark) mk.onAcc else Color.White,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.appblocks_play_temp_close_now),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedWhatsAppCard(
    policyManager: PolicyManager,
    icon: ImageBitmap?,
    installed: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    refreshKey: Int,
    onChanged: () -> Unit,
    onOpenAllFilesPermission: () -> Unit,
) {
    val mk = mikudColors()
    val waGreen = Color(0xFF16A34A)
    val statusOn = remember(refreshKey) { policyManager.isWhatsAppBlockStatusEnabled() }
    val channelsOn = remember(refreshKey) { policyManager.isWhatsAppBlockChannelsEnabled() }
    val mediaOn = remember(refreshKey) { policyManager.isWhatsAppBlockMediaEnabled() }
    val groupLinksOn = remember(refreshKey) { policyManager.isWhatsAppBlockGroupLinksEnabled() }
    val videoGifOn = remember(refreshKey) { policyManager.isWhatsAppBlockVideoGifEnabled() }
    val extVideoOn = remember(refreshKey) { policyManager.isWhatsAppBlockExternalVideoIntentsEnabled() }
    val needsStorage = videoGifOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()
    val activeCount = listOf(statusOn, channelsOn, mediaOn, groupLinksOn, videoGifOn, extVideoOn).count { it }

    MikudCard(
        border = BorderStroke(1.2.dp, waGreen.copy(alpha = 0.30f)),
        cornerRadius = 24.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = stringResource(R.string.appblocks_wa_title),
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                } else {
                    MikudIconBadge(
                        icon = Icons.AutoMirrored.Rounded.Chat,
                        tint = waGreen,
                        containerColor = waGreen.copy(alpha = 0.14f),
                        size = 46.dp,
                        cornerRadius = 14.dp,
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.appblocks_wa_title),
                            color = mk.ink,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (installed) {
                            Text(
                                text = stringResource(R.string.ab_installed_chip),
                                color = mk.okText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(mk.okSoft)
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.appblocks_wa_sub),
                        color = mk.muted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = if (expanded) 3 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                MikudStatusPill(
                    text = if (activeCount > 0) "$activeCount/6" else stringResource(R.string.ui_dash_off),
                    containerColor = if (activeCount > 0) mk.accSoft else mk.surfaceSub,
                    contentColor = if (activeCount > 0) mk.accText else mk.muted,
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = mk.muted,
                )
            }

            if (expanded) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = mk.line, thickness = 0.8.dp)
                Spacer(Modifier.height(4.dp))

                MikudSwitchRow(
                    label = stringResource(R.string.ui_dash_block_status_whatsapp),
                    isChecked = statusOn,
                    onCheckedChange = {
                        policyManager.setWhatsAppBlockStatus(it)
                        onChanged()
                        true
                    },
                )
                MikudSwitchRow(
                    label = stringResource(R.string.ui_dash_block_channels_whatsapp),
                    isChecked = channelsOn,
                    onCheckedChange = {
                        policyManager.setWhatsAppBlockChannels(it)
                        onChanged()
                        true
                    },
                )
                MikudSwitchRow(
                    label = stringResource(R.string.ui_dash_block_media_whatsapp),
                    isChecked = mediaOn,
                    onCheckedChange = {
                        policyManager.setWhatsAppBlockMedia(it).also { onChanged() }
                    },
                )
                MikudSwitchRow(
                    label = stringResource(R.string.ui_dash_block_group_links_whatsapp),
                    isChecked = groupLinksOn,
                    onCheckedChange = {
                        policyManager.setWhatsAppBlockGroupLinks(it).also { onChanged() }
                    },
                )
                MikudSwitchRow(
                    label = stringResource(R.string.ui_dash_block_video_gif_whatsapp),
                    subtitle = stringResource(R.string.ab_whatsapp_video_sub),
                    isChecked = videoGifOn,
                    onCheckedChange = {
                        val ok = policyManager.setWhatsAppBlockVideoGif(it)
                        if (it && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
                            onOpenAllFilesPermission()
                        }
                        onChanged()
                        ok
                    },
                )
                MikudSwitchRow(
                    label = stringResource(R.string.ui_dash_block_external_video_intents),
                    isChecked = extVideoOn,
                    onCheckedChange = {
                        policyManager.setWhatsAppBlockExternalVideoIntents(it).also { onChanged() }
                    },
                )

                if (needsStorage) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenAllFilesPermission,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.ab_grant_files_permission),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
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
