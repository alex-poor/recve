package com.recve.app.domain.ranking

import kotlin.math.round

/**
 * CVSS v4.0 base-score calculator — a faithful port of FIRST.org's reference implementation
 * (cvss_score.js, cvss_lookup.js, max_composed.js, max_severity.js; BSD-2-Clause,
 * (c) FIRST, Red Hat, and contributors).
 *
 * Our advisory data supplies only base metrics, so threat/environmental metrics take their
 * "not defined" defaults (E -> A, CR/IR/AR -> H) — the standard base-score case. Returns null
 * for anything that is not a complete CVSS:4.0 base vector.
 */
internal object CvssV4 {

    private val BASE_METRICS = listOf("AV", "AC", "AT", "PR", "UI", "VC", "VI", "VA", "SC", "SI", "SA")

    fun baseScore(vector: String): Double? {
        if (!vector.startsWith("CVSS:4.0")) return null
        val sel = HashMap<String, String>()
        for (part in vector.split("/")) {
            val kv = part.split(":")
            if (kv.size == 2 && kv[0] != "CVSS") sel[kv[0]] = kv[1]
        }
        if (BASE_METRICS.any { it !in sel }) return null
        return runCatching { score(sel) }.getOrNull()
    }

    /** Metric value with v4 defaults (E/CR/IR/AR not-defined -> worst case; modified overrides). */
    private fun mv(sel: Map<String, String>, metric: String): String {
        val selected = sel[metric]
        if (metric == "E" && (selected == null || selected == "X")) return "A"
        if ((metric == "CR" || metric == "IR" || metric == "AR") && (selected == null || selected == "X")) return "H"
        val modified = sel["M$metric"]
        if (modified != null && modified != "X") return modified
        return selected ?: "X"
    }

    // Per-metric severity-level indexes (from cvss_score.js).
    private val avL = mapOf("N" to 0.0, "A" to 0.1, "L" to 0.2, "P" to 0.3)
    private val prL = mapOf("N" to 0.0, "L" to 0.1, "H" to 0.2)
    private val uiL = mapOf("N" to 0.0, "P" to 0.1, "A" to 0.2)
    private val acL = mapOf("L" to 0.0, "H" to 0.1)
    private val atL = mapOf("N" to 0.0, "P" to 0.1)
    private val vcL = mapOf("H" to 0.0, "L" to 0.1, "N" to 0.2)
    private val siL = mapOf("S" to 0.0, "H" to 0.1, "L" to 0.2, "N" to 0.3)
    private val scL = mapOf("H" to 0.1, "L" to 0.2, "N" to 0.3)
    private val crL = mapOf("H" to 0.0, "M" to 0.1, "L" to 0.2)

    private fun levelOf(metric: String, value: String): Double = when (metric) {
        "AV" -> avL.getValue(value)
        "PR" -> prL.getValue(value)
        "UI" -> uiL.getValue(value)
        "AC" -> acL.getValue(value)
        "AT" -> atL.getValue(value)
        "VC", "VI", "VA" -> vcL.getValue(value)
        "SC" -> scL.getValue(value)
        "SI", "SA" -> siL.getValue(value)
        "CR", "IR", "AR" -> crL.getValue(value)
        else -> 0.0
    }

