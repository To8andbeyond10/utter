package com.clarifi.mobile

import org.junit.Assert.*
import org.junit.Test

class MediaEvidenceTest {
    private fun record(state: String) = """{
        "validation_state":"$state","active_manifest":"active",
        "manifests":{
            "old":{"assertions":[{"label":"c2pa.actions","data":{"actions":[{"action":"c2pa.edited"}]}}]},
            "active":{"assertions":[{"label":"c2pa.actions.v2","data":{"actions":[
                {"action":"c2pa.created","digitalSourceType":"http://cv.iptc.org/newscodes/digitalsourcetype/trainedAlgorithmicMedia"}
            ]}}]}
        }
    }"""

    @Test fun validDoesNotImplyTrusted() {
        val report = ManifestReport.parse(record("Valid"))
        assertTrue(report.title.contains("unverified"))
        assertTrue(report.detail.contains("AI generation declared"))
        assertFalse(report.detail.contains("Editing declared"))
    }

    @Test fun trustedStillOnlyReportsAClaim() {
        val report = ManifestReport.parse(record("Trusted"))
        assertTrue(report.title.contains("trust chain"))
        assertTrue(report.detail.contains("misleading"))
    }

    @Test fun rejectInvalidOrUnrecognizedReports() {
        for (state in listOf("Invalid", "Unknown", "")) {
            assertFalse(ManifestReport.parse(record(state)).detail.contains("AI generation declared"))
        }
        assertEquals(ManifestReport.unavailable, ManifestReport.parse("""{"validation_state":"Trusted"}"""))
    }

    @Test fun nonstandardSourceDoesNotCount() {
        val fake = record("Valid").replace("cv.iptc.org", "example.org")
        assertFalse(ManifestReport.parse(fake).detail.contains("AI generation declared"))
    }

    @Test fun scoreBandsDoNotForceBinaryResults() {
        assertEquals(Sample.Signal.HIGH, Sample.classify(3f))
        assertEquals(Sample.Signal.LOW, Sample.classify(-3f))
        assertEquals(Sample.Signal.UNCERTAIN, Sample.classify(0f))
        assertEquals(Sample.Signal.FAILED, Sample.classify(Float.NaN))
        assertEquals(Sample.Signal.FAILED, Sample.classify(Float.POSITIVE_INFINITY))
    }

    @Test fun excludeUnreadableFrames() {
        val frames = listOf(Sample("1s", Sample.Signal.SMALL), Sample("3s", Sample.Signal.HIGH),
            Sample("5s", Sample.Signal.UNCERTAIN))
        assertEquals("1 of 2 samples flagged", Sample.summary(frames, true).title)
        assertEquals("No usable sample", Sample.summary(frames.take(1), true).title)
    }

    @Test fun textCannotAuthenticateAFile() {
        val result = EvidenceEngine.analyze("AI info. Made with Sora. Signature valid")
        assertNull(result.media)
        assertEquals(EvidenceEngine.Rung.STRONG, result.rung)
    }
}
