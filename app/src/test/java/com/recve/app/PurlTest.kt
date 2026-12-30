package com.recve.app

import com.recve.app.data.repository.Purl
import com.recve.app.domain.model.Ecosystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PurlTest {

    @Test
    fun npmSimple() {
        val c = Purl.parse("pkg:npm/express@4.18.2")!!
        assertEquals(Ecosystem.NPM, c.ecosystem)
        assertEquals("express", c.name)
        assertEquals("4.18.2", c.version)
    }

    @Test
    fun npmScopedEncoded() {
        val c = Purl.parse("pkg:npm/%40angular/core@17.0.0")!!
        assertEquals(Ecosystem.NPM, c.ecosystem)
        assertEquals("@angular/core", c.name)
        assertEquals("17.0.0", c.version)
    }

    @Test
    fun mavenUsesColonSeparator() {
        val c = Purl.parse("pkg:maven/com.fasterxml.jackson.core/jackson-databind@2.13.0")!!
        assertEquals(Ecosystem.MAVEN, c.ecosystem)
        assertEquals("com.fasterxml.jackson.core:jackson-databind", c.name)
        assertEquals("2.13.0", c.version)
    }

    @Test
    fun golangLiteralSlashes() {
        val c = Purl.parse("pkg:golang/github.com/gin-gonic/gin@v1.9.1")!!
        assertEquals(Ecosystem.GO, c.ecosystem)
        assertEquals("github.com/gin-gonic/gin", c.name)
        assertEquals("v1.9.1", c.version)
    }

    @Test
    fun golangEncodedSlashes() {
        val c = Purl.parse("pkg:golang/github.com%2Fgin-gonic%2Fgin@v1.9.1")!!
        assertEquals("github.com/gin-gonic/gin", c.name)
    }

    @Test
    fun composerVendorPackage() {
        val c = Purl.parse("pkg:composer/symfony/http-kernel@6.0.0")!!
        assertEquals(Ecosystem.PACKAGIST, c.ecosystem)
        assertEquals("symfony/http-kernel", c.name)
    }

    @Test
    fun qualifiersStripped() {
        val c = Purl.parse("pkg:npm/express@4.18.2?arch=x64")!!
        assertEquals("4.18.2", c.version)
    }

    @Test
    fun noVersion() {
        val c = Purl.parse("pkg:cargo/tokio")!!
        assertEquals(Ecosystem.CARGO, c.ecosystem)
        assertEquals("tokio", c.name)
        assertNull(c.version)
    }

    @Test
    fun unsupportedTypeIsNull() {
        assertNull(Purl.parse("pkg:deb/debian/bash@5.1"))
    }

    @Test
    fun nonPurlIsNull() {
        assertNull(Purl.parse("not-a-purl"))
        assertNull(Purl.parse(null))
    }

    @Test
    fun concreteVersionsAcceptedRangesRejected() {
        assertTrue(Purl.isConcreteVersion("1.54.1"))
        assertTrue(Purl.isConcreteVersion("1.0.0-rc.1"))
        assertTrue(Purl.isConcreteVersion("0.26.6"))
        assertFalse(Purl.isConcreteVersion(">= 1.0.0, < 2.0.0"))
        assertFalse(Purl.isConcreteVersion("^1.0"))
        assertFalse(Purl.isConcreteVersion("~1.2"))
        assertFalse(Purl.isConcreteVersion("*"))
        assertFalse(Purl.isConcreteVersion(""))
        assertFalse(Purl.isConcreteVersion(null))
    }

    @Test
    fun resolveVersionPrefersPurlThenConcreteVersionInfo() {
        // Pinned purl wins.
        assertEquals("1.54.1", Purl.resolveVersion("1.54.1", ">= 1.0.0, < 2.0.0"))
        // No purl version, but lockfile versionInfo is concrete.
        assertEquals("1.54.1", Purl.resolveVersion(null, "1.54.1"))
        // Only a manifest range → not trackable (would cause false positives).
        assertNull(Purl.resolveVersion(null, ">= 1.0.0, < 2.0.0"))
        assertNull(Purl.resolveVersion(null, null))
    }
}