    private val LOOKUP: Map<String, Double> = mapOf(
        "000000" to 10.0,
        "000001" to 9.9,
        "000010" to 9.8,
        "000011" to 9.5,
        "000020" to 9.5,
        "000021" to 9.2,
        "000100" to 10.0,
        "000101" to 9.6,
        "000110" to 9.3,
        "000111" to 8.7,
        "000120" to 9.1,
        "000121" to 8.1,
        "000200" to 9.3,
        "000201" to 9.0,
        "000210" to 8.9,
        "000211" to 8.0,
        "000220" to 8.1,
        "000221" to 6.8,
        "001000" to 9.8,
        "001001" to 9.5,
        "001010" to 9.5,
        "001011" to 9.2,
        "001020" to 9.0,
        "001021" to 8.4,
        "001100" to 9.3,
        "001101" to 9.2,
        "001110" to 8.9,
        "001111" to 8.1,
        "001120" to 8.1,
        "001121" to 6.5,
        "001200" to 8.8,
        "001201" to 8.0,
        "001210" to 7.8,
        "001211" to 7.0,
        "001220" to 6.9,
        "001221" to 4.8,
        "002001" to 9.2,
        "002011" to 8.2,
        "002021" to 7.2,
        "002101" to 7.9,
        "002111" to 6.9,
        "002121" to 5.0,
        "002201" to 6.9,
        "002211" to 5.5,
        "002221" to 2.7,
        "010000" to 9.9,
        "010001" to 9.7,
        "010010" to 9.5,
        "010011" to 9.2,
        "010020" to 9.2,
        "010021" to 8.5,
        "010100" to 9.5,
        "010101" to 9.1,
        "010110" to 9.0,
        "010111" to 8.3,
        "010120" to 8.4,
        "010121" to 7.1,
        "010200" to 9.2,
        "010201" to 8.1,
        "010210" to 8.2,
        "010211" to 7.1,
        "010220" to 7.2,
        "010221" to 5.3,
        "011000" to 9.5,
        "011001" to 9.3,
        "011010" to 9.2,
        "011011" to 8.5,
        "011020" to 8.5,
        "011021" to 7.3,
        "011100" to 9.2,
        "011101" to 8.2,
        "011110" to 8.0,
        "011111" to 7.2,
        "011120" to 7.0,
        "011121" to 5.9,
        "011200" to 8.4,
        "011201" to 7.0,
        "011210" to 7.1,
        "011211" to 5.2,
        "011220" to 5.0,
        "011221" to 3.0,
        "012001" to 8.6,
        "012011" to 7.5,
        "012021" to 5.2,
        "012101" to 7.1,
        "012111" to 5.2,
        "012121" to 2.9,
        "012201" to 6.3,
        "012211" to 2.9,
        "012221" to 1.7,
        "100000" to 9.8,
        "100001" to 9.5,
        "100010" to 9.4,
        "100011" to 8.7,
        "100020" to 9.1,
        "100021" to 8.1,
        "100100" to 9.4,
        "100101" to 8.9,
        "100110" to 8.6,
        "100111" to 7.4,
        "100120" to 7.7,
        "100121" to 6.4,
        "100200" to 8.7,
        "100201" to 7.5,
        "100210" to 7.4,
        "100211" to 6.3,
        "100220" to 6.3,
        "100221" to 4.9,
        "101000" to 9.4,
        "101001" to 8.9,
        "101010" to 8.8,
        "101011" to 7.7,
        "101020" to 7.6,
        "101021" to 6.7,
        "101100" to 8.6,
        "101101" to 7.6,
        "101110" to 7.4,
        "101111" to 5.8,
        "101120" to 5.9,
        "101121" to 5.0,
        "101200" to 7.2,
        "101201" to 5.7,
        "101210" to 5.7,
        "101211" to 5.2,
        "101220" to 5.2,
        "101221" to 2.5,
        "102001" to 8.3,
        "102011" to 7.0,
        "102021" to 5.4,
        "102101" to 6.5,
        "102111" to 5.8,
        "102121" to 2.6,
        "102201" to 5.3,
        "102211" to 2.1,
        "102221" to 1.3,
        "110000" to 9.5,
        "110001" to 9.0,
        "110010" to 8.8,
        "110011" to 7.6,
        "110020" to 7.6,
        "110021" to 7.0,
        "110100" to 9.0,
        "110101" to 7.7,
        "110110" to 7.5,
        "110111" to 6.2,
        "110120" to 6.1,
        "110121" to 5.3,
        "110200" to 7.7,
        "110201" to 6.6,
        "110210" to 6.8,
        "110211" to 5.9,
        "110220" to 5.2,
        "110221" to 3.0,
        "111000" to 8.9,
        "111001" to 7.8,
        "111010" to 7.6,
        "111011" to 6.7,
        "111020" to 6.2,
        "111021" to 5.8,
        "111100" to 7.4,
        "111101" to 5.9,
        "111110" to 5.7,
        "111111" to 5.7,
        "111120" to 4.7,
        "111121" to 2.3,
        "111200" to 6.1,
        "111201" to 5.2,
        "111210" to 5.7,
        "111211" to 2.9,
        "111220" to 2.4,
        "111221" to 1.6,
        "112001" to 7.1,
        "112011" to 5.9,
        "112021" to 3.0,
        "112101" to 5.8,
        "112111" to 2.6,
        "112121" to 1.5,
        "112201" to 2.3,
        "112211" to 1.3,
        "112221" to 0.6,
        "200000" to 9.3,
        "200001" to 8.7,
        "200010" to 8.6,
        "200011" to 7.2,
        "200020" to 7.5,
        "200021" to 5.8,
        "200100" to 8.6,
        "200101" to 7.4,
        "200110" to 7.4,
        "200111" to 6.1,
        "200120" to 5.6,
        "200121" to 3.4,
        "200200" to 7.0,
        "200201" to 5.4,
        "200210" to 5.2,
        "200211" to 4.0,
        "200220" to 4.0,
        "200221" to 2.2,
        "201000" to 8.5,
        "201001" to 7.5,
        "201010" to 7.4,
        "201011" to 5.5,
        "201020" to 6.2,
        "201021" to 5.1,
        "201100" to 7.2,
        "201101" to 5.7,
        "201110" to 5.5,
        "201111" to 4.1,
        "201120" to 4.6,
        "201121" to 1.9,
        "201200" to 5.3,
        "201201" to 3.6,
        "201210" to 3.4,
        "201211" to 1.9,
        "201220" to 1.9,
        "201221" to 0.8,
        "202001" to 6.4,
        "202011" to 5.1,
        "202021" to 2.0,
        "202101" to 4.7,
        "202111" to 2.1,
        "202121" to 1.1,
        "202201" to 2.4,
        "202211" to 0.9,
        "202221" to 0.4,
        "210000" to 8.8,
        "210001" to 7.5,
        "210010" to 7.3,
        "210011" to 5.3,
        "210020" to 6.0,
        "210021" to 5.0,
        "210100" to 7.3,
        "210101" to 5.5,
        "210110" to 5.9,
        "210111" to 4.0,
        "210120" to 4.1,
        "210121" to 2.0,
        "210200" to 5.4,
        "210201" to 4.3,
        "210210" to 4.5,
        "210211" to 2.2,
        "210220" to 2.0,
        "210221" to 1.1,
        "211000" to 7.5,
        "211001" to 5.5,
        "211010" to 5.8,
        "211011" to 4.5,
        "211020" to 4.0,
        "211021" to 2.1,
        "211100" to 6.1,
        "211101" to 5.1,
        "211110" to 4.8,
        "211111" to 1.8,
        "211120" to 2.0,
        "211121" to 0.9,
        "211200" to 4.6,
        "211201" to 1.8,
        "211210" to 1.7,
        "211211" to 0.7,
        "211220" to 0.8,
        "211221" to 0.2,
        "212001" to 5.3,
        "212011" to 2.4,
        "212021" to 1.4,
        "212101" to 2.4,
        "212111" to 1.2,
        "212121" to 0.5,
        "212201" to 1.0,
        "212211" to 0.3,
        "212221" to 0.1,
    )

