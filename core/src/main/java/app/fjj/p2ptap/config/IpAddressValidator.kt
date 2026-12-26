package app.fjj.p2ptap.config

import android.net.InetAddresses
import android.os.Build

/** Returns true if [value] is a valid numeric IPv4 or IPv6 literal without performing DNS lookups. */
fun isNumericIpAddress(value: String): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        return InetAddresses.isNumericAddress(value)
    }
    return isNumericIpAddressCompat(value)
}

internal fun isNumericIpAddressCompat(value: String): Boolean =
    isValidIpv4Literal(value) || isValidIpv6Literal(value)

private fun isValidIpv4Literal(value: String): Boolean {
    val parts = value.split('.')
    if (parts.size != 4) return false
    for (part in parts) {
        if (part.isEmpty() || part.length > 3) return false
        if (part.length > 1 && part[0] == '0') return false
        for (ch in part) {
            if (ch !in '0'..'9') return false
        }
        if (part.toInt() > 255) return false
    }
    return true
}

private fun isValidIpv6Literal(value: String): Boolean {
    if (!value.contains(':')) return false
    val doubleColonIdx = value.indexOf("::")
    val explicitHextets: Int
    val allGroups: List<String>

    if (doubleColonIdx < 0) {
        allGroups = value.split(':')
        if (allGroups.any { it.isEmpty() }) return false
        explicitHextets = countHextets(allGroups) ?: return false
        return explicitHextets == 8
    }

    if (value.indexOf("::", doubleColonIdx + 2) >= 0) return false
    val left = value.substring(0, doubleColonIdx)
    val right = value.substring(doubleColonIdx + 2)
    val leftGroups = if (left.isEmpty()) emptyList() else left.split(':')
    val rightGroups = if (right.isEmpty()) emptyList() else right.split(':')
    if (leftGroups.any { it.isEmpty() } || rightGroups.any { it.isEmpty() }) return false
    // Trailing embedded IPv4 is only valid when non-empty right-hand groups exist (e.g. ::192.0.2.1),
    // never on the left side before "::" (e.g. 192.0.2.1:: is invalid).
    if (leftGroups.any { it.contains('.') }) return false

    val leftCount = countHexOnlyGroups(leftGroups) ?: return false
    val rightCount = countHextets(rightGroups) ?: return false
    explicitHextets = leftCount + rightCount
    return explicitHextets <= 7
}

private fun countHexOnlyGroups(groups: List<String>): Int? {
    for (group in groups) {
        if (!isValidHexGroup(group)) return null
    }
    return groups.size
}

private fun countHextets(groups: List<String>): Int? {
    var total = 0
    for (i in groups.indices) {
        val group = groups[i]
        if (i == groups.lastIndex && group.contains('.')) {
            if (!isValidIpv4Literal(group)) return null
            total += 2
        } else {
            if (!isValidHexGroup(group)) return null
            total += 1
        }
    }
    return total
}

private fun isValidHexGroup(group: String): Boolean {
    if (group.length !in 1..4) return false
    for (ch in group) {
        val isHex = ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'
        if (!isHex) return false
    }
    return true
}
