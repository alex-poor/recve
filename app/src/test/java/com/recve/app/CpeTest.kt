package com.recve.app

import com.recve.app.data.remote.NvdCpe
import com.recve.app.data.remote.NvdCpeTitle
import com.recve.app.data.repository.Cpe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CpeTest {

    @Test
    fun parsesVendorProductVersion() {
        val cpe = NvdCpe(
            cpeName = "cpe:2.3:a:nginx:nginx:1.24.0:*:*:*:*:*:*:*",
            titles = listOf(NvdCpeTitle("nginx 1.24.0", "en")),
        )
        val m = Cpe.parse(cpe)!!
        assertEquals("nginx", m.vendor)
        assertEquals("nginx", m.product)
        assertEquals("1.24.0", m.version)
        assertEquals("nginx 1.24.0", m.title)
    }

    @Test
    fun wildcardVersionBecomesNull() {
        val cpe = NvdCpe(cpeName = "cpe:2.3:a:openssl:openssl:*:*:*:*:*:*:*:*")
        val m = Cpe.parse(cpe)!!
        assertEquals("openssl", m.product)
        assertNull(m.version)
    }

    @Test
    fun dashVersionBecomesNull() {
        val cpe = NvdCpe(cpeName = "cpe:2.3:o:canonical:ubuntu_linux:-:*:*:*:*:*:*:*")
        val m = Cpe.parse(cpe)!!
        assertEquals("ubuntu_linux", m.product)
        assertNull(m.version)
    }

    @Test
    fun malformedIsNull() {
        assertNull(Cpe.parse(NvdCpe(cpeName = "not-a-cpe")))
    }

    @Test
    fun displayFallsBackToVendorProductWhenNoTitle() {
        val cpe = NvdCpe(cpeName = "cpe:2.3:a:apache:http_server:2.4.58:*:*:*:*:*:*:*")
        val m = Cpe.parse(cpe)!!
        assertEquals("apache http server  2.4.58", m.display)
    }
}