    // Highest-severity composed vectors per equivalence class (max_composed.js).
    private val mc1 = mapOf(
        0 to listOf("AV:N/PR:N/UI:N/"),
        1 to listOf("AV:A/PR:N/UI:N/", "AV:N/PR:L/UI:N/", "AV:N/PR:N/UI:P/"),
        2 to listOf("AV:P/PR:N/UI:N/", "AV:A/PR:L/UI:P/"),
    )
    private val mc2 = mapOf(
        0 to listOf("AC:L/AT:N/"),
        1 to listOf("AC:H/AT:N/", "AC:L/AT:P/"),
    )
    private val mc3 = mapOf(
        0 to mapOf(
            0 to listOf("VC:H/VI:H/VA:H/CR:H/IR:H/AR:H/"),
            1 to listOf("VC:H/VI:H/VA:L/CR:M/IR:M/AR:H/", "VC:H/VI:H/VA:H/CR:M/IR:M/AR:M/"),
        ),
        1 to mapOf(
            0 to listOf("VC:L/VI:H/VA:H/CR:H/IR:H/AR:H/", "VC:H/VI:L/VA:H/CR:H/IR:H/AR:H/"),
            1 to listOf(
                "VC:L/VI:H/VA:L/CR:H/IR:M/AR:H/", "VC:L/VI:H/VA:H/CR:H/IR:M/AR:M/",
                "VC:H/VI:L/VA:H/CR:M/IR:H/AR:M/", "VC:H/VI:L/VA:L/CR:M/IR:H/AR:H/",
                "VC:L/VI:L/VA:H/CR:H/IR:H/AR:M/",
            ),
        ),
        2 to mapOf(
            1 to listOf("VC:L/VI:L/VA:L/CR:H/IR:H/AR:H/"),
        ),
    )
    private val mc4 = mapOf(
        0 to listOf("SC:H/SI:S/SA:S/"),
        1 to listOf("SC:H/SI:H/SA:H/"),
        2 to listOf("SC:L/SI:L/SA:L/"),
    )
    private val mc5 = mapOf(
        0 to listOf("E:A/"),
        1 to listOf("E:P/"),
        2 to listOf("E:U/"),
    )

