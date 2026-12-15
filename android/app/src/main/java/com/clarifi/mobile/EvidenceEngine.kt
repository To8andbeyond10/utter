package com.clarifi.mobile

/** Matches only explicit *textual* AI signals; not a classifier of pixels or authenticity. */
object EvidenceEngine {
    /**
     * How strong the *text* evidence is. Copy describes what the words say, never whether
     * the media itself is AI-made: ClariFi cannot judge pixels.
     */
    enum class Rung(val label: String, val priority: Int, val headline: String, val meaning: String) {
        NONE("No signal", 0, "No AI disclosure found",
            "ClariFi found no clear AI disclosure in these words. That doesn't mean the content is human-made."),
        POSSIBLE("Weak", 1, "A weak AI hint in the text",
            "Something in the text mentions AI, like a hashtag or label-like words. It isn't a clear disclosure."),
        LIKELY("Moderate", 2, "Several AI hints in the text",
            "Separate mentions of AI tools or tags appear together. It still isn't a direct disclosure."),
        STRONG("Strong", 3, "The text describes AI use",
            "The wording describes creation with an AI tool. It may be a quote or a comment about something else.")
    }
    enum class Status { OK, NO_TEXT, LINK_ONLY, ERROR }
    data class Evidence(val rung: Rung, val kind: String, val description: String)
    data class Result(
        val rung: Rung,
        val evidence: List<Evidence>,
        val origin: String,
        val status: Status = Status.OK,
        val wordCount: Int = 0,
        val error: String? = null,
        val skippedLinks: Boolean = false,
        val truncated: Boolean = false,
        val media: MediaEvidence? = null
    ) {
        val summary: String get() = buildString {
            if (status == Status.OK) {
                append(if (wordCount == 1) "1 word checked. " else "$wordCount words checked. ")
                if (skippedLinks) append("Links skipped. ")
            }
            if (truncated) append("Only the first 12,000 characters were checked. ")
            append("Text clues can come from comments or labels. They cannot prove who made a post.")
        }
        val headline: String get() = when (status) {
            Status.ERROR -> if (origin == "Screen check") "Couldn't check this screen" else "Couldn’t read this media"
            Status.LINK_ONLY -> "Only a link came through"
            Status.NO_TEXT -> "No readable text found"
            Status.OK -> rung.headline
        }
        val meaning: String get() = when (status) {
            Status.ERROR -> error ?: "Something went wrong."
            Status.LINK_ONLY -> "ClariFi doesn't open links. Paste the caption or choose a screenshot with the post text visible."
            Status.NO_TEXT -> "Try a clearer screenshot with the caption in view, or paste the words directly."
            Status.OK -> rung.meaning
        }
    }

    fun failure(message: String, origin: String = "Screen check") =
        Result(Rung.NONE, emptyList(), origin, Status.ERROR, 0, message)

    const val MAX_CHARS = 12_000

    fun analyze(input: String, origin: String = "Shared text"): Result {
        val signals = TextSignals(input.take(MAX_CHARS))
        val evidence = mutableListOf<Evidence>()
        signals.disclosure?.let {
            evidence += Evidence(Rung.STRONG, "Disclosure", "“${it.take(72)}”")
        }
        val tags = signals.tags.values
        if (tags.isNotEmpty()) {
            evidence += Evidence(Rung.POSSIBLE, "AI hashtags", tags.joinToString(" "))
        }
        val countPhrase = signals.phrase != null && signals.disclosure == null
        if (countPhrase) evidence += Evidence(Rung.POSSIBLE, "Mentions AI", "“${signals.phrase}”")
        signals.label?.let {
            evidence += Evidence(Rung.POSSIBLE, "Label-like text", "“$it” (unverified wording that anyone could copy)")
        }
        val weakCount = tags.size + if (countPhrase) 1 else 0
        if (weakCount >= 3 && signals.disclosure == null) {
            evidence += Evidence(Rung.LIKELY, "Combined", "$weakCount distinct hints appear together")
        }
        val sorted = evidence.sortedByDescending { it.rung.priority }
        val status = when {
            signals.words > 0 -> Status.OK
            signals.containsLink -> Status.LINK_ONLY
            else -> Status.NO_TEXT
        }
        return Result(
            sorted.firstOrNull()?.rung ?: Rung.NONE, sorted, origin, status, signals.words,
            skippedLinks = signals.containsLink, truncated = input.length > MAX_CHARS
        )
    }
}
