package io.github.ramenagii.notiglance.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupTest {
    @Test fun lightweightRenderingUsesTheDeviceClassAndPhysicalMemory() {
        val gib = 1024L * 1024 * 1024
        assertTrue(needsSoftwareRendering(lowRam = false, totalBytes = 2 * gib))
        assertTrue(needsSoftwareRendering(lowRam = false, totalBytes = 2014356L * 1024))
        assertTrue(needsSoftwareRendering(lowRam = true, totalBytes = 3 * gib))
        assertFalse(needsSoftwareRendering(lowRam = false, totalBytes = 4 * gib))
    }
}
