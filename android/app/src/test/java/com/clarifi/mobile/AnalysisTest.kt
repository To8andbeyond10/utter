package com.clarifi.mobile

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class AnalysisTest {
    @After fun reset() = AnalysisSession.clear()

    @Test fun captionCases() = CaptionChecks.main(emptyArray())

    @Test fun linkOnlyHasItsOwnStatus() {
        val result = EvidenceEngine.analyze("https://example.org/ai-generated/#AIArt")
        assertEquals(EvidenceEngine.Status.LINK_ONLY, result.status)
        assertTrue(result.evidence.isEmpty())
        assertEquals(0, result.wordCount)
    }

    @Test fun ignoreUrlsInPastedText() {
        val result = EvidenceEngine.analyze("I shot this #AIArt https://example.org/#Sora")
        assertTrue(result.skippedLinks)
        assertEquals("AI hashtags", result.evidence.single().kind)
        assertEquals("#AIArt", result.evidence.single().description)
        assertEquals(4, result.wordCount)
    }

    @Test fun onlyCountEachLabelOnce() {
        val result = EvidenceEngine.analyze("Creator labeled as AI-generated")
        assertEquals(EvidenceEngine.Rung.POSSIBLE, result.rung)
        assertEquals("Label-like text", result.evidence.single().kind)
    }

    @Test fun truncationIsVisible() {
        val result = EvidenceEngine.analyze("okay ".repeat(2400) + "made with AI")
        assertTrue(result.truncated)
        assertEquals(EvidenceEngine.Rung.NONE, result.rung)
        assertTrue(result.summary.contains("12,000"))
    }

    @Test fun lateResultCannotReplaceNewerCheck() {
        val old = AnalysisSession.begin()
        val latest = EvidenceEngine.analyze("Made with Sora")
        AnalysisSession.submit(latest)
        assertFalse(AnalysisSession.finish(old, EvidenceEngine.failure("timeout")))
        assertSame(latest, AnalysisSession.current?.result)
    }

    @Test fun clearingInFlightCheckPreventsItFromReappearing() {
        val pending = AnalysisSession.begin()
        AnalysisSession.clear()
        assertFalse(AnalysisSession.finish(pending, EvidenceEngine.analyze("#AIArt")))
        assertNull(AnalysisSession.current)
    }

    @Test fun repeatedSharesAreFreshChecks() {
        val result = EvidenceEngine.analyze("AI info")
        AnalysisSession.submit(result)
        val first = AnalysisSession.current!!.id
        AnalysisSession.submit(result)
        assertNotEquals(first, AnalysisSession.current!!.id)
    }

    @Test fun completedChecksIgnoreTimeouts() {
        val id = AnalysisSession.begin()
        assertTrue(AnalysisSession.finish(id, EvidenceEngine.analyze("Made with AI")))
        assertFalse(AnalysisSession.finish(id, EvidenceEngine.failure("timeout")))
        assertEquals(EvidenceEngine.Rung.STRONG, AnalysisSession.current?.result?.rung)
    }
}
