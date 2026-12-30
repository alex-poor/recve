package com.recve.app

import com.recve.app.domain.ranking.CvssCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CvssCalculatorTest {

    @Test
    fun criticalNetworkScopeUnchanged() {
        // Known FIRST.org example: base score 9.8
        val score = CvssCalculator.baseScore("CVSS:3.1/AV:N/AC:L/PR:N/UI:N/S:U/C:H/I:H/A:H")
        assertEquals(9.8, score!!, 0.0001)
    }

    @Test
    fun scopeChangedFullImpact() {
        // Scope changed with full impact → 10.0
        val score = CvssCalculator.baseScore("CVSS:3.1/AV:N/AC:L/PR:N/UI:N/S:C/C:H/I:H/A:H")
        assertEquals(10.0, score!!, 0.0001)
    }

    @Test
    fun mediumExample() {
        // CVE-style medium vector → 6.1
        val score = CvssCalculator.baseScore("CVSS:3.1/AV:N/AC:L/PR:N/UI:R/S:C/C:L/I:L/A:N")
        assertEquals(6.1, score!!, 0.0001)
    }

    @Test
    fun cvss30AlsoSupported() {
        val score = CvssCalculator.baseScore("CVSS:3.0/AV:N/AC:L/PR:N/UI:N/S:U/C:H/I:H/A:H")
        assertEquals(9.8, score!!, 0.0001)
    }

    @Test
    fun unparseableReturnsNull() {
        // CVSS v2 and nulls are unparseable; v4 is handled by CvssV4 (see CvssV4Test).
        assertNull(CvssCalculator.baseScore("AV:N/AC:L/Au:N/C:P/I:P/A:P"))
        assertNull(CvssCalculator.baseScore(null))
    }
}
