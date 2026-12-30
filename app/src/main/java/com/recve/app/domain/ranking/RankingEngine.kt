package com.recve.app.domain.ranking

import com.recve.app.domain.model.Tier

/**
 * Turns the three authoritative signals into a single 0..100 importance score and a tier.
 *
 *  - CVSS base (0..10)  — severity magnitude          → up to 45 pts
 *  - EPSS (0..1)        — probability of exploitation  → up to 40 pts
 *  - CISA KEV (bool)    — confirmed exploited in wild   → +15 pts and forces CRITICAL
 *
 * The weighting deliberately favours *exploitation evidence* (KEV + EPSS) over raw
 * severity, which is the whole point of a "what actually matters to me" feed.
 */
object RankingEngine {

    fun score(cvss: Double?, epss: Double?, inKev: Boolean): Double {
        val cvssPart = (cvss ?: 0.0) / 10.0 * 45.0
        val epssPart = (epss ?: 0.0) * 40.0
        val kevPart = if (inKev) 15.0 else 0.0
        return (cvssPart + epssPart + kevPart).coerceIn(0.0, 100.0)
    }

    fun tier(score: Double, inKev: Boolean): Tier = when {
        inKev || score >= 70.0 -> Tier.CRITICAL
        score >= 45.0 -> Tier.HIGH
        score >= 20.0 -> Tier.MEDIUM
        score > 0.0 -> Tier.LOW
        else -> Tier.UNKNOWN
    }

    /**
     * One-line plain-language reason for the priority, so a card can explain *why* a
     * CVSS-"critical" advisory may still rank below a lesser-severity but exploited one.
     */
    fun reason(cvss: Double?, epss: Double?, inKev: Boolean): String = when {
        inKev -> "Actively exploited — on a KEV list"
        (epss ?: 0.0) >= 0.10 -> "Elevated exploitation probability"
        (cvss ?: 0.0) >= 7.0 -> "Severe, but no known exploitation"
        (cvss ?: 0.0) > 0.0 || (epss ?: 0.0) > 0.0 -> "Low exploitation signal"
        else -> "Not yet scored"
    }
}
