package com.yearzero.app.feature.browse

/** One DNS lookup taken from an IPv4/UDP packet. */
class DnsQuery(val source: ByteArray, val target: ByteArray, val sourcePort: Int, val payload: ByteArray, val host: String, private val questionEnd: Int) {

    /** "No such site": the browser shows its normal error page and nothing loads. */
    fun refused(): ByteArray = answer(flagsLow = 0x83)

    /** "Try again later", when no DNS server could be reached. */
    fun failed(): ByteArray = answer(flagsLow = 0x82)

    private fun answer(flagsLow: Int): ByteArray {
        val out = payload.copyOf(questionEnd)
        out[2] = (0x80 or (payload[2].toInt() and 0x79)).toByte() // A response; keeps opcode and "recursion desired".
        out[3] = flagsLow.toByte()
        out[4] = 0; out[5] = 1 // One question,
        for (i in 6..11) out[i] = 0 // no records.
        return out
    }
}

/** Just enough IPv4, UDP and DNS to run a local filter. Pure, so it is unit-tested. */
object DnsPackets {
    private const val UDP = 17
    private const val DNS_PORT = 53
    private const val HEADER = 28

    /** Null for anything that is not a plain, unfragmented DNS query. */
    fun parse(packet: ByteArray, length: Int): DnsQuery? {
        if (length < HEADER + 17 || packet.u8(0) shr 4 != 4 || packet.u8(9) != UDP) return null
        val ip = (packet.u8(0) and 0x0F) * 4
        val total = packet.u16(2)
        if (ip < 20 || total > length || total < ip + 8 + 17 || packet.u16(6) and 0x3FFF != 0) return null
        if (packet.u16(ip + 2) != DNS_PORT) return null
        val end = ip + packet.u16(ip + 4)
        if (end > total || end < ip + 8 + 17) return null
        val dns = packet.copyOfRange(ip + 8, end)
        if (dns.u8(2) and 0x80 != 0 || dns.u16(4) != 1) return null

        val labels = ArrayList<String>()
        var at = 12
        while (true) {
            if (at >= dns.size) return null
            val size = dns.u8(at++)
            if (size == 0) break
            if (size > 63 || at + size > dns.size) return null
            labels += String(dns, at, size, Charsets.ISO_8859_1)
            at += size
        }
        if (at + 4 > dns.size) return null
        return DnsQuery(packet.copyOfRange(12, 16), packet.copyOfRange(16, 20), packet.u16(ip), dns, labels.joinToString(".").lowercase(), at + 4)
    }

    /** Wraps a DNS answer in a packet from the server back to whoever asked. */
    fun reply(query: DnsQuery, dns: ByteArray): ByteArray {
        val out = ByteArray(HEADER + dns.size)
        out[0] = 0x45
        out.put16(2, out.size)
        out[6] = 0x40
        out[8] = 64
        out[9] = UDP.toByte()
        query.target.copyInto(out, 12)
        query.source.copyInto(out, 16)
        out.put16(10, checksum(out, 20))
        out.put16(20, DNS_PORT)
        out.put16(22, query.sourcePort)
        out.put16(24, 8 + dns.size) // The UDP checksum stays 0, which IPv4 allows.
        dns.copyInto(out, HEADER)
        return out
    }

    fun checksum(bytes: ByteArray, length: Int): Int {
        var sum = 0
        for (i in 0 until length step 2) sum += bytes.u16(i)
        while (sum > 0xFFFF) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum.inv() and 0xFFFF
    }

    private fun ByteArray.u8(i: Int) = this[i].toInt() and 0xFF
    private fun ByteArray.u16(i: Int) = (u8(i) shl 8) or u8(i + 1)
    private fun ByteArray.put16(i: Int, value: Int) {
        this[i] = (value shr 8).toByte()
        this[i + 1] = value.toByte()
    }
}

/** Which site names count as adult. Names only: the filter never sees pages, posts or searches. */
object AdultSites {
    /** Long and distinctive enough not to hit ordinary names (so not "sex", which is in Essex). */
    private val PARTS = listOf(
        "porn", "xvideo", "xnxx", "xhamster", "hentai", "redtube", "spankbang", "brazzers", "onlyfans", "chaturbate", "stripchat", "livejasmin",
        "bongacams", "camsoda", "youjizz", "tnaflix", "eporner", "motherless", "rule34", "gelbooru", "danbooru", "fapello", "erome", "thothub",
        "coomer", "literotica", "sexstories", "sexvideo", "freesex", "sexcam", "camgirl", "desisex", "indiansex", "tamilsex", "nudevista", "nsfw", "masalaseen"
    )
    private val SITES = setOf(
        "beeg.com", "drtuber.com", "txxx.com", "hclips.com", "hqporner.com", "sxyprn.com", "fansly.com", "cam4.com", "myfreecams.com", "xxx.com",
        "tube8.com", "ixxx.com", "fuq.com", "4tube.com", "sunporno.com", "scrolller.com", "redgifs.com", "e621.net", "f95zone.to", "ashemaletube.com"
    )
    private val ENDINGS = setOf("xxx", "porn", "adult", "sex")
    /** Sites that help people stop. */
    private val HELP = setOf("nofap.com", "fightthenewdrug.org", "yourbrainonporn.com", "covenanteyes.com", "quitporn.com")

    /** [extra] is the user's own list; a listed site covers its subdomains. */
    fun matches(host: String, extra: Set<String> = emptySet()): Boolean {
        val name = host.trimEnd('.').lowercase()
        if (HELP.any { name.isUnder(it) }) return false
        return name.substringAfterLast('.') in ENDINGS || PARTS.any { it in name } || SITES.any { name.isUnder(it) } || extra.any { name.isUnder(it) }
    }

    /** "https://www.Example.com/page" to "example.com"; null if it isn't a site name. */
    fun clean(input: String): String? = input.trim().lowercase().substringAfter("://").substringBefore('/').substringBefore('?').substringBefore(':')
        .removePrefix("www.").trim('.').takeIf { it.matches(Regex("""[a-z0-9-]+(\.[a-z0-9-]+)+""")) }

    private fun String.isUnder(site: String) = this == site || endsWith(".$site")
}
