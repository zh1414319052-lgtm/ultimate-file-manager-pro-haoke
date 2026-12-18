package za.kilowatch.ultimatefilemanager.updates

import kotlinx.coroutines.runBlocking
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.bouncycastle.util.encoders.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.security.SecureRandom

/**
 * Isolated JVM security & lifecycle tests for UFM FOSS's Haoke Signed Client Updates (Android v1).
 * Uses ephemeral in-memory Ed25519 keys — never touches production feeds or real private keys.
 */
class HaokeUpdateValidatorTest {

    private val testKeyId = "test-ed25519-key-1"
    private val testSoftwareId = HaokeUpdateController.SOFTWARE_ID
    private val testCert = HaokeUpdateController.STABLE_CERTIFICATE_SHA256
    private val otherCert = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    private val testApkHash = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
    private val baseNowMs = 1_797_300_000_000L // 2026-12-15T02:00:00Z approx (exact UTC parsed below)

    private val stableIdentity = HaokeUpdateIdentity(
        applicationId = HaokeUpdateController.STABLE_APPLICATION_ID,
        channel = "stable",
        versionCode = 334L,
        certificateSha256 = testCert,
        sdk = 34,
        abis = listOf("arm64-v8a", "armeabi-v7a")
    )

    private data class KeyPairData(
        val priv: Ed25519PrivateKeyParameters,
        val pubBytes: ByteArray
    )

    private fun generateKeyPair(): KeyPairData {
        val gen = Ed25519KeyPairGenerator()
        gen.init(Ed25519KeyGenerationParameters(SecureRandom()))
        val pair = gen.generateKeyPair()
        val priv = pair.private as Ed25519PrivateKeyParameters
        val pub = pair.public as Ed25519PublicKeyParameters
        return KeyPairData(priv, pub.encoded)
    }

    private fun newVerifier(kp: KeyPairData): HaokeUpdateManifestVerifier =
        HaokeUpdateManifestVerifier(
            trustedKeys = mapOf(testKeyId to kp.pubBytes),
            allowedIdentities = setOf(
                HaokeUpdateController.STABLE_APPLICATION_ID to "stable",
                HaokeUpdateController.QA_APPLICATION_ID to "qa"
            ),
            expectedSoftwareId = testSoftwareId
        )

    private fun signEnvelope(
        kp: KeyPairData,
        payloadJson: String,
        keyId: String = testKeyId,
        algorithm: String = "Ed25519",
        tamperSig: Boolean = false
    ): ByteArray {
        val payloadBytes = payloadJson.toByteArray(StandardCharsets.UTF_8)
        val signer = Ed25519Signer()
        signer.init(true, kp.priv)
        signer.update(payloadBytes, 0, payloadBytes.size)
        val sig = signer.generateSignature()
        if (tamperSig) sig[0] = (sig[0].toInt() xor 0xFF).toByte()

        val env = StrictJson.encode(
            mapOf(
                "algorithm" to algorithm,
                "keyId" to keyId,
                "payload" to String(Base64.encode(payloadBytes), StandardCharsets.US_ASCII),
                "signature" to String(Base64.encode(sig), StandardCharsets.US_ASCII)
            )
        )
        return env.toByteArray(StandardCharsets.UTF_8)
    }

    private fun publishedPayloadJson(
        appId: String = stableIdentity.applicationId,
        channel: String = "stable",
        softwareId: String = testSoftwareId,
        releaseId: String = "ufm-haoke-build-4",
        revision: Long = 1L,
        versionCode: Long = 336L,
        versionName: String = "2.3.3-haoke.4",
        issuedAt: String = "2026-12-15T10:00:00.000Z",
        expiresAt: String = "2026-12-16T10:00:00.000Z",
        publishedAt: String = "2026-12-15T09:50:00.000Z",
        certSha256: String = testCert,
        pageUrl: String = "https://haoke.org/software/$softwareId/releases/$releaseId",
        notesZh: String = "修复若干体验问题。",
        notesEn: String = "Fixed several UX issues.",
        minSdk: Int = 26,
        abis: List<String> = listOf("arm64-v8a", "armeabi-v7a")
    ): String = StrictJson.encode(
        mapOf(
            "schemaVersion" to 1,
            "applicationId" to appId,
            "channel" to channel,
            "revision" to revision,
            "issuedAt" to issuedAt,
            "expiresAt" to expiresAt,
            "status" to "published",
            "release" to mapOf(
                "releaseId" to releaseId,
                "softwareId" to softwareId,
                "versionCode" to versionCode,
                "versionName" to versionName,
                "publishedAt" to publishedAt,
                "notes" to mapOf("zh" to notesZh, "en" to notesEn),
                "pageUrl" to pageUrl,
                "apkSha256" to testApkHash,
                "certificateSha256" to certSha256,
                "sizeBytes" to 7_500_000L,
                "minSdk" to minSdk,
                "abis" to abis
            )
        )
    )

