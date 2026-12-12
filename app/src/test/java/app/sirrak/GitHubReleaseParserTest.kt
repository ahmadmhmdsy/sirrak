package app.sirrak

import app.sirrak.core.runtime.UpdateCheckResult
import app.sirrak.core.runtime.UpdateFailureReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubReleaseParserTest {

    private fun releaseJson(
        tag: String,
        url: String = "https://github.com/ahmadmhmdsy/sirrak/releases/tag/" + tag,
        draft: Boolean = false,
        prerelease: Boolean = false,
        publishedAt: String? = "2026-12-12T16:16:00Z",
    ): String = buildString {
        append("{")
        append("\"tag_name\":\"").append(tag).append("\",")
        append("\"html_url\":\"").append(url).append("\",")
        append("\"draft\":").append(draft).append(",")
        append("\"prerelease\":").append(prerelease)
        if (publishedAt != null) append(",\"published_at\":\"").append(publishedAt).append("\"")
        append(",\"body\":\"notes that must not be stored\"}")
    }

    @Test
    fun newerTagIsAnAvailableRelease() {
        val result = GitHubReleaseParser.parse(releaseJson("v2.4.0"), "2.3.0")
        assertTrue(result is UpdateCheckResult.Available)
        val release = (result as UpdateCheckResult.Available).release
        assertEquals("2.4.0", release.versionName)
        assertEquals("v2.4.0", release.tagName)
        assertEquals("https://github.com/ahmadmhmdsy/sirrak/releases/tag/v2.4.0", release.releaseUrl)
        assertEquals("2026-12-12T16:16:00Z", release.publishedAt)
    }

    @Test
    fun currentTagIsUpToDate() {
        val result = GitHubReleaseParser.parse(releaseJson("v2.3.0"), "2.3.0")
        assertEquals(UpdateCheckResult.UpToDate("2.3.0"), result)
    }

    @Test
    fun olderTagIsNotAnUpdate() {
        val result = GitHubReleaseParser.parse(releaseJson("v2.2.9"), "2.3.0")
        assertEquals(UpdateCheckResult.UpToDate("2.3.0"), result)
    }

    @Test
    fun draftAndPrereleaseAreNeverAnnounced() {
        assertEquals(
            UpdateCheckResult.UpToDate("2.3.0"),
            GitHubReleaseParser.parse(releaseJson("v9.9.9", draft = true), "2.3.0"),
        )
        assertEquals(
            UpdateCheckResult.UpToDate("2.3.0"),
            GitHubReleaseParser.parse(releaseJson("v9.9.9", prerelease = true), "2.3.0"),
        )
    }

    @Test
    fun unusableAnswersAreTypedFailuresNotCrashes() {
        assertEquals(
            UpdateCheckResult.Failed(UpdateFailureReason.UNREADABLE),
            GitHubReleaseParser.parse("not json", "2.3.0"),
        )
        assertEquals(
            UpdateCheckResult.Failed(UpdateFailureReason.UNREADABLE),
            GitHubReleaseParser.parse(releaseJson("latest"), "2.3.0"),
        )
        assertEquals(
            UpdateCheckResult.Failed(UpdateFailureReason.UNREADABLE),
            GitHubReleaseParser.parse(releaseJson("v2.4.0", url = "http://insecure.example"), "2.3.0"),
        )
    }

    @Test
    fun unknownFieldsAreIgnoredSoGitHubCanAddThem() {
        val raw = releaseJson("v2.4.0").dropLast(1) + ",\"author\":{\"login\":\"x\"}}"
        assertTrue(GitHubReleaseParser.parse(raw, "2.3.0") is UpdateCheckResult.Available)
    }
}
