package com.recve.app

import com.recve.app.domain.model.Tier
import com.recve.app.domain.ranking.RankingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RankingEngineTest {

    @Test
    fun kevForcesCriticalRegardlessOfScore() {
        val score = RankingEngine.score(cvss = 2.0, epss = 0.0, inKev = true)
        assertEquals(Tier.CRITICAL, RankingEngine.tier(score, inKev = true))
    }

    @Test
    fun exploitationOutweighsSeverity() {
        // High EPSS + KEV beats a higher raw CVSS with no exploitation signal.
        val exploited = RankingEngine.score(cvss = 7.5, epss = 0.95, inKev = true)
        val severeOnly = RankingEngine.score(cvss = 9.8, epss = 0.01, inKev = false)
        assertTrue(exploited > severeOnly)
    }

    @Test
    fun nullSignalsScoreZeroUnknownTier() {
        val score = RankingEngine.score(cvss = null, epss = null, inKev = false)
        assertEquals(0.0, score, 0.0001)
        assertEquals(Tier.UNKNOWN, RankingEngine.tier(score, inKev = false))
    }

    @Test
    fun scoreIsClampedToHundred() {
        val score = RankingEngine.score(cvss = 10.0, epss = 1.0, inKev = true)
        assertTrue(score <= 100.0)
    }

    @Test
    fun mediumBand() {
        val score = RankingEngine.score(cvss = 5.0, epss = null, inKev = false) // 22.5
        assertEquals(Tier.MEDIUM, RankingEngine.tier(score, inKev = false))
    }
}
