package com.prismtest.scope

import android.graphics.ImageFormat
import android.graphics.Rect
import androidx.camera.core.ImageInfo
import androidx.camera.core.ImageProxy
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy
import java.nio.ByteBuffer

/** Synthetic pixels exercise JNI and protocol wiring, not real scratch sensitivity. */
@RunWith(AndroidJUnit4::class)
class SurfaceInspectionAndroidTest {
    private val size = 80
    private fun pixels(line: Int? = null): ByteArray = ByteArray(size*size) { index ->
        (if (index/size == size/2 && line != null) line else 90).toByte()
    }
    private fun detect(data: ByteArray) = NativeScratch.detect(ByteBuffer.allocateDirect(data.size).apply {
        put(data); rewind()
    }, 0, size, 1, size, size)

    @Test fun nativeRecognizesNarrowBrightAndDarkLinesAndPreservesStridedInput() {
        for (value in listOf(99, 81)) {
            val data = pixels(value)
            val packed = detect(data)
            assertEquals(9.0, packed.score, 0.0)
            assertTrue(packed.supportedPixels > 0)
            val stride = size*2+13; val offset = 17
            val padded = ByteBuffer.allocateDirect(offset+stride*size)
            for (y in 0 until size) for (x in 0 until size)
                padded.put(offset+y*stride+x*2, data[y*size+x])
            assertEquals(packed, NativeScratch.detect(padded, offset, stride, 2, size, size))
        }
    }
    @Test fun nativeDoesNotTreatAnIsolatedDotUniformImageOrClippedLineAsScratchEvidence() {
        assertEquals(0.0, detect(pixels()).score, 0.0)
        assertEquals(0.0, detect(pixels(255)).score, 0.0)
        val point = pixels(); point[size/2*size+size/2] = 150.toByte()
        assertEquals(0.0, detect(point).score, 0.0)
        val edge = ByteArray(size*size) { if (it/size < size/2) 90 else 130.toByte() }
        assertEquals(0.0, detect(edge).score, 0.0)
        for ((width,height) in listOf(size to size, Int.MIN_VALUE to size, size to Int.MIN_VALUE)) {
            try {
                NativeScratch.detect(ByteBuffer.allocateDirect(20), 0, size, 1, width, height)
                fail("Invalid camera-plane bounds must fail")
            } catch (_: IllegalArgumentException) { }
        }
    }
    @Test fun sameCameraFrameUsesTheSurfaceFeatureOnlyWhenTheProtocolRequestsIt() {
        val buffer = ByteBuffer.allocateDirect(size*size).apply { put(pixels(99)); rewind() }
        fun <T> proxy(type: Class<T>, values: (String) -> Any?): T = type.cast(Proxy.newProxyInstance(
            type.classLoader, arrayOf(type)) { _, method, _ -> values(method.name) })
        val plane = proxy(ImageProxy.PlaneProxy::class.java) { when (it) {
            "getBuffer" -> buffer; "getRowStride" -> size; "getPixelStride" -> 1; else -> error(it)
        } }
        val info = proxy(ImageInfo::class.java) { when (it) {
            "getRotationDegrees" -> 0; "getTimestamp" -> 1L; else -> error(it)
        } }
        val image = proxy(ImageProxy::class.java) { when (it) {
            "getPlanes" -> arrayOf(plane); "getCropRect" -> Rect(0,0,size,size)
            "getWidth", "getHeight" -> size; "getImageInfo" -> info
            "getFormat" -> ImageFormat.YUV_420_888; "close", "getImage" -> null; else -> error(it)
        } }
        val surface = Stats.analyze(image, Roi(.5f,.5f,1f), surfaceScratch = true)
        assertEquals(9.0, DefectType.SCRATCH.score(surface), 0.0)
        assertTrue(surface.dig.spots.isEmpty())
        assertNull(Stats.analyze(image, Roi(.5f,.5f,1f)).surfaceScratch)
        assertNull(CaptureScenePolicy.issue(surface, setOf(DefectType.SCRATCH), InspectionLighting.SURFACE_SCRATCH))
        assertNotNull(CaptureScenePolicy.issue(surface, setOf(DefectType.SCRATCH), InspectionLighting.DARK_FIELD))
    }
    @Test fun lightingCalibrationBanksAreIndependentAndOldKeysRemainReadable() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val type = DefectType.SCRATCH
        val dark = InspectionLighting.DARK_FIELD; val surface = InspectionLighting.SURFACE_SCRATCH
        val oldDark = DefectModel.load(context, type); val oldSurface = DefectModel.load(context,type,surface)
        val oldDarkProfile = Prefs.modelProfile(context,type); val oldSurfaceProfile = Prefs.modelProfile(context,type,surface)
        try {
            val a = DefectModel(List(5) { 8.0 }, List(3) { 80.0 })
            val b = DefectModel(List(5) { 2.0 }, List(3) { 20.0 })
            DefectModel.save(context,type,a)
            Prefs.setModelProfile(context,type,"v26-old-profile")
            DefectModel.save(context,type,b,surface)
            Prefs.setModelProfile(context,type,"surface-profile",surface)
            assertEquals(a,DefectModel.load(context,type,dark))
            assertEquals("v26-old-profile",Prefs.modelProfile(context,type))
            assertEquals(b,DefectModel.load(context,type,surface))
            assertEquals("surface-profile",Prefs.modelProfile(context,type,surface))
            DefectModel.save(context,type,DefectModel(),surface)
            assertEquals(a,DefectModel.load(context,type))
        } finally {
            DefectModel.save(context,type,oldDark); DefectModel.save(context,type,oldSurface,surface)
            Prefs.setModelProfile(context,type,oldDarkProfile); Prefs.setModelProfile(context,type,oldSurfaceProfile,surface)
        }
    }
}