    private fun emptyStatusPayloadJson(
        status: String,
        revision: Long = 0L,
        issuedAt: String = "2026-12-15T10:00:00.000Z",
        expiresAt: String = "2026-12-16T10:00:00.000Z"
    ): String = StrictJson.encode(
        mapOf(
            "schemaVersion" to 1,
            "applicationId" to stableIdentity.applicationId,
            "channel" to "stable",
            "revision" to revision,
            "issuedAt" to issuedAt,
            "expiresAt" to expiresAt,
            "status" to status,
            "release" to null
        )
    )

    /** UTC epoch ms for 2026-12-15T12:00:00Z. */
    private val noonUtcMs = 1_797_336_000_000L

    private class MemoryStore(var failWrites: Boolean = false) : HaokeUpdateStore {
        val data = LinkedHashMap<String, String>()
        override fun read(key: String): String? = data[key]
        override fun write(key: String, value: String): Boolean {
            if (failWrites) return false
            data[key] = value
            return true
        }
    }

    @Test
    fun compiledPinnedIdentityConstantsAreWellFormed() {
        val decodedKey = Base64.decode(HaokeUpdateController.PINNED_PUBLIC_KEY_BASE64)
        assertEquals(32, decodedKey.size)
        assertEquals("800bcfae35c35d48", HaokeUpdateController.SOFTWARE_ID)
        assertTrue(Regex("^[a-f0-9]{64}$").matches(HaokeUpdateController.STABLE_CERTIFICATE_SHA256))
    }

    @Test
    fun validSignedPublishedManifestAccepted() {
        val kp = generateKeyPair()
        val verifier = newVerifier(kp)
        val env = signEnvelope(kp, publishedPayloadJson())
        val manifest = verifier.verify(env, stableIdentity, noonUtcMs)
        assertEquals("published", manifest.status)
        assertEquals(1L, manifest.revision)
        assertNotNull(manifest.release)
        assertEquals(336L, manifest.release!!.versionCode)
        assertEquals("2.3.3-haoke.4", manifest.release!!.versionName)
        assertTrue(manifest.release!!.isCompatible(stableIdentity))
    }

    @Test
    fun validNoneAndWithdrawnStatesReturnCurrentAndNeverReviveOldRelease() = runBlocking {
        val kp = generateKeyPair()
        val store = MemoryStore()
        var currentEnvelope = signEnvelope(kp, publishedPayloadJson(revision = 1L))
        var now = noonUtcMs
        val service = HaokeUpdateService(
            identity = stableIdentity,
            verifier = newVerifier(kp),
            store = store,
            fetch = { currentEnvelope },
            clockMs = { now }
        )

        val first = service.check(manual = true)
        assertEquals(HaokeUpdateCheckStatus.AVAILABLE, first.status)

        currentEnvelope = signEnvelope(kp, emptyStatusPayloadJson("withdrawn", revision = 2L))
        val second = service.check(manual = true)
        assertEquals(HaokeUpdateCheckStatus.CURRENT, second.status)
        assertEquals(null, second.release)
    }

