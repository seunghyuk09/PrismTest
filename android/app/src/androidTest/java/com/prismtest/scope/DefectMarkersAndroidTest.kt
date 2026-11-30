package com.prismtest.scope

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import kotlin.math.exp

@RunWith(AndroidJUnit4::class)
class DefectMarkersAndroidTest {
    private val context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private val background=Color.rgb(32,32,32)
    private fun candidate(x: Float=.5f,y: Float=.5f,half: Float=.05f)=LocalizedCandidate(
        NormalizedBounds(x-half,y-half,x+half,y+half),
        listOf(MarkPoint(x-half,y),MarkPoint(x+half,y)),9.0,30)
    private fun stats(type: DefectType,candidates: List<LocalizedCandidate>): RoiStats {
        val shapes=if(type==DefectType.HAZE) candidates.map { c -> c.copy(points=listOf(
            MarkPoint(c.bounds.left,c.bounds.top),MarkPoint(c.bounds.right,c.bounds.top),
            MarkPoint(c.bounds.right,c.bounds.bottom),MarkPoint(c.bounds.left,c.bounds.bottom))) } else candidates
        return RoiStats.EMPTY.copy(localizedTypes=setOf(type),
            dig=if(type==DefectType.DIG || type==DefectType.WHITE) DigResult(spots=candidates.map { c ->
                val b=c.bounds;DigSpot((b.left+b.right)/2,(b.top+b.bottom)/2,(b.right-b.left)/2,(b.bottom-b.top)/2,c.contrast,c.pixels)
            }) else DigResult(),
            scratchLocations=if(type==DefectType.SCRATCH) shapes else emptyList(),
            regions=RegionCandidates(8.0,1,if(type==DefectType.HAZE || type==DefectType.STAIN) shapes else emptyList(),
                if(type==DefectType.BLACK) shapes else emptyList()))
    }
    private fun draw(type: DefectType,candidates: List<LocalizedCandidate>,ranked: Boolean=true,size: Int=400): Bitmap =
        Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888).apply {
            eraseColor(background)
            CandidateOverlay.draw(Canvas(this),RectF(0f,0f,size.toFloat(),size.toFloat()),stats(type,candidates),setOf(type),ranked,12f,2f)
        }
    private fun near(bitmap: Bitmap,x: Int,y: Int,color: Int,radius: Int=2): Boolean =
        (y-radius..y+radius).any { yy -> (x-radius..x+radius).any { xx -> bitmap.getPixel(xx,yy)==color } }

    @Test fun nativeScratchReturnsTheActualLineCoordinatesAndKeepsItsV27Score() {
        val size=128; val bytes=ByteArray(size*size){18}
        for(x in 20..105) bytes[64*size+x]=27
        val buffer=ByteBuffer.allocateDirect(bytes.size).apply {put(bytes);rewind()}
        val found=NativeScratch.detect(buffer,0,size,1,size,size)
        assertEquals(9.0,found.score,0.0)
        assertEquals(1,found.lines.size)
        assertTrue(found.lines[0].points.size>=2)
        found.lines[0].points.forEach { assertEquals(64.5/size,it.y.toDouble(),.00001) }
        assertTrue(found.lines[0].bounds.left>=20f/size)
        assertTrue(found.lines[0].bounds.right<=106f/size)
    }
    @Test fun diffuseNativeRegionsRejectDotsThinLinesAndUniformFramesAndLocateASoftCloud() {
        val size=256
        fun analyze(pixels: ByteArray)=NativeRegions.detect(ByteBuffer.allocateDirect(pixels.size).apply {
            put(pixels);rewind()
        },0,size,1,size,size,true,true)
        assertTrue(analyze(ByteArray(size*size){18}).haze.isEmpty())
        val dot=ByteArray(size*size){18};dot[128*size+128]=180.toByte()
        assertTrue(analyze(dot).haze.isEmpty())
        val line=ByteArray(size*size){18};for(x in 25..230)line[128*size+x]=80
        assertTrue(analyze(line).haze.isEmpty())
        val pixels=ByteArray(size*size) { i ->
            val x=i%size-128.0;val y=i/size-128.0;(18+24*exp(-(x*x+y*y)/(2*14*14))).toInt().toByte()
        }
        val haze=analyze(pixels)
        assertTrue(haze.score>3);assertTrue(haze.haze.isNotEmpty())
        val b=haze.haze[0].bounds
        assertTrue(.5f in b.left..b.right && .5f in b.top..b.bottom)
        assertTrue(haze.haze[0].points.size>=3)
        for((width,height) in listOf(size to size,Int.MIN_VALUE to size,size to Int.MIN_VALUE)) {
            try {NativeRegions.detect(ByteBuffer.allocateDirect(20),0,size,1,width,height,true,true);fail("Invalid bounds")}
            catch(_: IllegalArgumentException) { }
        }
        try {NativeRegions.detect(ByteBuffer.allocateDirect(20),0,Int.MIN_VALUE,Int.MIN_VALUE,
            Int.MIN_VALUE,Int.MIN_VALUE,true,true);fail("Negative plane arithmetic must be rejected before multiplication")}
        catch(_: IllegalArgumentException) { }
    }
    @Test fun circlesDiamondsCrossesLinesAndShadedAreasAreVisuallyDifferent() {
        val images=DefectType.entries.associateWith { draw(it,listOf(candidate())) }
        val red=CandidateOverlay.rankColor(0)
        try {
            assertEquals(background,images.getValue(DefectType.DIG).getPixel(200,200))
            assertEquals(background,images.getValue(DefectType.WHITE).getPixel(200,200))
            assertTrue(near(images.getValue(DefectType.WHITE),210,189,red))
            assertFalse(near(images.getValue(DefectType.DIG),210,189,red))
            assertTrue(near(images.getValue(DefectType.DIG),215,185,red))
            assertFalse(near(images.getValue(DefectType.WHITE),215,185,red))
            assertTrue(near(images.getValue(DefectType.BLACK),200,200,red))
            assertTrue(near(images.getValue(DefectType.SCRATCH),200,200,red))
            val fill=images.getValue(DefectType.HAZE).getPixel(200,200)
            assertNotEquals(background,fill);assertNotEquals(red,fill)
            assertEquals(background,images.getValue(DefectType.STAIN).getPixel(200,200))
        } finally {images.values.forEach { it.recycle() }}
    }
    @Test fun everyFinalTypeKeepsRankColorsAndStopsDrawingAfterTenCandidates() {
        val candidates=(0 until 10).map { i -> candidate(.1f+(i%5)*.18f,.2f+(i/5)*.2f,.006f) }+candidate(.5f,.8f,.006f)
        for(type in DefectType.entries) {
            val bitmap=draw(type,candidates,size=800)
            try {
                candidates.take(10).forEachIndexed { index,c ->
                    val x=((c.bounds.left+c.bounds.right)/2*800).toInt();val y=((c.bounds.top+c.bounds.bottom)/2*800).toInt()
                    assertTrue("$type rank ${index+1}",near(bitmap,x,y,CandidateOverlay.rankColor(index),12))
                }
                for(y in 625..655) for(x in 385..415) assertEquals("$type candidate 11 must be absent",background,bitmap.getPixel(x,y))
            } finally {bitmap.recycle()}
        }
    }
    private fun contains(node: AccessibilityNodeInfo?,text: String): Boolean {
        if(node==null)return false
        return node.text?.contains(text)==true || (0 until node.childCount).any { contains(node.getChild(it),text) }
    }
    @Test fun scratchAndHazeSaveTheirOwnColorFrameGeometryAndOpenWithTheMatchingLegend() {
        fun frame(time: Long,type: DefectType)=EvidenceFrame(GraySnapshot(160,160,90,ByteArray(160*160){70}),time,"time",
            Roi(.5f,.5f,.8f),stats(type,listOf(candidate())),AppliedCamera(),ManualSettings(),"test-profile",
            ChromaSnapshot(80,80,ByteArray(6400){160.toByte()},ByteArray(6400){100}))
        fun result(type: DefectType,time: Long)=InspectionTypeResult(type,8.0,Verdict.NOT_READY,Verdict.NOT_READY,DefectModel(),frame(time,type),true)
        val record=InspectionRecord("test_"+Store.newInspectionId(),"start","end",8,Face.ALL,"test","v28","test-profile",
            Verdict.NOT_READY,null,20,100.0,listOf(result(DefectType.SCRATCH,101),result(DefectType.HAZE,202)))
        val saved=InspectionStorage.save(context,record)
        val json=context.contentResolver.openInputStream(Uri.parse(saved.reportUri))!!.bufferedReader().use {JSONObject(it.readText())}
        try {
            assertEquals(4,saved.imageCount)
            val types=json.getJSONArray("types")
            for(i in 0..1) {
                val type=types.getJSONObject(i);val f=type.getJSONObject("frame")
                assertEquals(if(i==0)101L else 202L,f.getLong("camera_timestamp_ns"))
                assertEquals(if(i==0)"polyline" else "shaded_polygon",type.getString("candidate_shape"))
                assertEquals(1,f.getJSONArray("localized_candidates").length())
                val files=type.getJSONObject("photos")
                val original=context.contentResolver.openInputStream(Uri.parse(files.getString("original_uri")))!!.use {BitmapFactory.decodeStream(it)}
                try {assertEquals(160,original.width);assertNotEquals(Color.red(original.getPixel(20,20)),Color.blue(original.getPixel(20,20)))}
                finally {original.recycle()}
            }
            ActivityScenario.launch<InspectionResultActivity>(Intent(context,InspectionResultActivity::class.java)
                .putExtra("report_uri",saved.reportUri)).use {
                val until=SystemClock.elapsedRealtime()+30_000;var opened=false
                val automation=InstrumentationRegistry.getInstrumentation().uiAutomation
                while(SystemClock.elapsedRealtime()<until) {
                    if(contains(automation.rootInActiveWindow,"선 = 스크래치 후보")){opened=true;break}
                    SystemClock.sleep(200)
                }
                assertTrue("Typed saved-result legend must match its picture",opened)
            }
        } finally {
            val types=json.getJSONArray("types")
            for(i in 0 until types.length()) {
                val files=types.getJSONObject(i).getJSONObject("photos")
                for(key in listOf("original_uri","annotated_uri"))context.contentResolver.delete(Uri.parse(files.getString(key)),null,null)
            }
            context.contentResolver.delete(Uri.parse(saved.reportUri),null,null)
        }
    }
}
