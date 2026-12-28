package net.datarose.radminvpn.update

import org.json.JSONArray
import org.json.JSONObject

enum class UpdateChannel(val key: String) {
    STABLE("stable"),
    PRERELEASE("prerelease");

    companion object {
        fun from(key: String): UpdateChannel = entries.firstOrNull { it.key == key } ?: STABLE
    }
}

data class UpdateAsset(val name: String, val url: String)

data class ReleaseInfo(
    val tag: String,
    val name: String,
    val prerelease: Boolean,
    val draft: Boolean,
    val publishedAt: String,
    val htmlUrl: String,
    val assets: List<UpdateAsset>,
) {
    val versionName: String get() = tag.removePrefix("v")
    val versionCode: Long? get() = Updates.parseVersionCode(versionName)
    val apkAsset: UpdateAsset? get() = assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
    val sumsAsset: UpdateAsset? get() = assets.firstOrNull { it.name == "SHA256SUMS" }
}

enum class UpdateDecision {
    UP_TO_DATE,
    AVAILABLE,
    INSTALLED_NEWER,
}

/** Pure release parsing, comparison and checksum helpers. */
object Updates {
    private val CALVER = Regex("""^v(\d{4})\.(\d{1,2})\.(\d{1,3})(?:-([1-9]\d{0,8}))?$""")
    private val CHECKSUM = Regex("""^([0-9a-fA-F]{64})\s+\*?(.+)$""")

    /** CalVer base (YYYYMMPPP), not the APK install code after numbered previews. */
    fun parseVersionCode(versionName: String): Long? {
        val match = CALVER.matchEntire("v$versionName") ?: return null
        val year = match.groupValues[1].toInt()
        val month = match.groupValues[2].toInt()
        val patch = match.groupValues[3].toInt()
        if (month !in 1..12 || patch > 999) return null
        return year * 100_000L + month * 1_000L + patch
    }

    fun parseReleases(text: String): List<ReleaseInfo> {
        val array = JSONArray(text)
        return (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let(::parseRelease)
        }
    }

    fun parseReleaseObject(text: String): ReleaseInfo = parseRelease(JSONObject(text))

    private fun parseRelease(obj: JSONObject): ReleaseInfo {
        val assets = obj.optJSONArray("assets")?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                val asset = array.optJSONObject(index) ?: return@mapNotNull null
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (name.isNotBlank() && url.isNotBlank()) UpdateAsset(name, url) else null
            }
        }.orEmpty()
        return ReleaseInfo(
            tag = obj.optString("tag_name"),
            name = obj.optString("name"),
            prerelease = obj.optBoolean("prerelease", false),
            draft = obj.optBoolean("draft", false),
            publishedAt = obj.optString("published_at"),
            htmlUrl = obj.optString("html_url"),
            assets = assets,
        )
    }

    // Tags do not carry the APK install code. Sort previews numerically before stable.
    private val releaseOrder = compareBy<String> { parseVersionCode(it) }
        .thenBy { it.substringAfter('-', "").toIntOrNull() ?: Int.MAX_VALUE }

    fun pick(releases: List<ReleaseInfo>, channel: UpdateChannel): ReleaseInfo? = releases
        .filter { !it.draft && !it.tag.startsWith("pr-") && it.apkAsset != null && it.versionCode != null }
        .filter { channel == UpdateChannel.PRERELEASE || (!it.prerelease && '-' !in it.versionName) }
        .maxWithOrNull(compareBy<ReleaseInfo, String>(releaseOrder) { it.versionName }.thenBy { it.publishedAt })

    fun decideUpdate(release: ReleaseInfo, installedVersionName: String, installedVersionCode: Long): UpdateDecision {
        val code = release.versionCode ?: return UpdateDecision.UP_TO_DATE
        val comparison = if (parseVersionCode(installedVersionName) != null) {
            releaseOrder.compare(release.versionName, installedVersionName)
        } else {
            code.compareTo(installedVersionCode)
        }
        return when {
            comparison > 0 -> UpdateDecision.AVAILABLE
            comparison < 0 -> UpdateDecision.INSTALLED_NEWER
            release.versionName != installedVersionName -> UpdateDecision.AVAILABLE
            else -> UpdateDecision.UP_TO_DATE
        }
    }

    fun sha256For(sumsText: String, apkName: String): String? {
        for (line in sumsText.lineSequence()) {
            val match = CHECKSUM.matchEntire(line.trim()) ?: continue
            if (match.groupValues[2].trim() == apkName) return match.groupValues[1].lowercase()
        }
        return null
    }
}