    // Max severity distances per equivalence class (max_severity.js).
    private val maxSev1 = mapOf(0 to 1, 1 to 4, 2 to 5)
    private val maxSev2 = mapOf(0 to 1, 1 to 2)
    private val maxSev3eq6 = mapOf(0 to mapOf(0 to 7, 1 to 6), 1 to mapOf(0 to 8, 1 to 8), 2 to mapOf(1 to 10))
    private val maxSev4 = mapOf(0 to 6, 1 to 5, 2 to 4)

    private const val STEP = 0.1

    /** The 14 metrics whose severity distance is compared against a max vector. */
    private val DISTANCE_METRICS =
        listOf("AV", "PR", "UI", "AC", "AT", "VC", "VI", "VA", "SC", "SI", "SA", "CR", "IR", "AR")

    private fun score(sel: Map<String, String>): Double? {
        // No impact on vulnerable or subsequent system -> 0.
        if (listOf("VC", "VI", "VA", "SC", "SI", "SA").all { mv(sel, it) == "N" }) return 0.0

        val macro = macroVector(sel)
        val value = LOOKUP[macro] ?: return null

        val eq1 = macro[0].digitToInt()
        val eq2 = macro[1].digitToInt()
        val eq3 = macro[2].digitToInt()
        val eq4 = macro[3].digitToInt()
        val eq5 = macro[4].digitToInt()
        val eq6 = macro[5].digitToInt()

        fun macroOf(a: Int, b: Int, c: Int, d: Int, e: Int, f: Int) = "$a$b$c$d$e$f"

        val scoreEq1Next = LOOKUP[macroOf(eq1 + 1, eq2, eq3, eq4, eq5, eq6)]
        val scoreEq2Next = LOOKUP[macroOf(eq1, eq2 + 1, eq3, eq4, eq5, eq6)]
        val scoreEq4Next = LOOKUP[macroOf(eq1, eq2, eq3, eq4 + 1, eq5, eq6)]
        val scoreEq5Next = LOOKUP[macroOf(eq1, eq2, eq3, eq4, eq5 + 1, eq6)]

        val scoreEq3eq6Next: Double? = when {
            eq3 == 1 && eq6 == 1 -> LOOKUP[macroOf(eq1, eq2, eq3 + 1, eq4, eq5, eq6)]
            eq3 == 0 && eq6 == 1 -> LOOKUP[macroOf(eq1, eq2, eq3 + 1, eq4, eq5, eq6)]
            eq3 == 1 && eq6 == 0 -> LOOKUP[macroOf(eq1, eq2, eq3, eq4, eq5, eq6 + 1)]
            eq3 == 0 && eq6 == 0 -> {
                val left = LOOKUP[macroOf(eq1, eq2, eq3, eq4, eq5, eq6 + 1)]
                val right = LOOKUP[macroOf(eq1, eq2, eq3 + 1, eq4, eq5, eq6)]
                when {
                    left == null -> right
                    right == null -> left
                    else -> maxOf(left, right)
                }
            }
            else -> LOOKUP[macroOf(eq1, eq2, eq3 + 1, eq4, eq5, eq6 + 1)]
        }

        // Highest-severity vectors for this macro vector, composed across EQs.
        val eq3eq6Maxes = mc3.getValue(eq3).getValue(eq6)
        val maxVectors = ArrayList<String>()
        for (a in mc1.getValue(eq1)) {
            for (b in mc2.getValue(eq2)) {
                for (c in eq3eq6Maxes) {
                    for (d in mc4.getValue(eq4)) {
                        for (e in mc5.getValue(eq5)) {
                            maxVectors.add(a + b + c + d + e)
                        }
                    }
                }
            }
        }

        // Pick the first max vector the scored vector does not exceed on any metric.
        val chosen = maxVectors.firstOrNull { mvec ->
            DISTANCE_METRICS.all { metric ->
                levelOf(metric, mv(sel, metric)) - levelOf(metric, extract(metric, mvec)) >= 0.0
            }
        } ?: maxVectors.last()

        fun dist(metric: String) = levelOf(metric, mv(sel, metric)) - levelOf(metric, extract(metric, chosen))

        val curEq1 = dist("AV") + dist("PR") + dist("UI")
        val curEq2 = dist("AC") + dist("AT")
        val curEq3eq6 = dist("VC") + dist("VI") + dist("VA") + dist("CR") + dist("IR") + dist("AR")
        val curEq4 = dist("SC") + dist("SI") + dist("SA")

        val maxSeverityEq1 = maxSev1.getValue(eq1) * STEP
        val maxSeverityEq2 = maxSev2.getValue(eq2) * STEP
        val maxSeverityEq3eq6 = maxSev3eq6.getValue(eq3).getValue(eq6) * STEP
        val maxSeverityEq4 = maxSev4.getValue(eq4) * STEP

        var n = 0
        var normEq1 = 0.0
        var normEq2 = 0.0
        var normEq3eq6 = 0.0
        var normEq4 = 0.0
        var normEq5 = 0.0

        scoreEq1Next?.let { n++; normEq1 = (value - it) * (curEq1 / maxSeverityEq1) }
        scoreEq2Next?.let { n++; normEq2 = (value - it) * (curEq2 / maxSeverityEq2) }
        scoreEq3eq6Next?.let { n++; normEq3eq6 = (value - it) * (curEq3eq6 / maxSeverityEq3eq6) }
        scoreEq4Next?.let { n++; normEq4 = (value - it) * (curEq4 / maxSeverityEq4) }
        scoreEq5Next?.let { n++; normEq5 = 0.0 } // eq5 proportion is always 0

        val mean = if (n == 0) 0.0 else (normEq1 + normEq2 + normEq3eq6 + normEq4 + normEq5) / n
        val result = (value - mean).coerceIn(0.0, 10.0)
        return round(result * 10.0) / 10.0
    }

