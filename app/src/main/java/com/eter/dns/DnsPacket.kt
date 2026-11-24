package com.eter.dns

/**
 * Zapytanie DNS odczytane z pakietu IPv4/UDP lub IPv6/UDP.
 *
 * Adresy mają 4 bajty dla IPv4 i 16 bajtów dla IPv6.
 */
data class DnsUdpQuery(
    val sourceAddress: ByteArray,
    val destinationAddress: ByteArray,
    val sourcePort: Int,
    val dnsMessage: ByteArray
)

/**
 * Odczyt i budowanie pakietów UDP DNS dla IPv4 i IPv6.
 *
 * Obsługiwane są niezfragmentowane pakiety IPv4 oraz
 * pakiety IPv6 z bezpośrednim nagłówkiem UDP.
 *
 * IPv6 Extension Headers i fragmentacja IPv6 nie są obsługiwane.
 */
object DnsPacket {

    private const val IPV4_MIN_HEADER_SIZE = 20
    private const val IPV6_HEADER_SIZE = 40
    private const val UDP_HEADER_SIZE = 8
    private const val DNS_PORT = 53
    private const val UDP_PROTOCOL = 17

    /**
     * Rozpoznaje zapytanie DNS IPv4 lub IPv6.
     */
    fun parseUdpDns(packet: ByteArray): DnsUdpQuery? {
        if (packet.isEmpty()) {
            return null
        }

        return when ((packet[0].toInt() ushr 4) and 0x0F) {
            4 -> parseIpv4UdpDns(packet)
            6 -> parseIpv6UdpDns(packet)
            else -> null
        }
    }

    /**
     * Odczytuje zapytanie DNS z pakietu IPv4/UDP.
     */
    fun parseIpv4UdpDns(packet: ByteArray): DnsUdpQuery? {
        if (packet.size < IPV4_MIN_HEADER_SIZE) {
            return null
        }

        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) {
            return null
        }

        val headerLength = (packet[0].toInt() and 0x0F) * 4

        if (headerLength < IPV4_MIN_HEADER_SIZE ||
            packet.size < headerLength
        ) {
            return null
        }

        val totalLength = readU16(packet, 2)

        if (totalLength < headerLength + UDP_HEADER_SIZE ||
            totalLength > packet.size
        ) {
            return null
        }

        val protocol = packet[9].toInt() and 0xFF
        if (protocol != UDP_PROTOCOL) {
            return null
        }

        // Nie obsługujemy fragmentowanych pakietów IPv4.
        val fragmentField = readU16(packet, 6)
        if ((fragmentField and 0x3FFF) != 0) {
            return null
        }

        val udpOffset = headerLength
        val sourcePort = readU16(packet, udpOffset)
        val destinationPort = readU16(packet, udpOffset + 2)
        val udpLength = readU16(packet, udpOffset + 4)

        if (destinationPort != DNS_PORT) {
            return null
        }

        if (udpLength < UDP_HEADER_SIZE ||
            udpLength > totalLength - headerLength
        ) {
            return null
        }

        val dnsLength = udpLength - UDP_HEADER_SIZE
        if (dnsLength < 12) {
            return null
        }