    @Test
    fun rejectsTamperedSignatureUnknownKeyForeignProductWrongChannelAndWrongCert() {
        val kp = generateKeyPair()
        val verifier = newVerifier(kp)

        val badCases = listOf(
            // Tampered signature
            signEnvelope(kp, publishedPayloadJson(), tamperSig = true),
            // Unknown keyId
            signEnvelope(kp, publishedPayloadJson(), keyId = "wrong-key"),
            // Foreign product softwareId (e.g. Anx Reader)
            signEnvelope(kp, publishedPayloadJson(softwareId = "cb0f1ec12d427d53")),
            // QA channel payload sent to stable client
            signEnvelope(kp, publishedPayloadJson(appId = HaokeUpdateController.QA_APPLICATION_ID, channel = "qa")),
            // Wrong signing cert
            signEnvelope(kp, publishedPayloadJson(certSha256 = otherCert)),
            // Non-haoke.org URL
            signEnvelope(kp, publishedPayloadJson(pageUrl = "https://evil.example/software/$testSoftwareId/releases/ufm-haoke-build-4")),
            // URL with query string
            signEnvelope(kp, publishedPayloadJson(pageUrl = "https://haoke.org/software/$testSoftwareId/releases/ufm-haoke-build-4?x=1")),
            // Control char in notes
            signEnvelope(kp, publishedPayloadJson(notesZh = "bad\u0007text")),
            // Expired manifest
            signEnvelope(kp, publishedPayloadJson(issuedAt = "2026-12-13T10:00:00Z", expiresAt = "2026-12-14T10:00:00Z")),
            // Over 48h validity
            signEnvelope(kp, publishedPayloadJson(issuedAt = "2026-12-15T10:00:00Z", expiresAt = "2026-12-18T10:00:00Z")),
            // Future issuedAt beyond 5m skew
            signEnvelope(kp, publishedPayloadJson(issuedAt = "2026-12-15T12:10:00Z", expiresAt = "2026-12-16T10:00:00Z")),
            // Invalid calendar date Feb 30
            signEnvelope(kp, publishedPayloadJson(issuedAt = "2026-02-30T10:00:00Z", expiresAt = "2026-03-01T10:00:00Z"))
        )

        for (bad in badCases) {
            var rejected = false
            try {
                verifier.verify(bad, stableIdentity, noonUtcMs)
            } catch (_: HaokeUpdateValidationException) {
                rejected = true
            }
            assertTrue("Expected manifest to be rejected", rejected)
        }
    }

    @Test
    fun rejectsIncompatibleSdkOrAbi() = runBlocking {
        val kp = generateKeyPair()
        val store = MemoryStore()
        val sdkTooHigh = HaokeUpdateService(
            identity = stableIdentity.copy(sdk = 29),
            verifier = newVerifier(kp),
            store = store,
            fetch = { signEnvelope(kp, publishedPayloadJson(minSdk = 33)) },
            clockMs = { noonUtcMs }
        )
        assertEquals(HaokeUpdateCheckStatus.INCOMPATIBLE, sdkTooHigh.check(manual = true).status)

        val abiMismatch = HaokeUpdateService(
            identity = stableIdentity.copy(abis = listOf("arm64-v8a")),
            verifier = newVerifier(kp),
            store = MemoryStore(),
            fetch = { signEnvelope(kp, publishedPayloadJson(abis = listOf("x86_64"))) },
            clockMs = { noonUtcMs }
        )
        assertEquals(HaokeUpdateCheckStatus.INCOMPATIBLE, abiMismatch.check(manual = true).status)
    }

    @Test
    fun enforcesRollbackAndSameRevisionDigestWhileAllowingExpiryRenewal() = runBlocking {
        val kp = generateKeyPair()
        val store = MemoryStore()
        var env = signEnvelope(kp, publishedPayloadJson(revision = 3L, issuedAt = "2026-12-15T10:00:00Z", expiresAt = "2026-12-16T10:00:00Z"))
        val service = HaokeUpdateService(
            identity = stableIdentity,
            verifier = newVerifier(kp),
            store = store,
            fetch = { env },
            clockMs = { noonUtcMs }
        )

        assertEquals(HaokeUpdateCheckStatus.AVAILABLE, service.check(manual = true).status)

        // Same revision with renewed validity timestamps and identical content -> ALLOWED
        env = signEnvelope(kp, publishedPayloadJson(revision = 3L, issuedAt = "2026-12-15T11:30:00Z", expiresAt = "2026-12-16T11:30:00Z"))
        assertEquals(HaokeUpdateCheckStatus.AVAILABLE, service.check(manual = true).status)

        // Same revision with modified notes -> REJECTED
        env = signEnvelope(kp, publishedPayloadJson(revision = 3L, notesZh = "被篡改的说明"))
        assertEquals(HaokeUpdateCheckStatus.INVALID, service.check(manual = true).status)

        // Older revision rollback -> REJECTED
        env = signEnvelope(kp, publishedPayloadJson(revision = 2L))
        assertEquals(HaokeUpdateCheckStatus.INVALID, service.check(manual = true).status)
    }

