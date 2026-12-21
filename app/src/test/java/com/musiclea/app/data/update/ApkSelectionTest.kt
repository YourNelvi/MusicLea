package com.musiclea.app.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApkSelectionTest {

    private val releaseAssets = listOf(
        "SoundReel-v1.2.8-arm64-v8a.apk",
        "SoundReel-v1.2.8-armeabi-v7a.apk",
        "SoundReel-v1.2.8-universal.apk",
    )

    @Test
    fun `selects arm64 apk on arm64 device`() {
        assertEquals(0, selectApkIndex(releaseAssets, listOf("arm64-v8a", "armeabi-v7a")))
    }

    @Test
    fun `selects armeabi-v7a apk on 32-bit device`() {
        assertEquals(1, selectApkIndex(releaseAssets, listOf("armeabi-v7a", "armeabi")))
    }

    @Test
    fun `falls back to universal apk when no abi matches`() {
        assertEquals(2, selectApkIndex(releaseAssets, listOf("x86_64")))
    }

    @Test
    fun `falls back to generic apk when neither abi nor universal matches`() {
        val names = listOf("SoundReel-v1.2.8-arm64-v8a.apk", "SoundReel-v1.2.8.apk")
        assertEquals(1, selectApkIndex(names, listOf("x86_64")))
    }

    @Test
    fun `returns null when asset list is empty`() {
        assertNull(selectApkIndex(emptyList(), listOf("arm64-v8a")))
    }
}
