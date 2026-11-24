package com.eter.dns

/**
 * Zapytanie DNS odczytane z pakietu IPv4/UDP.
 *
 * sourceAddress i sourcePort wskazują urządzenie,
 * które wysłało zapytanie.
 *
 * destinationAddress to adres wirtualnego serwera DNS
 * skonfigurowanego w interfejsie VPN.
 */
data class DnsUdpQuery(
    val sourceAddress: ByteArray,
    val destinationAddress: ByteArray,
    val sourcePort: Int,
    val dnsMessage: ByteArray
)

/**
 * Odczyt i budowanie pakietów IPv4/UDP DNS.
 *
 * Obsługuje niezfragmentowane pakiety IPv4,
 * w których UDP ma port docelowy 53.
 */
object DnsPacket {

    private const val IPV4_MIN_HEADER_SIZE = 20
    private const val UDP_HEADER_SIZE = 8
    private const val DNS_PORT = 53
    private const val UDP_PROTOCOL = 17

    /**
     * Odczytuje zapytanie DNS z pakietu IPv4/UDP.
     *
     * Zwraca null, jeśli pakiet nie jest obsługiwanym
     * zapytaniem DNS albo jest nieprawidłowy.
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

        val sourceAddress = packet.copyOfRange(12, 16)
        val destinationAddress = packet.copyOfRange(16, 20)

        val dnsMessage = packet.copyOfRange(
            udpOffset + UDP_HEADER_SIZE,
            udpOffset + udpLength
        )

        return DnsUdpQuery(
            sourceAddress = sourceAddress,
            destinationAddress = destinationAddress,
            sourcePort = sourcePort,
            dnsMessage = dnsMessage
        )
    }

    /**
     * Buduje pakiet IPv4/UDP z odpowiedzią DNS.
     *
     * Odpowiedź ma:
     * - źródłowy adres IP równy adresowi serwera DNS z zapytania;
     * - docelowy adres IP równy adresowi urządzenia;
     * - port źródłowy UDP 53;
     * - port docelowy UDP równy portowi źródłowemu zapytania.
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

        // Identification.
        writeU16(packet, 4, 0)

        // Flags and fragment offset.
        writeU16(packet, 6, 0)

        // TTL.
        packet[8] = 64

        // Protocol: UDP.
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
        val udpChecksum = calculateUdpChecksum(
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

    private fun calculateUdpChecksum(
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
