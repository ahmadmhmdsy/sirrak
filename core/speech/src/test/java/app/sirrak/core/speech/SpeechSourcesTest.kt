package app.sirrak.core.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechSourcesTest {

    private fun repo(input: String): SpeechRepo =
        (SpeechSourceParser.huggingFaceRepo(input) as SpeechRepoParse.Ready).repo

    private fun repoReason(input: String): String =
        (SpeechSourceParser.huggingFaceRepo(input) as SpeechRepoParse.Rejected).reason

    private fun zipLink(input: String): SpeechLinkResult.Zip =
        SpeechSourceParser.link(input) as SpeechLinkResult.Zip

    private fun linkReason(input: String): String =
        (SpeechSourceParser.link(input) as SpeechLinkResult.Rejected).reason

    @Test
    fun `accepts a Hugging Face repo id`() {
        val parsed = repo("csukuangfj/sherpa-onnx-whisper-tiny.en")

        assertEquals("csukuangfj/sherpa-onnx-whisper-tiny.en", parsed.id)
        assertEquals("main", parsed.revision)
        assertEquals("csukuangfj", parsed.owner)
        assertEquals("sherpa-onnx-whisper-tiny.en", parsed.name)
    }

    @Test
    fun `accepts a repo URL with a trailing slash and reads main`() {
        val parsed = repo("https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/")

        assertEquals("csukuangfj/sherpa-onnx-whisper-small", parsed.id)
        assertEquals("main", parsed.revision)
    }

    @Test
    fun `accepts the hf short host and an explicit tree revision`() {
        assertEquals("owner/model", repo("https://hf.co/owner/model").id)
        assertEquals("dev", repo("https://huggingface.co/owner/model/tree/dev").revision)
        assertEquals("main", repo("https://huggingface.co/owner/model/tree/main/").revision)
    }

    @Test
    fun `repo id is case-sensitive data while the host is not`() {
        assertEquals("Owner/Model", repo("https://HUGGINGFACE.CO/Owner/Model").id)
    }

    @Test
    fun `refuses a blank or malformed repo field`() {
        assertEquals(SpeechReasons.SOURCE_EMPTY, repoReason("   "))
        assertEquals(SpeechReasons.SOURCE_INVALID_REPO, repoReason("owner"))
        assertEquals(SpeechReasons.SOURCE_INVALID_REPO, repoReason("owner/name/extra"))
        assertEquals(SpeechReasons.SOURCE_INVALID_REPO, repoReason("owner / name"))
        assertEquals(SpeechReasons.SOURCE_INVALID_REPO, repoReason("http://huggingface.co/owner/name"))
        assertEquals(
            SpeechReasons.SOURCE_INVALID_REPO,
            repoReason("https://huggingface.co/datasets/owner/name"),
        )
        assertEquals(
            SpeechReasons.SOURCE_INVALID_REPO,
            repoReason("https://huggingface.co/owner/name/blob/main/file.onnx"),
        )
        assertEquals(
            SpeechReasons.SOURCE_INVALID_REPO,
            repoReason("https://github.com/owner/name"),
        )
    }

    @Test
    fun `classifies a direct GitHub release zip link`() {
        val link = zipLink("https://github.com/owner/repo/releases/download/v1/whisper-small.zip")

        assertEquals("whisper-small.zip", link.fileName)
        assertEquals("github.com", link.host)
    }

    @Test
    fun `ignores a query string when reading the zip name`() {
        val link = zipLink("https://example.org/files/whisper.zip?download=1")

        assertEquals("whisper.zip", link.fileName)
        assertEquals("example.org", link.host)
    }

    @Test
    fun `accepts a zip served from the hub through the link source`() {
        val link = zipLink("https://huggingface.co/owner/model/resolve/main/whisper-tiny.zip")

        assertEquals("whisper-tiny.zip", link.fileName)
    }

    @Test
    fun `refuses unsupported archive formats with their own reason`() {
        assertEquals(
            SpeechReasons.SOURCE_UNSUPPORTED_ARCHIVE,
            linkReason("https://example.org/whisper.tar.bz2"),
        )
        assertEquals(
            SpeechReasons.SOURCE_UNSUPPORTED_ARCHIVE,
            linkReason("https://example.org/whisper.tar.gz"),
        )
        assertEquals(
            SpeechReasons.SOURCE_UNSUPPORTED_ARCHIVE,
            linkReason("https://example.org/whisper.7z"),
        )
    }

    @Test
    fun `refuses a single model file link because one file is not a set`() {
        assertEquals(
            SpeechReasons.SOURCE_SINGLE_FILE,
            linkReason("https://example.org/tiny.en-encoder.int8.onnx"),
        )
        assertEquals(
            SpeechReasons.SOURCE_SINGLE_FILE,
            linkReason("https://example.org/tiny.en-tokens.txt"),
        )
    }

    @Test
    fun `refuses a link that is not an archive`() {
        assertEquals(
            SpeechReasons.SOURCE_NOT_ARCHIVE,
            linkReason("https://example.org/files/readme.md"),
        )
        assertEquals(
            SpeechReasons.SOURCE_NOT_ARCHIVE,
            linkReason("https://example.org/"),
        )
    }

    @Test
    fun `refuses plain http and non-http schemes`() {
        assertEquals(
            SpeechReasons.SOURCE_UNSUPPORTED_SCHEME,
            linkReason("http://example.org/whisper.zip"),
        )
        assertEquals(
            SpeechReasons.SOURCE_UNSUPPORTED_SCHEME,
            linkReason("ftp://example.org/whisper.zip"),
        )
    }

    @Test
    fun `refuses an invalid, relative or overlong URL`() {
        assertEquals(SpeechReasons.SOURCE_INVALID_URL, linkReason("not a url"))
        assertEquals(SpeechReasons.SOURCE_INVALID_URL, linkReason("model.zip"))
        assertEquals(SpeechReasons.SOURCE_EMPTY, linkReason(""))
        assertEquals(
            SpeechReasons.SOURCE_INVALID_URL,
            linkReason("https://user:secret@example.org/whisper.zip"),
        )
        assertEquals(
            SpeechReasons.SOURCE_INVALID_URL,
            linkReason("https://example.org:8443/whisper.zip"),
        )
        val long = "https://example.org/" + "a".repeat(SpeechSourceLimits.MAX_URL_LENGTH) + ".zip"
        assertEquals(SpeechReasons.SOURCE_INVALID_URL, linkReason(long))
    }

    @Test
    fun `points a hub page in the link field at the Hugging Face source`() {
        assertEquals(
            SpeechReasons.SOURCE_HUGGINGFACE_IN_LINK,
            linkReason("https://huggingface.co/owner/model"),
        )
    }

    @Test
    fun `blank link is empty, not invalid`() {
        assertTrue(SpeechSourceParser.link("   ") is SpeechLinkResult.Rejected)
        assertEquals(SpeechReasons.SOURCE_EMPTY, linkReason("   "))
    }
}
