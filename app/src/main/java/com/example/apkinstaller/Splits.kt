package com.example.apkinstaller

import android.os.Build

/** Picks the APKs to install from a split bundle (.apks, .xapk, .apkm). */
object Splits {

    private val ABIS = setOf("armeabi", "armeabi_v7a", "arm64_v8a", "x86", "x86_64", "mips", "mips64")

    /**
     * Returns the entry names to install with the base APK first, or null if there's no base.
     * Splits for other CPU architectures are left out, because Android rejects a native library
     * split it can't run. Language and screen density splits are all kept; Android uses the ones
     * that match the device.
     */
    fun choose(entries: List<String>, deviceAbis: List<String> = Build.SUPPORTED_ABIS.map { it.replace('-', '_') }): List<String>? {
        // Bundletool's .apks files hold both split sets and standalone APKs; the splits are what we want.
        val candidates = if (entries.any { it.startsWith("splits/") }) entries.filter { it.startsWith("splits/") } else entries
        val base = candidates.firstOrNull { isBase(fileName(it)) }
            ?: candidates.filterNot { isSplit(fileName(it)) }.singleOrNull()
            ?: return null
        val splits = candidates - base

        val abiSplits = splits.filter { abiOf(it) != null }
        val chosenAbi = deviceAbis.firstOrNull { abi -> abiSplits.any { abiOf(it) == abi } }
        val kept = if (chosenAbi == null) splits else splits.filter { abiOf(it).let { abi -> abi == null || abi == chosenAbi } }
        return listOf(base) + kept
    }

    private fun fileName(entry: String) = entry.substringAfterLast('/')

    private fun isBase(name: String) = name.equals("base.apk", ignoreCase = true) || name.startsWith("base-master", ignoreCase = true)

    private fun isSplit(name: String) =
        name.startsWith("split_", ignoreCase = true) || name.startsWith("config.", ignoreCase = true) ||
            name.startsWith("base-", ignoreCase = true)

    /** The CPU architecture a split is for, from names like split_config.arm64_v8a.apk or base-x86_64.apk. */
    private fun abiOf(entry: String): String? =
        fileName(entry).removeSuffix(".apk").split('.', '-').lastOrNull()?.lowercase()?.takeIf { it in ABIS }
}
