package com.prismtest.scope

import org.junit.Assert.*
import org.junit.Test

class SurfaceInspectionTest {
    private val surface = InspectionLighting.SURFACE_SCRATCH
    private val dark = InspectionLighting.DARK_FIELD
    private val scratch = setOf(DefectType.SCRATCH)
    private val weakReflection = RoiStats.EMPTY.copy(pixels = 1000, median = 90, p99 = 130,
        satRatio = .001, dig = DigResult(maskedFraction = .20))

    @Test fun weakSurfaceReflectionIsAllowedWithoutRelaxingDarkFieldRules() {
        assertNull(CaptureScenePolicy.issue(weakReflection, scratch, surface))
        assertNotNull(CaptureScenePolicy.issue(weakReflection, scratch, dark))
        assertNull(CaptureScenePolicy.issue(weakReflection.copy(median = 20, dig = DigResult()), scratch, dark))
    }
    @Test fun clippingDarknessAndMissingPixelsStillRequireRecheck() {
        assertNotNull(CaptureScenePolicy.issue(weakReflection.copy(satRatio = .021), scratch, surface))
        assertNotNull(CaptureScenePolicy.issue(weakReflection.copy(median = 2, p99 = 5), scratch, surface))
        assertNotNull(CaptureScenePolicy.issue(weakReflection.copy(pixels = 99), scratch, surface))
        assertNotNull(CaptureScenePolicy.issue(weakReflection, scratch + DefectType.DIG, surface))
    }
    @Test fun switchingLightingKeepsLegacyKeysAndCannotReuseDarkFieldCalibration() {
        assertEquals("scratch", dark.storageKey(DefectType.SCRATCH))
        assertEquals("profile-v26", dark.profile("profile-v26"))
        assertNotEquals(dark.storageKey(DefectType.SCRATCH), surface.storageKey(DefectType.SCRATCH))
        assertNotEquals(dark.profile("same-camera"), surface.profile("same-camera"))
        assertEquals(dark, InspectionLighting.of(null))
        assertEquals(dark, InspectionLighting.of("unknown-future-mode"))
    }
    @Test fun surfaceLineScoreDoesNotSilentlyFallBackToTheOldGlobalContrast() {
        val stats = weakReflection.copy(contrast = 70.0, linearity = .8)
        assertEquals(56.0, DefectType.SCRATCH.score(stats), .0001)
        assertEquals(0.0, DefectType.SCRATCH.score(stats.copy(surfaceScratch = SurfaceScratchResult(0.0, 0.0, 0))), 0.0)
        assertEquals(7.0, DefectType.SCRATCH.score(stats.copy(surfaceScratch = SurfaceScratchResult(7.0, 9.0, 12))), 0.0)
    }
}
