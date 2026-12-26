package app.fjj.p2ptap.config

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IpAddressValidatorTest {
    @Test
    fun acceptsValidIpv4Literals() {
        assertTrue(isNumericIpAddressCompat("0.0.0.0"))
        assertTrue(isNumericIpAddressCompat("8.8.8.8"))
        assertTrue(isNumericIpAddressCompat("10.10.0.1"))
        assertTrue(isNumericIpAddressCompat("255.255.255.255"))
    }

    @Test
    fun acceptsValidIpv6Literals() {
        assertTrue(isNumericIpAddressCompat("::"))
        assertTrue(isNumericIpAddressCompat("::1"))
        assertTrue(isNumericIpAddressCompat("fd00::"))
        assertTrue(isNumericIpAddressCompat("fd00::1"))
        assertTrue(isNumericIpAddressCompat("2001:4860:4860::8888"))
        assertTrue(isNumericIpAddressCompat("2001:0db8:85a3:0000:0000:8a2e:0370:7334"))
        assertTrue(isNumericIpAddressCompat("::ffff:192.0.2.1"))
        assertTrue(isNumericIpAddressCompat("64:ff9b::192.0.2.33"))
        assertTrue(isNumericIpAddressCompat("0:0:0:0:0:ffff:192.0.2.1"))
        assertTrue(isNumericIpAddressCompat("1:2:3:4:5:6:7::"))
    }

    @Test
    fun rejectsHostnamesPortsCidrsAndMalformedAddresses() {
        for (invalid in listOf(
            "",
            " ",
            " 8.8.8.8",
            "8.8.8.8 ",
            "dns.google",
            "localhost",
            "8.8.8.8:53",
            "8.8.8.8/32",
            "10.0.0",
            "10.0.0.256",
            "10.01.0.1",
            "-1.0.0.1",
            "[::1]",
            ":::",
            "1::2::3",
            "::1:",
            ":1::",
            "1:2:3:4:5:6:7",
            "1:2:3:4:5:6:7:8:9",
            "1:2:3:4:5:6:7::8",
            "192.0.2.1::",
            "1:2:3:4:5:6:192.0.2.1:7",
            "2001:db8::gggg"
        )) {
            assertFalse("Expected invalid for '$invalid'", isNumericIpAddressCompat(invalid))
        }
    }
}