        return DnsUdpQuery(
            sourceAddress = packet.copyOfRange(12, 16),
            destinationAddress = packet.copyOfRange(16, 20),
            sourcePort = sourcePort,
            dnsMessage = packet.copyOfRange(
                udpOffset + UDP_HEADER_SIZE,
                udpOffset + udpLength
            )
        )
    }

    /**
     * Odczytuje zapytanie DNS z pakietu IPv6/UDP.
     *
     * Obsługuje wyłącznie bezpośrednie wskazanie UDP
     * w polu Next Header nagłówka IPv6.
     */
    fun parseIpv6UdpDns(packet: ByteArray): DnsUdpQuery? {
        if (packet.size < IPV6_HEADER_SIZE) {
            return null
        }

        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 6) {
            return null
        }

        val payloadLength = readU16(packet, 4)
        val totalLength = IPV6_HEADER_SIZE + payloadLength

        if (payloadLength < UDP_HEADER_SIZE ||
            totalLength > packet.size
        ) {
            return null
        }

        val nextHeader = packet[6].toInt() and 0xFF
        if (nextHeader != UDP_PROTOCOL) {
            return null
        }

        val udpOffset = IPV6_HEADER_SIZE
        val sourcePort = readU16(packet, udpOffset)
        val destinationPort = readU16(packet, udpOffset + 2)
        val udpLength = readU16(packet, udpOffset + 4)

        if (destinationPort != DNS_PORT) {
            return null
        }

        if (udpLength < UDP_HEADER_SIZE ||
            udpLength != payloadLength
        ) {
            return null
        }

        val dnsLength = udpLength - UDP_HEADER_SIZE
        if (dnsLength < 12) {
            return null
        }

        return DnsUdpQuery(
            sourceAddress = packet.copyOfRange(8, 24),
            destinationAddress = packet.copyOfRange(24, 40),
            sourcePort = sourcePort,
            dnsMessage = packet.copyOfRange(
                udpOffset + UDP_HEADER_SIZE,
                udpOffset + udpLength
            )
        )
    }

    /**
     * Buduje odpowiedź DNS w odpowiednim formacie IP.
     */
    fun buildUdpDnsResponse(
        query: DnsUdpQuery,
        dnsResponse: ByteArray
    ): ByteArray {
        return when (query.sourceAddress.size) {
            4 -> buildIpv4UdpDnsResponse(query, dnsResponse)
            16 -> buildIpv6UdpDnsResponse(query, dnsResponse)
            else -> throw IllegalArgumentException("Invalid IP address size")
        }
    }

    /**
     * Buduje odpowiedź IPv4/UDP DNS.
     */
    fun buildIpv4UdpDnsResponse(
        query: DnsUdpQuery,
        dnsResponse: ByteArray
    ): ByteArray {
        require(query.sourceAddress.size == 4) {
            "Invalid IPv4 source address"
        }

        require(query.destinationAddress.size == 4) {
            "Invalid IPv4 destination address"
        }

        require(query.sourcePort in 1..65535) {
            "Invalid UDP source port"
        }

        require(dnsResponse.size >= 12) {
            "Invalid DNS response"
        }

        val udpLength = UDP_HEADER_SIZE + dnsResponse.size
        val totalLength = IPV4_MIN_HEADER_SIZE + udpLength

        require(totalLength <= 65535) {
            "DNS response is too large for IPv4/UDP"
        }

        val packet = ByteArray(totalLength)

        // IPv4 header.
        packet[0] = 0x45
        packet[1] = 0
        writeU16(packet, 2, totalLength)
        writeU16(packet, 4, 0)
        writeU16(packet, 6, 0)
        packet[8] = 64
        packet[9] = UDP_PROTOCOL.toByte()

        // Source IP: virtual DNS server.
        query.destinationAddress.copyInto(
            destination = packet,
            destinationOffset = 12
        )

        // Destination IP: original client.
        query.sourceAddress.copyInto(
            destination = packet,
            destinationOffset = 16
        )

        // UDP header.
        val udpOffset = IPV4_MIN_HEADER_SIZE

        writeU16(packet, udpOffset, DNS_PORT)
        writeU16(packet, udpOffset + 2, query.sourcePort)
        writeU16(packet, udpOffset + 4, udpLength)
        writeU16(packet, udpOffset + 6, 0)

        dnsResponse.copyInto(
            destination = packet,
            destinationOffset = udpOffset + UDP_HEADER_SIZE
        )

        // IPv4 header checksum.
        writeU16(
            packet,
            10,
            checksum(packet, 0, IPV4_MIN_HEADER_SIZE)
        )

        // UDP checksum with IPv4 pseudo-header.
        val udpChecksum = calculateIpv4UdpChecksum(
            packet = packet,
            udpOffset = udpOffset,
            udpLength = udpLength
        )

        writeU16(
            packet,
            udpOffset + 6,
            if (udpChecksum == 0) 0xFFFF else udpChecksum
        )

        return packet
    }

    /**
     * Buduje odpowiedź IPv6/UDP DNS.
     */
    fun buildIpv6UdpDnsResponse(
        query: DnsUdpQuery,
        dnsResponse: ByteArray
    ): ByteArray {
        require(query.sourceAddress.size == 16) {
            "Invalid IPv6 source address"
        }

        require(query.destinationAddress.size == 16) {
            "Invalid IPv6 destination address"
        }

        require(query.sourcePort in 1..65535) {
            "Invalid UDP source port"
        }

        require(dnsResponse.size >= 12) {
            "Invalid DNS response"
        }

        val udpLength = UDP_HEADER_SIZE + dnsResponse.size

        require(udpLength <= 65535) {
            "DNS response is too large for IPv6/UDP"
        }

        val totalLength = IPV6_HEADER_SIZE + udpLength
        val packet = ByteArray(totalLength)

        // IPv6 header.
        packet[0] = 0x60
        packet[1] = 0
        packet[2] = 0
        packet[3] = 0

        writeU16(packet, 4, udpLength)

        // Next Header: UDP.
        packet[6] = UDP_PROTOCOL.toByte()

        // Hop Limit.
        packet[7] = 64

        // Source IPv6: virtual DNS server.
        query.destinationAddress.copyInto(
            destination = packet,
            destinationOffset = 8
        )

        // Destination IPv6: original client.
        query.sourceAddress.copyInto(
            destination = packet,
            destinationOffset = 24
        )

        // UDP header.
        val udpOffset = IPV6_HEADER_SIZE

        writeU16(packet, udpOffset, DNS_PORT)
        writeU16(packet, udpOffset + 2, query.sourcePort)
        writeU16(packet, udpOffset + 4, udpLength)
        writeU16(packet, udpOffset + 6, 0)

        dnsResponse.copyInto(
            destination = packet,
            destinationOffset = udpOffset + UDP_HEADER_SIZE
        )

        // UDP checksum is mandatory for IPv6.
        val udpChecksum = calculateIpv6UdpChecksum(
            packet = packet,
            udpOffset = udpOffset,
            udpLength = udpLength
        )

        writeU16(packet, udpOffset + 6, udpChecksum)

        return packet
    }

    /**
     * Oblicza sumę kontrolną UDP z pseudo-nagłówkiem IPv4.
     */
    private fun calculateIpv4UdpChecksum(
        packet: ByteArray,
        udpOffset: Int,
        udpLength: Int
    ): Int {
        val pseudoHeaderAndUdp = ByteArray(12 + udpLength)

        // IPv4 source address.
        packet.copyInto(
            destination = pseudoHeaderAndUdp,
            destinationOffset = 0,
            startIndex = 12,
            endIndex = 16
        )

        // IPv4 destination address.
        packet.copyInto(
            destination = pseudoHeaderAndUdp,
            destinationOffset = 4,
            startIndex = 16,
            endIndex = 20
        )

        pseudoHeaderAndUdp[9] = UDP_PROTOCOL.toByte()
        writeU16(pseudoHeaderAndUdp, 10, udpLength)

        packet.copyInto(
            destination = pseudoHeaderAndUdp,
            destinationOffset = 12,
            startIndex = udpOffset,
            endIndex = udpOffset + udpLength
        )

        return checksum(
            pseudoHeaderAndUdp,
            0,
            pseudoHeaderAndUdp.size
        )
    }

    /**
     * Oblicza sumę kontrolną UDP z pseudo-nagłówkiem IPv6.
     */
    private fun calculateIpv6UdpChecksum(
        packet: ByteArray,
        udpOffset: Int,
        udpLength: Int
    ): Int {
        val pseudoHeaderAndUdp = ByteArray(40 + udpLength)

        // IPv6 source address.
        packet.copyInto(
            destination = pseudoHeaderAndUdp,
            destinationOffset = 0,
            startIndex = 8,
            endIndex = 24
        )

        // IPv6 destination address.
        packet.copyInto(
            destination = pseudoHeaderAndUdp,
            destinationOffset = 16,
            startIndex = 24,
            endIndex = 40
        )

        // UDP length (32-bit field).
        writeU16(pseudoHeaderAndUdp, 40 - 8, udpLength)

        // Next Header: UDP.
        pseudoHeaderAndUdp[39] = UDP_PROTOCOL.toByte()

        packet.copyInto(
            destination = pseudoHeaderAndUdp,
            destinationOffset = 40,
            startIndex = udpOffset,
            endIndex = udpOffset + udpLength
        )

        val result = checksum(
            pseudoHeaderAndUdp,
            0,
            pseudoHeaderAndUdp.size
        )

        return if (result == 0) 0xFFFF else result
    }

    /**
     * Oblicza sumę kontrolną Internet Checksum.
     */
    private fun checksum(
        data: ByteArray,
        offset: Int,
        length: Int
    ): Int {
        var sum = 0L
        var index = offset
        val end = offset + length

        while (index + 1 < end) {
            val value =
                ((data[index].toInt() and 0xFF) shl 8) or
                (data[index + 1].toInt() and 0xFF)

            sum += value.toLong()
            index += 2
        }

        if (index < end) {
            sum += ((data[index].toInt() and 0xFF) shl 8).toLong()
        }

        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFFL) + (sum ushr 16)
        }

        return sum.inv().toInt() and 0xFFFF
    }

    private fun readU16(
        data: ByteArray,
        offset: Int
    ): Int {
        return ((data[offset].toInt() and 0xFF) shl 8) or
            (data[offset + 1].toInt() and 0xFF)
    }

    private fun writeU16(
        data: ByteArray,
        offset: Int,
        value: Int
    ) {
        data[offset] = ((value ushr 8) and 0xFF).toByte()
        data[offset + 1] = (value and 0xFF).toByte()
    }
}
