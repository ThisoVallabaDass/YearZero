package com.yearzero.app.feature.browse

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseShieldTest {
    private fun dns(host: String): ByteArray =
        byteArrayOf(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) + host.split('.').flatMap { listOf(it.length.toByte()) + it.toByteArray().toList() }.toByteArray() + byteArrayOf(0, 0, 1, 0, 1)

    private fun packet(payload: ByteArray, port: Int = 53): ByteArray {
        val total = 28 + payload.size
        val udp = 8 + payload.size
        return byteArrayOf(
            0x45, 0, (total shr 8).toByte(), total.toByte(), 0, 0, 0x40, 0, 64, 17, 0, 0, 10, 77, 27, 1, 10, 77, 27, 2,
            0x9C.toByte(), 0x40, (port shr 8).toByte(), port.toByte(), (udp shr 8).toByte(), udp.toByte(), 0, 0
        ) + payload
    }

    @Test
    fun aLookupIsReadAndRefused() {
        val p = packet(dns("www.Example.com"))
        val q = DnsPackets.parse(p.copyOf(500), p.size)!!
        assertEquals("www.example.com", q.host)
        assertEquals(40_000, q.sourcePort)
        val refused = q.refused()
        assertArrayEquals(byteArrayOf(0x12, 0x34, 0x81.toByte(), 0x83.toByte(), 0, 1, 0, 0, 0, 0, 0, 0), refused.copyOf(12))
        val reply = DnsPackets.reply(q, refused)
        assertEquals(28 + refused.size, reply.size)
        assertArrayEquals(byteArrayOf(10, 77, 27, 2, 10, 77, 27, 1), reply.copyOfRange(12, 20)) // Back to the asker.
        assertArrayEquals(byteArrayOf(0, 53, 0x9C.toByte(), 0x40), reply.copyOfRange(20, 24))
        assertEquals("a valid header sums to zero", 0, DnsPackets.checksum(reply, 20))
    }

    @Test
    fun brokenPacketsAreIgnored() {
        val good = packet(dns("example.com"))
        assertNotNull(DnsPackets.parse(good, good.size))
        for (cut in 0 until good.size) assertNull("cut at $cut", DnsPackets.parse(good, cut))
        assertNull(DnsPackets.parse(packet(dns("example.com"), port = 443), good.size))
        val random = java.util.Random(7)
        repeat(20_000) {
            val noisy = good.copyOf().also { p -> repeat(4) { p[random.nextInt(p.size)] = random.nextInt(256).toByte() } }
            DnsPackets.parse(noisy, noisy.size)?.let { q -> DnsPackets.reply(q, q.refused()) } // Must never throw.
        }
    }

    @Test
    fun adultSitesMatchAndOrdinaryOnesDoNot() {
        listOf("pornhub.com", "www.pornhub.com", "cdn77-pic.xvideos-cdn.com", "site.xxx", "m.beeg.com", "nhentai.net", "ONLYFANS.com.").forEach { assertTrue(it, AdultSites.matches(it)) }
        listOf(
            "google.com", "reddit.com", "x.com", "youtube.com", "essex.ac.uk", "sussex.gov.uk", "xxxlutz.de", "notbeeg.com", "nofap.com", "yourbrainonporn.com",
            "paisa.googleapis.com", "phonepe.com", "wikipedia.org", "analytics.google.com", "middlesex.edu"
        ).forEach { assertFalse(it, AdultSites.matches(it)) }
        assertTrue(AdultSites.matches("a.example.com", setOf("example.com")))
        assertEquals("example.com", AdultSites.clean(" https://www.Example.com/page?q=1 "))
        assertNull(AdultSites.clean("not a site"))
    }

    @Test
    fun paymentAppsAreNeverWatched() {
        val apps = listOf("com.android.chrome", "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm", "com.mybank.app", "some.upi.browser")
        assertEquals(setOf("com.android.chrome"), BrowseApps.withoutPayments(apps, setOf("some.upi.browser")))
    }

    @Test
    fun aSessionSpansAppsAndEndsWithARealBreak() {
        val minute = 60_000L
        val s = BrowseSession()
        assertFalse(s.update(true, 0, 10 * minute))
        assertFalse(s.update(false, minute, 10 * minute)) // A glance at something else.
        for (m in 2..9) assertFalse(s.update(true, m * minute, 10 * minute))
        assertTrue(s.update(true, 10 * minute, 10 * minute))
        assertEquals(10, s.minutes(10 * minute))
        s.quietUntil(15 * minute)
        assertFalse(s.update(true, 11 * minute, 10 * minute))
        assertFalse("the break starts a new session", s.update(true, 20 * minute, 10 * minute))
        assertEquals(0, s.minutes(20 * minute))
        // A shorter limit, chosen or because it is past bedtime, applies to the session already running.
        s.update(true, 21 * minute, 15 * minute)
        assertFalse(s.update(true, 22 * minute, 15 * minute))
        assertTrue(s.update(true, 23 * minute, 3 * minute))
        s.asked(23 * minute)
        assertFalse(s.update(true, 24 * minute, 3 * minute))
        assertTrue(s.update(true, 25 * minute + 60_000, 3 * minute))
    }
}
