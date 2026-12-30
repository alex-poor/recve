package com.recve.app

import com.recve.app.domain.format.VulnFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VulnFormatTest {

    @Test
    fun patchedVersionsExtractsFixedOnly() {
        val ranges = listOf(
            "introduced 8.3.0", "fixed 8.3.7",
            "introduced 8.2.0", "fixed 8.2.5",
            "introduced 0", "fixed 1.5.1",
        )
        assertEquals(listOf("8.3.7", "8.2.5", "1.5.1"), VulnFormat.patchedVersions(ranges))
    }

    @Test
    fun patchedVersionsDedupesAndHandlesEmpty() {
        assertEquals(listOf("2.0.0"), VulnFormat.patchedVersions(listOf("fixed 2.0.0", "fixed 2.0.0")))
        assertEquals(emptyList<String>(), VulnFormat.patchedVersions(listOf("introduced 1.0.0")))
    }

    @Test
    fun humanizeVectorV4() {
        assertEquals(
            "Network · no privileges · no user interaction",
            VulnFormat.humanizeVector("CVSS:4.0/AV:N/AC:L/AT:P/PR:N/UI:N/VC:H/VI:H/VA:N/SC:N/SI:N/SA:N"),
        )
    }

    @Test
    fun humanizeVectorV3() {
        assertEquals(
            "Local · low privileges · user interaction",
            VulnFormat.humanizeVector("CVSS:3.1/AV:L/AC:L/PR:L/UI:R/S:U/C:H/I:H/A:H"),
        )
    }

    @Test
    fun humanizeVectorNull() {
        assertNull(VulnFormat.humanizeVector(null))
        assertNull(VulnFormat.humanizeVector("not a vector"))
    }
}
