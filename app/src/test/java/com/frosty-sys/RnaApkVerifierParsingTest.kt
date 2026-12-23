package com.frostysys

import com.frostysys.util.RnaApkVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RnaApkVerifierParsingTest {

    private val hashA = "a".repeat(64)
    private val hashB = "b".repeat(64)

    @Test
    fun parsesSha256SumsWithBasenameNormalization() {
        val sample = """
            # Release checksums
            $hashA  ./apks/RNA-v4.1.8-github.apk
            $hashB *RNA-Plugin-v0.03-github.apk
            not-a-valid-hash  RNA-v4.1.8-github.apk
        """.trimIndent()

        assertEquals(hashA, RnaApkVerifier.parseSha256Sums(sample, "RNA-v4.1.8-github.apk"))
        assertEquals(hashB, RnaApkVerifier.parseSha256Sums(sample, "sub/RNA-Plugin-v0.03-github.apk"))
        assertNull(RnaApkVerifier.parseSha256Sums(sample, "missing.apk"))
    }

    @Test
    fun derivesChecksumsUrlOnlyFromOriginalReleaseHosts() {
        assertEquals(
            "https://github.com/frosty-sys/rnatv/releases/download/v4.1.8/SHA256SUMS.txt",
            RnaApkVerifier.deriveChecksumsUrl(
                "https://github.com/frosty-sys/rnatv/releases/download/v4.1.8/RNA-Plugin-v0.03-github.apk"
            )
        )
        assertNull(
            RnaApkVerifier.deriveChecksumsUrl(
                "https://objects.githubusercontent.com/github-production-release-asset-123/RNA-Plugin-v0.03-github.apk?sig=abc"
            )
        )
        assertNull(
            RnaApkVerifier.deriveChecksumsUrl(
                "https://release-assets.githubusercontent.com/some/path/RNA-v4.1.8-github.apk"
            )
        )
        assertNull(
            RnaApkVerifier.deriveChecksumsUrl(
                "http://github.com/frosty-sys/rnatv/releases/download/v4.1.8/RNA-v4.1.8-github.apk"
            )
        )
    }

    @Test
    fun versionCheckUsesOnlyTargetPackageVersionCode() {
        // First-time RNA Plugin install (target not installed -> 0L) must allow vCode 3 even when RNA TV is 418
        assertTrue(RnaApkVerifier.isVersionAllowed(archiveVersionCode = 3L, installedTargetVersionCode = 0L, strictlyNewerRequired = false))
        assertTrue(RnaApkVerifier.isVersionAllowed(archiveVersionCode = 3L, installedTargetVersionCode = 2L, strictlyNewerRequired = false))
        assertFalse(RnaApkVerifier.isVersionAllowed(archiveVersionCode = 1L, installedTargetVersionCode = 2L, strictlyNewerRequired = false))
        assertTrue(RnaApkVerifier.isVersionAllowed(archiveVersionCode = 418L, installedTargetVersionCode = 417L, strictlyNewerRequired = true))
        assertFalse(RnaApkVerifier.isVersionAllowed(archiveVersionCode = 417L, installedTargetVersionCode = 417L, strictlyNewerRequired = true))
    }

    @Test
    fun trustedReleaseHostValidationRejectsCleartextAndUnknownHosts() {
        assertTrue(RnaApkVerifier.isTrustedReleaseUrl("https://github.com/frosty-sys/rnatv/releases/download/v4.1.8/RNA-v4.1.8-github.apk"))
        assertTrue(RnaApkVerifier.isTrustedReleaseUrl("https://frosty-sys.github.io/rnatv/update/SHA256SUMS.txt"))
        assertFalse(RnaApkVerifier.isTrustedReleaseUrl("http://frosty-sys.github.io/rnatv/update.json"))
        assertFalse(RnaApkVerifier.isTrustedReleaseUrl("https://evil.example.com/RNA-v4.1.8-github.apk"))
    }
}
