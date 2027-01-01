package com.yahpz.domain

/** True when the installed build is below the server minimum (hard force update). */
fun needsForceUpdate(currentVersionCode: Int, minVersionCode: Int): Boolean =
    currentVersionCode < minVersionCode

/** True when the build may keep running but a newer APK is available. */
fun needsOptionalUpdate(
    currentVersionCode: Int,
    minVersionCode: Int,
    latestVersionCode: Int,
): Boolean =
    currentVersionCode >= minVersionCode && currentVersionCode < latestVersionCode

/** The most the bar shows while the file's size is only a guess, so it never says 100% too early. */
private const val MAX_GUESSED_SHARE = 0.95f

/** How much of an update was downloaded, 0 to 1. [likelySize] is used only when [knownSize] is null. */
fun downloadShare(copied: Long, knownSize: Long?, likelySize: Long): Float {
    if (knownSize != null) return (copied.toFloat() / knownSize).coerceIn(0f, 1f)
    if (likelySize <= 0) return 0f
    return (copied.toFloat() / likelySize).coerceIn(0f, MAX_GUESSED_SHARE)
}
