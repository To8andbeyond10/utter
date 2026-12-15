package com.clarifi.mobile

import org.json.JSONObject
import kotlin.math.exp

data class Finding(val title: String, val detail: String)

data class MediaEvidence(
    val credentials: Finding,
    val pixels: Finding,
    val samples: List<Sample>
)

data class Sample(val position: String, val signal: Signal) {
    enum class Signal(val label: String) {
        HIGH("AI-like patterns"), UNCERTAIN("Inconclusive"), LOW("No strong pattern"),
        SMALL("Too small"), FAILED("Unavailable")
    }
    companion object {
        // Conservative display bands. A sigmoid score has no user-facing probability meaning.
        fun classify(logit: Float): Signal {
            if (!logit.isFinite()) return Signal.FAILED
            val score = 1.0 / (1.0 + exp(-logit.toDouble()))
            return when {
                score >= 0.90 -> Signal.HIGH
                score <= 0.10 -> Signal.LOW
                else -> Signal.UNCERTAIN
            }
        }

        fun summary(samples: List<Sample>, video: Boolean): Finding {
            val usable = samples.filter { it.signal != Signal.FAILED && it.signal != Signal.SMALL }
            val hits = usable.count { it.signal == Signal.HIGH }
            val title = when {
                usable.isEmpty() -> "No usable sample"
                video -> "$hits of ${usable.size} samples flagged"
                hits > 0 -> "AI-like patterns detected"
                else -> usable.first().signal.label
            }
            val scope = if (video) "Only sampled frames were checked. Audio and movement were skipped."
                else "The model looks at the center of the image. Screenshots and edits can change its reading."
            return Finding(title, "$scope Detectra is experimental. A match or a miss can be wrong.")
        }
    }
}

object ManifestReport {
    val unavailable = Finding("Couldn’t verify credentials", "The file or its embedded record could not be read. Try an original JPEG or MP4.")
    val absent = Finding("No embedded record found", "Sharing or taking a screenshot can remove credentials. Missing credentials say nothing about AI use.")
    val screen = Finding("Original file needed", "A screen capture cannot carry the original post’s signed history. Choose the source file to check it.")

    fun parse(json: String): Finding {
        val root = JSONObject(json)
        val key = root.optString("active_manifest")
        if (key.isBlank()) return unavailable
        val active = root.optJSONObject("manifests")?.optJSONObject(key) ?: return unavailable
        val status = when (root.optString("validation_state")) {
            "Trusted" -> "Signature and trust chain valid"
            "Valid" -> "Signature valid, signer unverified"
            "Invalid" -> return Finding("Validation failed", "The embedded record failed validation. This alone does not indicate AI use.")
            else -> return unavailable
        }
        val history = linkedSetOf<String>()
        val assertions = active.optJSONArray("assertions")
        for (i in 0 until (assertions?.length() ?: 0)) {
            val assertion = assertions?.optJSONObject(i) ?: continue
            if (!assertion.optString("label").matches(Regex("c2pa[.]actions(?:[.]v[0-9]+)?"))) continue
            val actions = assertion.optJSONObject("data")?.optJSONArray("actions") ?: continue
            for (j in 0 until actions.length()) {
                val action = actions.optJSONObject(j) ?: continue
                when (action.optString("digitalSourceType")) {
                    "http://cv.iptc.org/newscodes/digitalsourcetype/trainedAlgorithmicMedia" -> history += "AI generation declared"
                    "http://cv.iptc.org/newscodes/digitalsourcetype/compositeWithTrainedAlgorithmicMedia" -> history += "AI elements declared"
                    "http://cv.iptc.org/newscodes/digitalsourcetype/digitalCapture" -> history += "Digital capture declared"
                }
                if (action.optString("action") == "c2pa.edited") history += "Editing declared"
            }
        }
        val facts = history.joinToString(" · ").ifEmpty { "No recognized source declaration" }
        return Finding(status, "$facts. Offline C2PA check of this file. A signed claim can still be misleading.")
    }
}
