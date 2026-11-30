package com.prismtest.scope

import java.nio.ByteBuffer

object NativeRegions {
    init { System.loadLibrary("prismvision") }
    private external fun analyze(buffer: ByteBuffer, offset: Int, rowStride: Int, pixelStride: Int,
        width: Int, height: Int, diffuse: Boolean, dark: Boolean): DoubleArray
    fun detect(buffer: ByteBuffer, offset: Int, rowStride: Int, pixelStride: Int,
        width: Int, height: Int, diffuse: Boolean, dark: Boolean): RegionCandidates {
        val direct=if(buffer.isDirect) buffer else ByteBuffer.allocateDirect(buffer.capacity()).apply {
            put(buffer.duplicate().apply { clear() }); rewind()
        }
        val v=analyze(direct,offset,rowStride,pixelStride,width,height,diffuse,dark)
        val haze=v[2].toInt(); val black=v[3].toInt()
        return RegionCandidates(v[0],v[1].toInt(),DefectLocations.decode(v,4,haze,width,height),
            DefectLocations.decode(v,4+haze*31,black,width,height))
    }
}
