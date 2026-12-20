package com.zerointerrupt.clicker.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateCheckerTest {

    @Test
    fun normalizeVersion_stripsPrefixSuffixAndWhitespace() {
        assertEquals("2.5.6", GitHubUpdateChecker.normalizeVersion(" v2.5.6 "))
        assertEquals("2.5.6", GitHubUpdateChecker.normalizeVersion("V2.5.6"))
        assertEquals("2.5.6", GitHubUpdateChecker.normalizeVersion("2.5.6-rc1"))
        assertEquals("2.5.6", GitHubUpdateChecker.normalizeVersion("2.5.6+20261220"))
        assertEquals("", GitHubUpdateChecker.normalizeVersion("   "))
    }

    @Test
    fun isNewerVersion_comparesNumericSegmentsCorrectly() {
        assertTrue(GitHubUpdateChecker.isNewerVersion("v2.5.6", "2.5.5"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v2.5.5", "2.5.6"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("2.5.10", "2.5.9"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("2.5.9", "2.5.10"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("2.6.0", "2.5.6"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("2.5.6", "2.5"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("2.5.6", "2.5.6"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("2.5.6", "v2.5.6-rc1"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("garbage", "2.5.6"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("2.5.6", "garbage"))
    }
}
