package com.recve.app

import com.recve.app.domain.ranking.CvssCalculator
import com.recve.app.domain.ranking.CvssV4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Validates the CVSS v4.0 port against authoritative base scores published by the GitHub
 * Advisory Database (which computes them per the FIRST v4.0 spec).
 */
class CvssV4Test {

    private fun assertScore(expected: Double, vector: String) {
        assertEquals(vector, expected, CvssV4.baseScore(vector)!!, 0.0001)
    }

    @Test
    fun matchesPublishedBaseScores() {
        assertScore(5.7, "CVSS:4.0/AV:L/AC:H/AT:P/PR:N/UI:P/VC:H/VI:N/VA:N/SC:N/SI:N/SA:N")
        assertScore(6.8, "CVSS:4.0/AV:L/AC:L/AT:N/PR:N/UI:P/VC:N/VI:N/VA:H/SC:N/SI:N/SA:N")
        assertScore(9.2, "CVSS:4.0/AV:N/AC:L/AT:P/PR:N/UI:N/VC:H/VI:H/VA:H/SC:N/SI:N/SA:N")
        assertScore(6.9, "CVSS:4.0/AV:N/AC:L/AT:N/PR:N/UI:N/VC:N/VI:N/VA:L/SC:N/SI:N/SA:N")
        assertScore(5.7, "CVSS:4.0/AV:L/AC:L/AT:P/PR:L/UI:N/VC:H/VI:N/VA:N/SC:N/SI:N/SA:N")
    }

    @Test
    fun noImpactScoresZero() {
        assertScore(0.0, "CVSS:4.0/AV:N/AC:L/AT:N/PR:N/UI:N/VC:N/VI:N/VA:N/SC:N/SI:N/SA:N")
    }

    @Test
    fun incompleteOrNonV4VectorsAreNull() {
        assertNull(CvssV4.baseScore("CVSS:4.0/AV:N/AC:L")) // missing base metrics
        assertNull(CvssV4.baseScore("CVSS:3.1/AV:N/AC:L/PR:N/UI:N/S:U/C:H/I:H/A:H"))
    }

    @Test
    fun cvssCalculatorDispatchesV4() {
        assertEquals(
            9.2,
            CvssCalculator.baseScore("CVSS:4.0/AV:N/AC:L/AT:P/PR:N/UI:N/VC:H/VI:H/VA:H/SC:N/SI:N/SA:N")!!,
            0.0001,
        )
    }
}
