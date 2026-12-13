package com.clarifi.mobile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A single in-memory result. All transitions happen on the main thread. */
object AnalysisSession {
    data class Check(val id: Long, val result: EvidenceEngine.Result?)

    var current by mutableStateOf<Check?>(null)
        private set
    private var sequence = 0L

    fun begin(): Long {
        val id = ++sequence
        current = Check(id, null)
        return id
    }

    fun finish(id: Long, result: EvidenceEngine.Result): Boolean {
        if (current?.id != id || current?.result != null) return false
        current = Check(id, result)
        return true
    }

    fun submit(result: EvidenceEngine.Result) {
        finish(begin(), result)
    }

    fun clear() { current = null }
}
