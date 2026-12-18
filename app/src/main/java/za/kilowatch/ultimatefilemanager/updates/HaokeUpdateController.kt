package za.kilowatch.ultimatefilemanager.updates

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.bouncycastle.util.encoders.Base64
import za.kilowatch.ultimatefilemanager.R
import za.kilowatch.ultimatefilemanager.settings.LocaleHelper
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/**
 * Android lifecycle and UI controller for Haoke Signed Client Updates (v1).
 *
 * - Compiles the verified UFM FOSS catalog identity (`softwareId = 800bcfae35c35d48`),
 *   official pinned Ed25519 public key, and formal release signing certificate fingerprint.
 * - Executes quiet foreground checks on [StorageBrowserActivity] with 1-minute debounce and
 *   up to 2 bounded foreground retries (1m, then 5m), cancelling immediately when backgrounded.
 * - Exposes manual checking from About and Settings ("检查浩科版更新").
 * - Opens only the cryptographically verified `https://haoke.org/software/.../releases/...`
 *   page in the user's external browser; zero APK downloader, zero new permissions,
 *   zero background services, zero device identifiers or telemetry.
 */
object HaokeUpdateController {

    const val SOFTWARE_ID = "800bcfae35c35d48"
    const val STABLE_APPLICATION_ID = "za.kilowatch.ultimatefilemanager.foss"
    const val QA_APPLICATION_ID = "za.kilowatch.ultimatefilemanager.foss.qa"
    const val STABLE_CERTIFICATE_SHA256 =
        "0f35937855c1fd26e5b6955692d4e449dac548923d6aec894cdde7bca7a94c14"
    const val PINNED_KEY_ID = "haoke-updates-000ef7a45a5a58d5"
    const val PINNED_PUBLIC_KEY_BASE64 = "+8cSV1C+t+6GipgPi3a2zjZ4T3W/Z+tZDKzzO4tQXOY="
    const val HAOKE_TOOLS_URL = "https://www.haoke.org"
    const val HAOKE_SOFTWARE_PAGE_URL = "https://www.haoke.org/software/800bcfae35c35d48"

    private const val PREFS_NAME = "haoke_client_updates_v1"
    private const val SETTLE_DELAY_MS = 450L
    private const val RETRY_DELAY_FIRST_MS = 60_000L
    private const val RETRY_DELAY_SECOND_MS = 5L * 60_000L
    private const val MAX_SESSION_RETRIES = 2
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 12_000

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var cachedService: HaokeUpdateService? = null

    private var activeDialog: AlertDialog? = null
    private var foregroundGeneration: Long = 0L
    private var retryCountThisVisit: Int = 0
    private var pendingTimerRunnable: Runnable? = null
    private var activeAutoJob: Job? = null

    /** Called when [StorageBrowserActivity] enters settled foreground (non-picker). */
    fun onForegroundHomeResumed(activity: AppCompatActivity) {
        cancelForegroundTimersOnly()
        foregroundGeneration++
        retryCountThisVisit = 0
        val gen = foregroundGeneration
        scheduleAutomaticCheck(activity, gen, SETTLE_DELAY_MS)
    }

    /** Called when [StorageBrowserActivity] pauses/backgrounds or loses focus to another screen. */
    fun onForegroundHomePaused() {
        foregroundGeneration++
        cancelForegroundTimersOnly()
        activeAutoJob?.cancel()
        activeAutoJob = null
        cachedService?.cancelAutomatic()
    }

