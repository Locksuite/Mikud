package org.mikud.app.receiver

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import org.mikud.app.mdm.EnrollmentProfiles
import org.mikud.app.mdm.GracePeriodManager
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.security.PinManager
import org.mikud.app.mdm.StealthModeManager
import org.mikud.app.util.PrefsHelper
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Receives a signed `.mikud` preset from WebADB / ADB during initial setup.
 * Protected by `android.permission.WRITE_SECURE_SETTINGS` so ordinary apps cannot invoke it.
 *
 * Returns synchronous broadcast result:
 *  - `result = 1`, `data = "OK:preset=<name>|pin=<SEEDED|ALREADY_SET|INVALID|NONE>"`
 *  - `result = 2`, `data = "ERR:<REASON>"`
 */
class PresetProvisioningReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_APPLY_INSTALL_PRESET) return
        val pending = goAsync()
        val appCtx = context.applicationContext

        Thread({
            var code = RESULT_ERR
            var resultData = "ERR:UNKNOWN"
            var tempFileToDelete: File? = null
            try {
                val dpm = appCtx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                if (!dpm.isDeviceOwnerApp(appCtx.packageName)) {
                    code = RESULT_ERR
                    resultData = "ERR:NOT_DEVICE_OWNER"
                    return@Thread
                }

                val b64 = intent.getStringExtra(EXTRA_PRESET_B64)
                val pathExtra = intent.getStringExtra(EXTRA_PRESET_PATH)
                val expectedSha = intent.getStringExtra(EXTRA_PRESET_SHA256)

                val jsonString: String = if (!b64.isNullOrBlank()) {
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    if (bytes.size > MAX_PRESET_BYTES) {
                        code = RESULT_ERR
                        resultData = "ERR:PRESET_TOO_LARGE"
                        return@Thread
                    }
                    String(bytes, Charsets.UTF_8)
                } else if (!pathExtra.isNullOrBlank() && !expectedSha.isNullOrBlank()) {
                    val extDir = appCtx.getExternalFilesDir(null)?.canonicalFile
                    val target = File(pathExtra).canonicalFile
                    if (extDir == null || !target.path.startsWith(extDir.path + File.separator) || !target.isFile) {
                        code = RESULT_ERR
                        resultData = "ERR:INVALID_PATH"
                        return@Thread
                    }
                    tempFileToDelete = target
                    if (target.length() > MAX_PRESET_BYTES) {
                        code = RESULT_ERR
                        resultData = "ERR:PRESET_TOO_LARGE"
                        return@Thread
                    }
                    val bytes = target.readBytes()
                    val actualSha = sha256Hex(bytes)
                    if (!constantTimeEquals(actualSha, expectedSha.trim().lowercase(Locale.ROOT))) {
                        code = RESULT_ERR
                        resultData = "ERR:SHA256_MISMATCH"
                        return@Thread
                    }
                    String(bytes, Charsets.UTF_8)
                } else {
                    code = RESULT_ERR
                    resultData = "ERR:MISSING_PRESET"
                    return@Thread
                }

                val rootObj = JSONObject(jsonString)
                val dataObj = rootObj.getJSONObject("data")
                val presetName = rootObj.optString("presetName", "Custom Preset")
                    .trim()
                    .ifEmpty { "Custom Preset" }
                    .take(80)

                val pm = PolicyManager(appCtx)
                pm.ensureInitialAutoProvisioning(activateVpnBlock = false)

                val wantsAdbBlock = dataObj.optJSONObject("restrictions")
                    ?.optBoolean(UserManager.DISALLOW_DEBUGGING_FEATURES, false) == true

                val applied = pm.importPolicyPresetJson(
                    jsonString = jsonString,
                    applyDefaultWebViewBlocks = true,
                    deferDebuggingRestriction = true
                )
                if (!applied) {
                    code = RESULT_ERR
                    resultData = "ERR:IMPORT_FAILED"
                    return@Thread
                }

                if (wantsAdbBlock) {
                    // Wait 15 s so WebADB finishes launching the app and running its health check
                    // before DISALLOW_DEBUGGING_FEATURES cuts the USB ADB channel.
                    Handler(Looper.getMainLooper()).postDelayed({
                        try {
                            PolicyManager(appCtx).setDebuggingFeaturesBlocked(true)
                        } catch (t: Throwable) {
                            Log.w(TAG, "Deferred debugging lock failed: ${t.message}")
                        }
                    }, 15_000L)
                }

                if (dataObj.has("stealthModeEnabled")) {
                    StealthModeManager.setStealthEnabled(
                        appCtx,
                        dataObj.optBoolean("stealthModeEnabled", false),
                        applyNowIfSafe = true
                    )
                }

                // Cancel grace & ensure a master profile id is persisted so SetupPinActivity skips onboarding
                GracePeriodManager.cancel(appCtx, "applied install preset")
                val prefs = PrefsHelper.getMdmPrefs(appCtx)
                val edit = prefs.edit()
                    .putBoolean("grace_ever_started", true)
                    .putBoolean(GracePeriodManager.KEY_CHOICE_PENDING, false)
                if (prefs.getString("master_profile_id", "").isNullOrBlank()) {
                    edit.putString("master_profile_id", EnrollmentProfiles.PROFILE_CUSTOM_STORE)
                }
                edit.apply()

                pm.saveLocalPreset(presetName, jsonString)

                var pinStatus = "NONE"
                val pinObj = dataObj.optJSONObject("adminPin")
                if (pinObj != null) {
                    val hashB64 = pinObj.optString("pinHash", "").trim()
                    val saltB64 = pinObj.optString("pinSalt", "").trim()
                    pinStatus = when {
                        PinManager.isPinConfigured(appCtx) -> "ALREADY_SET"
                        hashB64.isEmpty() || saltB64.isEmpty() -> "INVALID"
                        PinManager.seedPrehashedAdminPinIfAbsent(appCtx, hashB64, saltB64) -> "SEEDED"
                        else -> "INVALID"
                    }
                }

                val safeName = presetName.replace("|", " ").replace("\n", " ").trim()
                code = RESULT_OK
                resultData = "OK:preset=$safeName|pin=$pinStatus"
                Log.i(TAG, "Install preset applied: $resultData")
            } catch (se: SecurityException) {
                Log.e(TAG, "Preset signature rejected: ${se.message}")
                code = RESULT_ERR
                resultData = "ERR:SIGNATURE_INVALID"
            } catch (t: Throwable) {
                Log.e(TAG, "Preset provisioning failed: ${t.message}", t)
                code = RESULT_ERR
                resultData = "ERR:${t.javaClass.simpleName}"
            } finally {
                try {
                    tempFileToDelete?.delete()
                } catch (_: Throwable) { }
                try {
                    pending.setResultCode(code)
                    pending.setResultData(resultData)
                    pending.finish()
                } catch (_: Throwable) { }
            }
        }, "MikudPresetProvision").apply { isDaemon = false }.start()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            if (v < 16) sb.append('0')
            sb.append(Integer.toHexString(v))
        }
        return sb.toString()
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }

    companion object {
        private const val TAG = "PresetProvision"
        const val ACTION_APPLY_INSTALL_PRESET = "org.mikud.app.action.APPLY_INSTALL_PRESET"
        const val EXTRA_PRESET_B64 = "preset_b64"
        const val EXTRA_PRESET_PATH = "preset_path"
        const val EXTRA_PRESET_SHA256 = "preset_sha256"
        private const val MAX_PRESET_BYTES = 512 * 1024
        private const val RESULT_OK = Activity.RESULT_FIRST_USER // 1
        private const val RESULT_ERR = Activity.RESULT_FIRST_USER + 1 // 2
    }
}
