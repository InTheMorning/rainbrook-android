package org.rainbrook.rainbrook

/**
 * musicindex ADR 0083: the build values of the app and its version line. The iPhone app has the same type in
 * `Rainbrook/Core/BuildValues.swift`, and the crate `musicindex-build-info` gives the same line form to the Rust apps.
 * An empty or blank value is not known.
 */
class BuildValues(val name: String, version: String?, gitRevision: String?, builtAt: String?) {
    /** The `versionName` of the app, or null. */
    val version: String? = known(version)

    /** The short hash of the commit, with `-dirty` for a build with uncommitted changes, or null (R-VERSION-1). */
    val gitRevision: String? = known(gitRevision)

    /** The build time in UTC, in the form `2026-12-18T18:00:00Z`, or null (R-VERSION-1). */
    val builtAt: String? = known(builtAt)

    /**
     * R-VERSION-2 and R-VERSION-8 item 3: `Rainbrook 0.1.0 (a1b2c3d, 2026-12-18)`. The parentheses contain only the
     * known values. With no known value, the line has no parentheses.
     */
    val versionLine: String
        get() {
            val head = listOfNotNull(name, version).joinToString(" ")
            val known = listOfNotNull(gitRevision, builtAt?.take(10))
            return if (known.isEmpty()) head else "$head (${known.joinToString(", ")})"
        }

    companion object {
        /** The values of this build, from the Gradle task `writeBuildValues`. */
        val current = BuildValues(
            "Rainbrook",
            GeneratedBuildValues.version,
            GeneratedBuildValues.gitRevision,
            GeneratedBuildValues.builtAt,
        )

        private fun known(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }
    }
}