    /** Value of [metric] inside a composed max-vector string, e.g. extract("AV","AV:N/PR:N/") = "N". */
    private fun extract(metric: String, str: String): String {
        val after = str.substring(str.indexOf(metric) + metric.length + 1)
        val slash = after.indexOf('/')
        return if (slash > 0) after.substring(0, slash) else after
    }

    private fun macroVector(sel: Map<String, String>): String {
        fun g(metric: String) = mv(sel, metric)

        val eq1 = when {
            g("AV") == "N" && g("PR") == "N" && g("UI") == "N" -> "0"
            (g("AV") == "N" || g("PR") == "N" || g("UI") == "N") && g("AV") != "P" -> "1"
            else -> "2"
        }
        val eq2 = if (g("AC") == "L" && g("AT") == "N") "0" else "1"
        val eq3 = when {
            g("VC") == "H" && g("VI") == "H" -> "0"
            g("VC") == "H" || g("VI") == "H" || g("VA") == "H" -> "1"
            else -> "2"
        }
        val eq4 = when {
            g("MSI") == "S" || g("MSA") == "S" -> "0"
            g("SC") == "H" || g("SI") == "H" || g("SA") == "H" -> "1"
            else -> "2"
        }
        val eq5 = when (g("E")) {
            "A" -> "0"
            "P" -> "1"
            else -> "2"
        }
        val eq6 = if (
            (g("CR") == "H" && g("VC") == "H") ||
            (g("IR") == "H" && g("VI") == "H") ||
            (g("AR") == "H" && g("VA") == "H")
        ) "0" else "1"

        return eq1 + eq2 + eq3 + eq4 + eq5 + eq6
    }
}
