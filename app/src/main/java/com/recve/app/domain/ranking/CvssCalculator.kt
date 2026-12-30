package com.recve.app.domain.ranking

import kotlin.math.floor

/**
 * Computes a CVSS base score from a vector string, per the FIRST.org specification:
 * v3.0 / v3.1 directly, and v4.0 via [CvssV4]. Returns null for vectors it cannot parse
 * (e.g. CVSS v2), so the caller can fall back to other signals.
 */
object CvssCalculator {

    private val av = mapOf("N" to 0.85, "A" to 0.62, "L" to 0.55, "P" to 0.20)
    private val ac = mapOf("L" to 0.77, "H" to 0.44)
    private val prUnchanged = mapOf("N" to 0.85, "L" to 0.62, "H" to 0.27)
    private val prChanged = mapOf("N" to 0.85, "L" to 0.68, "H" to 0.50)
    private val ui = mapOf("N" to 0.85, "R" to 0.62)
    private val cia = mapOf("H" to 0.56, "L" to 0.22, "N" to 0.00)

    fun baseScore(vector: String?): Double? {
        if (vector == null) return null
        if (vector.startsWith("CVSS:4.0")) return CvssV4.baseScore(vector)
        if (!vector.startsWith("CVSS:3")) return null

        val m = HashMap<String, String>()
        for (part in vector.split("/")) {
            val kv = part.split(":")
            if (kv.size == 2) m[kv[0]] = kv[1]
        }

        val scopeChanged = m["S"] == "C"
        val avV = av[m["AV"]] ?: return null
        val acV = ac[m["AC"]] ?: return null
        val prV = (if (scopeChanged) prChanged else prUnchanged)[m["PR"]] ?: return null
        val uiV = ui[m["UI"]] ?: return null
        val cV = cia[m["C"]] ?: return null
        val iV = cia[m["I"]] ?: return null
        val aV = cia[m["A"]] ?: return null

        val iss = 1.0 - ((1.0 - cV) * (1.0 - iV) * (1.0 - aV))
        val impact = if (scopeChanged) {
            7.52 * (iss - 0.029) - 3.25 * Math.pow(iss - 0.02, 15.0)
        } else {
            6.42 * iss
        }
        val exploitability = 8.22 * avV * acV * prV * uiV

        if (impact <= 0) return 0.0
        val raw = if (scopeChanged) {
            minOf(1.08 * (impact + exploitability), 10.0)
        } else {
            minOf(impact + exploitability, 10.0)
        }
        return roundUp1(raw)
    }

    /** CVSS "Roundup": round up to one decimal place, avoiding float error. */
    private fun roundUp1(input: Double): Double {
        val intInput = Math.round(input * 100_000.0)
        return if (intInput % 10_000L == 0L) {
            intInput / 100_000.0
        } else {
            (floor(intInput / 10_000.0) + 1.0) / 10.0
        }
    }
}
