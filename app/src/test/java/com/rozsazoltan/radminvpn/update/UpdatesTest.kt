package com.rozsazoltan.radminvpn.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdatesTest {
    @Test
    fun parsesCalVerTagsIntoVersionCodes() {
        assertEquals(202612001L, Updates.parseVersionCode("2026.12.1"))
        assertEquals(202701000L, Updates.parseVersionCode("2027.1.0"))
        assertNull(Updates.parseVersionCode("pr-12"))
        assertNull(Updates.parseVersionCode("2026.13.0"))
        assertNull(Updates.parseVersionCode("2026.12.1000"))
    }

    @Test
    fun parsesReleasesAndPicksByChannel() {
        val releases = Updates.parseReleases(RELEASES)
        assertEquals(5, releases.size)
        assertEquals("2026.12.2", releases[0].versionName)
        assertEquals(202612002L, releases[0].versionCode)
        assertEquals("radminvpn-2026.12.2.apk", releases[0].apkAsset?.name)
        assertEquals("SHA256SUMS", releases[0].sumsAsset?.name)
        assertEquals("https://example.test/stable.apk", releases[0].apkAsset?.url)

        assertEquals("v2026.12.2", Updates.pick(releases, UpdateChannel.STABLE)?.tag)
        assertEquals("v2027.1.0", Updates.pick(releases, UpdateChannel.PRERELEASE)?.tag)
        assertEquals(UpdateChannel.STABLE, UpdateChannel.from("nightly"))
    }

    @Test
    fun parsesSingleReleaseObject() {
        val release = Updates.parseReleaseObject(
            """{"tag_name":"pr-12","name":"PR #12 build 0.0.0","prerelease":true,"draft":false,""" +
                """"published_at":"2026-12-14T10:00:00Z","html_url":"https://example.test/r",""" +
                """"assets":[{"name":"radminvpn-0.0.0-pr12.apk","browser_download_url":"https://example.test/pr.apk"}]}""",
        )
        assertEquals("pr-12", release.tag)
        assertEquals("radminvpn-0.0.0-pr12.apk", release.apkAsset?.name)
        assertNull(release.versionCode)
    }

    @Test
    fun decidesUpdatesAgainstInstalledVersion() {
        val release = Updates.parseReleases(RELEASES).first { it.tag == "v2026.12.2" }
        assertEquals(
            UpdateDecision.AVAILABLE,
            Updates.decideUpdate(release, "2026.12.1", 202612001),
        )
        assertEquals(
            UpdateDecision.UP_TO_DATE,
            Updates.decideUpdate(release, "2026.12.2", 202612002),
        )
        assertEquals(
            UpdateDecision.INSTALLED_NEWER,
            Updates.decideUpdate(release, "2026.12.3", 202612003),
        )
        assertEquals(
            UpdateDecision.AVAILABLE,
            Updates.decideUpdate(release, "0.0.0", 202612002),
        )
    }

    @Test
    fun parsesSha256Sums() {
        val first = "a".repeat(64)
        val second = "b".repeat(64)
        val sums = "$first  radminvpn-0.0.0-pr12.apk\n$second *other.apk\n"
        assertEquals(first, Updates.sha256For(sums, "radminvpn-0.0.0-pr12.apk"))
        assertEquals(second, Updates.sha256For(sums, "other.apk"))
        assertNull(Updates.sha256For(sums, "missing.apk"))
        assertNull(Updates.sha256For("not a checksum", "other.apk"))
    }

    private companion object {
        val RELEASES = """
            [
              {"tag_name":"v2026.12.2","name":"2026.12.2","prerelease":false,"draft":false,
               "published_at":"2026-12-10T10:00:00Z","html_url":"https://example.test/stable",
               "assets":[
                 {"name":"radminvpn-2026.12.2.apk","browser_download_url":"https://example.test/stable.apk"},
                 {"name":"SHA256SUMS","browser_download_url":"https://example.test/stable.sha"}
               ]},
              {"tag_name":"v2027.1.0","name":"2027.1.0","prerelease":true,"draft":false,
               "published_at":"2026-12-11T10:00:00Z","html_url":"https://example.test/pre",
               "assets":[
                 {"name":"radminvpn-2027.1.0.apk","browser_download_url":"https://example.test/pre.apk"},
                 {"name":"SHA256SUMS","browser_download_url":"https://example.test/pre.sha"}
               ]},
              {"tag_name":"pr-12","name":"PR #12","prerelease":true,"draft":false,
               "published_at":"2026-12-12T10:00:00Z","html_url":"https://example.test/pr",
               "assets":[
                 {"name":"radminvpn-0.0.0-pr12.apk","browser_download_url":"https://example.test/pr.apk"},
                 {"name":"SHA256SUMS","browser_download_url":"https://example.test/pr.sha"}
               ]},
              {"tag_name":"v2027.2.0","name":"2027.2.0","prerelease":false,"draft":true,
               "published_at":"2026-12-13T10:00:00Z","html_url":"https://example.test/draft",
               "assets":[
                 {"name":"radminvpn-2027.2.0.apk","browser_download_url":"https://example.test/draft.apk"}
               ]},
              {"tag_name":"v2027.3.0","name":"2027.3.0","prerelease":false,"draft":false,
               "published_at":"2026-12-14T10:00:00Z","html_url":"https://example.test/noapk",
               "assets":[
                 {"name":"SHA256SUMS","browser_download_url":"https://example.test/noapk.sha"}
               ]}
            ]
        """.trimIndent()
    }
}
