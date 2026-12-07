package com.obitoabyss.bandit

import com.obitoabyss.bandit.updater.GitHubUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdaterLogicTest {

    @Test
    fun isNewerVersion_handlesStableAndPreReleaseSemVer() {
        assertTrue(GitHubUpdater.isNewerVersion("1.0.1", "1.0.0"))
        assertTrue(GitHubUpdater.isNewerVersion("v1.1.0", "1.0.9"))
        assertFalse(GitHubUpdater.isNewerVersion("1.0.0", "1.0.0"))
        assertFalse(GitHubUpdater.isNewerVersion("1.0.0", "1.0.1"))

        // Pre-release precedence per SemVer 2.0
        assertTrue(GitHubUpdater.isNewerVersion("1.0.0", "1.0.0-beta.1"))
        assertFalse(GitHubUpdater.isNewerVersion("1.0.0-beta.1", "1.0.0"))
        assertTrue(GitHubUpdater.isNewerVersion("1.0.0-rc.1", "1.0.0-beta.2"))
        assertTrue(GitHubUpdater.isNewerVersion("1.0.0-beta.10", "1.0.0-beta.2"))
    }

    @Test
    fun parseDigestField_extractsValidSha256Only() {
        val valid = "a".repeat(64)
        assertEquals(valid, GitHubUpdater.parseDigestField("sha256:$valid"))
        assertNull(GitHubUpdater.parseDigestField("md5:$valid"))
        assertNull(GitHubUpdater.parseDigestField("sha256:tooshort"))
        assertNull(GitHubUpdater.parseDigestField(null))
    }

    @Test
    fun extractSha256FromReleaseNotes_matchesExactApkAsset() {
        val hash1 = "1".repeat(64)
        val hash2 = "2".repeat(64)
        val body = """
            ### APK Checksums (SHA-256)
            ```
            $hash1  Bandit-v1.0.1-debug.apk
            $hash2  Bandit-v1.0.1.apk
            ```
        """.trimIndent()
        assertEquals(hash2, GitHubUpdater.extractSha256FromReleaseNotes(body, "Bandit-v1.0.1.apk"))
    }
}