    @Test
    fun enforcesDebounceBoundaryPresentationLaterIgnoreManualBypassAndMigration() = runBlocking {
        val kp = generateKeyPair()
        val store = MemoryStore()
        // Pre-seed legacy lastAttempt field alongside an older checkpoint
        store.data[stableIdentity.storageKey] = StrictJson.encode(mapOf("lastAttempt" to 12345L))

        var now = noonUtcMs
        var env = signEnvelope(kp, publishedPayloadJson(revision = 1L, versionCode = 336L))
        val service = HaokeUpdateService(
            identity = stableIdentity,
            verifier = newVerifier(kp),
            store = store,
            fetch = { env },
            clockMs = { now }
        )

        val first = service.check(manual = false)
        assertEquals(HaokeUpdateCheckStatus.AVAILABLE, first.status)
        assertFalse(store.data[stableIdentity.storageKey]!!.contains("lastAttempt"))

        // Debounced within 60s for automatic check
        now += 20_000L
        val debounced = service.check(manual = false)
        assertEquals(HaokeUpdateCheckStatus.SKIPPED, debounced.status)
        assertTrue((debounced.retryAfterMs ?: 0L) > 0L)

        // Presentation boundary rollback when route becomes unsafe before show()
        var routeSafe = false
        val notShown = service.present(first, automatic = true, canPresent = { routeSafe }, show = {})
        assertFalse(notShown)

        // Presentation boundary rollback when show() throws
        routeSafe = true
        var threw = false
        try {
            service.present(first, automatic = true, canPresent = { true }, show = { error("window closed") })
        } catch (_: IllegalStateException) {
            threw = true
        }
        assertTrue(threw)

        // After clean show(), same version is suppressed automatically after debounce expires
        assertTrue(service.present(first, automatic = true, canPresent = { true }, show = {}))
        now += 70_000L
        assertEquals(HaokeUpdateCheckStatus.SKIPPED, service.check(manual = false).status)

        // Explicit Later re-arms same version after 24h
        assertTrue(service.snooze(first.release!!))
        now += 70_000L
        assertEquals(HaokeUpdateCheckStatus.SKIPPED, service.check(manual = false).status)
        now += HaokeUpdateService.SNOOZE_DURATION_MS + 10_000L
        // Renew manifest expiry to match advanced clock
        env = signEnvelope(
            kp,
            publishedPayloadJson(
                revision = 1L,
                versionCode = 336L,
                issuedAt = "2026-12-16T10:00:00Z",
                expiresAt = "2026-12-17T10:00:00Z"
            )
        )
        assertEquals(HaokeUpdateCheckStatus.AVAILABLE, service.check(manual = false).status)

        // Explicit Ignore suppresses automatically, but manual check bypasses Ignore
        assertTrue(service.ignore(first.release!!))
        now += 70_000L
        assertEquals(HaokeUpdateCheckStatus.SKIPPED, service.check(manual = false).status)
        assertEquals(HaokeUpdateCheckStatus.AVAILABLE, service.check(manual = true).status)

        // Genuinely newer version remains eligible automatically despite older version ignored
        env = signEnvelope(
            kp,
            publishedPayloadJson(
                revision = 2L,
                releaseId = "ufm-haoke-build-5",
                versionCode = 338L,
                versionName = "2.3.3-haoke.5",
                issuedAt = "2026-12-16T10:00:00Z",
                expiresAt = "2026-12-17T10:00:00Z"
            )
        )
        now += 70_000L
        val newer = service.check(manual = false)
        assertEquals(HaokeUpdateCheckStatus.AVAILABLE, newer.status)
        assertEquals(338L, newer.release!!.versionCode)

        // Storage write failure fails closed cleanly
        store.failWrites = true
        assertFalse(service.present(newer, automatic = true, canPresent = { true }, show = {}))
    }
}
