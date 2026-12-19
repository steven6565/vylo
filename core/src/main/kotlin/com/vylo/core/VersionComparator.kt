package com.vylo.core

/**
 * Strict semantic version comparison for optional GitHub Releases update checks.
 */
object VersionComparator {

    private val SEMVER_REGEX = Regex("""^[vV]?(\d+)\.(\d+)\.(\d+)(?:-[0-9A-Za-z.-]+)?$""")

    data class SemVer(val major: Int, val minor: Int, val patch: Int, val isPrerelease: Boolean) : Comparable<SemVer> {
        override fun compareTo(other: SemVer): Int {
            if (major != other.major) return major.compareTo(other.major)
            if (minor != other.minor) return minor.compareTo(other.minor)
            if (patch != other.patch) return patch.compareTo(other.patch)
            // Stable release is newer than same-version prerelease
            return when {
                !isPrerelease && other.isPrerelease -> 1
                isPrerelease && !other.isPrerelease -> -1
                else -> 0
            }
        }
    }

    fun parse(version: String?): SemVer? {
        if (version.isNullOrBlank()) return null
        val trimmed = version.trim()
        val match = SEMVER_REGEX.matchEntire(trimmed) ?: return null
        return SemVer(
            major = match.groupValues[1].toIntOrNull() ?: return null,
            minor = match.groupValues[2].toIntOrNull() ?: return null,
            patch = match.groupValues[3].toIntOrNull() ?: return null,
            isPrerelease = trimmed.contains('-')
        )
    }

    fun isNewer(currentVersion: String, candidateTag: String): Boolean {
        val current = parse(currentVersion) ?: return false
        val candidate = parse(candidateTag) ?: return false
        if (candidate.isPrerelease) return false
        return candidate > current
    }
}
