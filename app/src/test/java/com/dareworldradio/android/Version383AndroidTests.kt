// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only

package com.dareworldradio.android

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class Version383AndroidTests {

    @Test
    fun version383_metadataApplicationIdAndCatalogParityAreValid() {
        val repoRoot = findRepoRoot()
        val versionJson = JSONObject(File(repoRoot, "version.json").readText())
        assertEquals("3.8.4", versionJson.getString("version"))
        assertEquals(30804, versionJson.getInt("androidVersionCode"))
        assertEquals("v3.8.4", versionJson.getString("releaseTag"))
        assertEquals("com.dareworldradio.android", versionJson.getString("androidApplicationId"))

        val manifestFile = File(repoRoot, "app/src/main/assets/catalog/catalog-manifest.json")
        val manifest = JSONObject(manifestFile.readText())
        assertEquals("3.8.4", manifest.getString("catalog_version"))
        assertTrue(manifest.getInt("station_count") >= 63_090)

        val binFile = File(repoRoot, "app/src/main/assets/catalog/catalog.db.bin")
        val actualSha = MessageDigest.getInstance("SHA-256")
            .digest(binFile.readBytes())
            .joinToString("") { "%02x".format(it) }
        assertEquals(manifest.getString("gzip_sha256"), actualSha)

        val history = JSONObject(File(repoRoot, "app/src/main/assets/catalog/version-history.json").readText())
        assertEquals("3.8.4", history.getString("latestVersion"))
        assertEquals("3.8.4", history.getJSONArray("releases").getJSONObject(0).getString("version"))
    }

    @Test
    fun version383_adaptiveIconsAndAllMipmapDensitiesExist() {
        val repoRoot = findRepoRoot()
        val resDir = File(repoRoot, "app/src/main/res")

        val requiredXml = listOf(
            "drawable/ic_launcher_background.xml",
            "drawable/ic_launcher_foreground.xml",
            "drawable/ic_launcher_monochrome.xml",
            "mipmap-anydpi-v26/ic_launcher.xml",
            "mipmap-anydpi-v26/ic_launcher_round.xml",
        )
        for (rel in requiredXml) {
            val f = File(resDir, rel)
            assertTrue("Missing required Android icon resource: $rel", f.exists() && f.length() > 100)
        }

        val adaptiveXml = File(resDir, "mipmap-anydpi-v26/ic_launcher.xml").readText()
        assertTrue(adaptiveXml.contains("ic_launcher_background"))
        assertTrue(adaptiveXml.contains("ic_launcher_foreground"))
        assertTrue(adaptiveXml.contains("ic_launcher_monochrome"))

        val densities = listOf("mipmap-mdpi", "mipmap-hdpi", "mipmap-xhdpi", "mipmap-xxhdpi", "mipmap-xxxhdpi")
        for (d in densities) {
            val sq = File(resDir, "$d/ic_launcher.png")
            val rd = File(resDir, "$d/ic_launcher_round.png")
            assertTrue("Missing $d/ic_launcher.png", sq.exists() && sq.length() > 500)
            assertTrue("Missing $d/ic_launcher_round.png", rd.exists() && rd.length() > 500)
        }
    }

    private fun findRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(6) {
            if (File(dir, "version.json").exists() && File(dir, "app/src/main/res").exists()) {
                return dir
            }
            dir = dir.parentFile ?: return dir
        }
        return File(".")
    }
}