    /** Triggered explicitly by the user from About or Settings ("检查浩科版更新"). */
    fun checkManually(activity: AppCompatActivity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val service = getOrCreateService(activity.applicationContext)
        if (service == null) {
            Toast.makeText(activity, R.string.haoke_update_unsupported, Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(activity, R.string.haoke_update_checking, Toast.LENGTH_SHORT).show()
        activity.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { service.check(manual = true) }
            if (!isActivityUsable(activity)) return@launch
            when (result.status) {
                HaokeUpdateCheckStatus.AVAILABLE -> {
                    val shown = service.present(
                        result = result,
                        automatic = false,
                        canPresent = { isActivityUsable(activity) && activeDialog?.isShowing != true },
                        show = { showUpdateDialog(activity, service, result.release!!) }
                    )
                    if (!shown && isActivityUsable(activity) && activeDialog?.isShowing != true) {
                        Toast.makeText(activity, R.string.haoke_update_unavailable, Toast.LENGTH_LONG).show()
                    }
                }
                HaokeUpdateCheckStatus.CURRENT ->
                    Toast.makeText(activity, R.string.haoke_update_current, Toast.LENGTH_SHORT).show()
                HaokeUpdateCheckStatus.INCOMPATIBLE ->
                    Toast.makeText(activity, R.string.haoke_update_incompatible, Toast.LENGTH_LONG).show()
                HaokeUpdateCheckStatus.INVALID ->
                    Toast.makeText(activity, R.string.haoke_update_invalid, Toast.LENGTH_LONG).show()
                HaokeUpdateCheckStatus.UNSUPPORTED ->
                    Toast.makeText(activity, R.string.haoke_update_unsupported, Toast.LENGTH_LONG).show()
                HaokeUpdateCheckStatus.UNAVAILABLE,
                HaokeUpdateCheckStatus.CANCELLED,
                HaokeUpdateCheckStatus.SKIPPED ->
                    Toast.makeText(activity, R.string.haoke_update_unavailable, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun scheduleAutomaticCheck(activity: AppCompatActivity, generation: Long, delayMs: Long) {
        cancelForegroundTimersOnly()
        val runnable = Runnable {
            pendingTimerRunnable = null
            if (generation != foregroundGeneration || !isActivityUsable(activity)) return@Runnable
            if (activeDialog?.isShowing == true) return@Runnable
            val service = getOrCreateService(activity.applicationContext) ?: return@Runnable
            activeAutoJob?.cancel()
            activeAutoJob = activity.lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) { service.check(manual = false) }
                if (generation != foregroundGeneration || !isActivityUsable(activity)) return@launch
                when (result.status) {
                    HaokeUpdateCheckStatus.AVAILABLE -> {
                        service.present(
                            result = result,
                            automatic = true,
                            canPresent = {
                                generation == foregroundGeneration &&
                                    isActivityUsable(activity) &&
                                    activeDialog?.isShowing != true
                            },
                            show = { showUpdateDialog(activity, service, result.release!!) }
                        )
                    }
                    HaokeUpdateCheckStatus.UNAVAILABLE,
                    HaokeUpdateCheckStatus.INVALID -> {
                        maybeScheduleRetry(activity, generation, minDelayMs = null)
                    }
                    HaokeUpdateCheckStatus.SKIPPED -> {
                        if (result.retryAfterMs != null && result.retryAfterMs > 0L) {
                            maybeScheduleRetry(activity, generation, minDelayMs = result.retryAfterMs)
                        }
                    }
                    HaokeUpdateCheckStatus.CURRENT,
                    HaokeUpdateCheckStatus.INCOMPATIBLE,
                    HaokeUpdateCheckStatus.CANCELLED,
                    HaokeUpdateCheckStatus.UNSUPPORTED -> Unit
                }
            }
        }
        pendingTimerRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs.coerceAtLeast(0L))
    }

    private fun maybeScheduleRetry(activity: AppCompatActivity, generation: Long, minDelayMs: Long?) {
        if (generation != foregroundGeneration || !isActivityUsable(activity)) return
        if (retryCountThisVisit >= MAX_SESSION_RETRIES) return
        val baseDelay = if (retryCountThisVisit == 0) RETRY_DELAY_FIRST_MS else RETRY_DELAY_SECOND_MS
        val delayMs = if (minDelayMs != null) maxOf(minDelayMs, 1000L) else baseDelay
        retryCountThisVisit++
        scheduleAutomaticCheck(activity, generation, delayMs)
    }

    private fun cancelForegroundTimersOnly() {
        pendingTimerRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingTimerRunnable = null
    }

    private fun showUpdateDialog(
        activity: AppCompatActivity,
        service: HaokeUpdateService,
        release: HaokeUpdateRelease
    ) {
        if (!isActivityUsable(activity)) return
        activeDialog?.dismiss()

        val preferZh = LocaleHelper.resolveEffectiveLanguage(activity) == LocaleHelper.LOCALE_ZH
        val notes = release.localizedNotes(preferZh)
        val density = activity.resources.displayMetrics.density
        val padH = (24 * density).toInt()
        val padV = (12 * density).toInt()

        val notesView = TextView(activity).apply {
            text = activity.getString(R.string.haoke_update_dialog_body, release.versionName, notes)
            textSize = 14f
            setTextColor(ContextCompat.getColor(activity, R.color.mobile_text_primary))
            setLineSpacing(0f, 1.35f)
            setPadding(padH, padV, padH, padV)
        }
        val scroll = ScrollView(activity).apply {
            addView(notesView)
        }

        val dialog = MaterialAlertDialogBuilder(activity, R.style.UFM_Dialog)
            .setTitle(activity.getString(R.string.haoke_update_dialog_title, release.versionName))
            .setView(scroll)
            .setPositiveButton(R.string.haoke_update_action_view) { _, _ ->
                val opened = runCatching {
                    activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl)))
                }.isSuccess
                if (!opened) {
                    Toast.makeText(activity, R.string.haoke_tools_link_failed, Toast.LENGTH_SHORT).show()
                }
            }
            .setNeutralButton(R.string.haoke_update_action_later) { _, _ ->
                activity.lifecycleScope.launch(Dispatchers.IO) { service.snooze(release) }
            }
            .setNegativeButton(R.string.haoke_update_action_ignore) { _, _ ->
                activity.lifecycleScope.launch(Dispatchers.IO) { service.ignore(release) }
            }
            .setOnDismissListener {
                activeDialog = null
            }
            .create()
        activeDialog = dialog
        dialog.show()
    }

    private fun isActivityUsable(activity: AppCompatActivity): Boolean =
        !activity.isFinishing &&
            !activity.isDestroyed &&
            activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

    private fun getOrCreateService(appContext: Context): HaokeUpdateService? {
        cachedService?.let { return it }
        val created = buildService(appContext) ?: return null
        cachedService = created
        return created
    }

    private fun buildService(appContext: Context): HaokeUpdateService? {
        return runCatching {
            val identity = readInstalledIdentity(appContext) ?: return null
            val publicKeyBytes = Base64.decode(PINNED_PUBLIC_KEY_BASE64)
            val verifier = HaokeUpdateManifestVerifier(
                trustedKeys = mapOf(PINNED_KEY_ID to publicKeyBytes),
                allowedIdentities = setOf(
                    STABLE_APPLICATION_ID to "stable",
                    QA_APPLICATION_ID to "qa"
                ),
                expectedSoftwareId = SOFTWARE_ID
            )
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val store = object : HaokeUpdateStore {
                override fun read(key: String): String? = prefs.getString(key, null)
                override fun write(key: String, value: String): Boolean =
                    prefs.edit().putString(key, value).commit()
            }
            HaokeUpdateService(
                identity = identity,
                verifier = verifier,
                store = store,
                fetch = { token -> fetchEnvelopeBytes(identity, token) }
            )
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun readInstalledIdentity(context: Context): HaokeUpdateIdentity? {
        val pkgName = context.packageName
        val channel = when (pkgName) {
            STABLE_APPLICATION_ID -> "stable"
            QA_APPLICATION_ID -> "qa"
            else -> return null
        }
        val pm = context.packageManager
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
        }
        val versionCode = PackageInfoCompat.getLongVersionCode(pkgInfo)
        if (versionCode <= 0L) return null

        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo ?: return null
            val signer = signingInfo.apkContentsSigners?.firstOrNull()
                ?: signingInfo.signingCertificateHistory?.lastOrNull()
                ?: return null
            signer.toByteArray()
        } else {
            pkgInfo.signatures?.firstOrNull()?.toByteArray() ?: return null
        }
        val certSha256 = MessageDigest.getInstance("SHA-256")
            .digest(certBytes)
            .joinToString("") { "%02x".format(it) }

        // On formal stable channel, enforce exact match against the compiled formal release cert.
        if (channel == "stable" && certSha256 != STABLE_CERTIFICATE_SHA256) {
            return null
        }

        return HaokeUpdateIdentity(
            applicationId = pkgName,
            channel = channel,
            versionCode = versionCode,
            certificateSha256 = certSha256,
            sdk = Build.VERSION.SDK_INT,
            abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        )
    }

    private fun fetchEnvelopeBytes(
        identity: HaokeUpdateIdentity,
        token: HaokeUpdateCancellation
    ): ByteArray {
        if (token.isCancelled) throw IOException("Cancelled")
        val endpoint = "https://haoke.org/api/client-updates/v1/${identity.applicationId}/${identity.channel}"
        val connection = (URL(endpoint).openConnection() as HttpsURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
        }
        token.onCancel = { runCatching { connection.disconnect() } }
        return try {
            if (token.isCancelled) throw IOException("Cancelled")
            val code = connection.responseCode
            val contentType = connection.contentType?.lowercase()?.substringBefore(';')?.trim()
            val contentLength = connection.contentLengthLong
            if (code != 200 ||
                contentType != "application/json" ||
                contentLength > HaokeUpdateManifestVerifier.MAX_ENVELOPE_BYTES
            ) {
                throw IOException("Update service unavailable")
            }
            val buffer = ByteArray(4096)
            val out = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                while (true) {
                    if (token.isCancelled) throw IOException("Cancelled")
                    val read = input.read(buffer)
                    if (read == -1) break
                    if (out.size() + read > HaokeUpdateManifestVerifier.MAX_ENVELOPE_BYTES) {
                        throw IOException("Envelope size exceeded")
                    }
                    out.write(buffer, 0, read)
                }
            }
            out.toByteArray()
        } finally {
            token.onCancel = null
            runCatching { connection.disconnect() }
        }
    }
}
