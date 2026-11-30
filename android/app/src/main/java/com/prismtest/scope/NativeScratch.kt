package com.prismtest.scope

import java.nio.ByteBuffer

data class SurfaceScratchResult(val score: Double, val peakContrast: Double, val supportedPixels: Int,
    val locationThreshold: Double = 4.0, val lines: List<LocalizedCandidate> = emptyList())

object NativeScratch {
    init { System.loadLibrary("prismvision") }
    private external fun analyze(buffer: ByteBuffer, offset: Int, rowStride: Int, pixelStride: Int,
                                 width: Int, height: Int): DoubleArray
    fun detect(buffer: ByteBuffer, offset: Int, rowStride: Int, pixelStride: Int,
               width: Int, height: Int): SurfaceScratchResult {
        val direct = if (buffer.isDirect) buffer else ByteBuffer.allocateDirect(buffer.capacity()).apply {
            put(buffer.duplicate().apply { clear() }); rewind()
        }
        val values = analyze(direct, offset, rowStride, pixelStride, width, height)
        return SurfaceScratchResult(values[0], values[1], values[2].toInt(),values[3],
            DefectLocations.decode(values,5,values[4].toInt(),width,height))
    }
}
