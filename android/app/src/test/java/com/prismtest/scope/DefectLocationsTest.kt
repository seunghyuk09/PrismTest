package com.prismtest.scope

import org.junit.Assert.*
import org.junit.Test

class DefectLocationsTest {
    private val line=LocalizedCandidate(NormalizedBounds(.2f,.3f,.8f,.6f),
        listOf(MarkPoint(.25f,.35f),MarkPoint(.75f,.55f)),9.0,30)
    @Test fun sixthTypeHasAnIndependentModelKeyAndDoesNotReuseStainScores() {
        assertEquals("haze_v1",DefectType.HAZE.key)
        assertNotEquals(DefectType.STAIN.key,DefectType.HAZE.key)
        val stats=RoiStats.EMPTY.copy(contrast=100.0,regions=RegionCandidates(score=6.0))
        assertEquals(6.0,DefectType.HAZE.score(stats),0.0)
        assertEquals(Verdict.NOT_READY,DefectModel().judge(6.0))
        val uniform=DefectModel(List(5){0.0},List(3){0.0})
        assertEquals(Verdict.RECHECK,uniform.judge(0.0))
    }
    @Test fun eachTypeHasItsOwnShapeAndOnlyItsOwnGeometry() {
        assertEquals(6,DefectType.entries.map(DefectLocations::shape).toSet().size)
        val stats=RoiStats.EMPTY.copy(scratchLocations=listOf(line),localizedTypes=setOf(DefectType.SCRATCH))
        assertEquals(listOf(line),DefectLocations.candidates(DefectType.SCRATCH,stats))
        assertTrue(DefectLocations.candidates(DefectType.HAZE,stats).isEmpty())
        assertFalse(DefectLocations.localized(DefectType.HAZE,stats))
        assertEquals("스크래치 1",DefectLocations.summary(stats,setOf(DefectType.SCRATCH)))
        assertFalse(DefectLocations.ready(stats,setOf(DefectType.SCRATCH)))
        assertTrue(DefectLocations.ready(stats.copy(pixels=100),setOf(DefectType.SCRATCH)))
        assertFalse(DefectLocations.ready(stats.copy(pixels=100),setOf(DefectType.HAZE)))
    }
    @Test fun roiRotationAndSavedFullFrameCropKeepEveryLineVertexOnTheSourcePixel() {
        val bounds=PixelBounds(20,10,79,49);val crop=FrameCrop(40,30,140,110)
        for(rotation in listOf(0,90,180,270)) {
            val display=DefectLocations.fromRoi(line,bounds,100,80,rotation)
            val saved=DefectLocations.map(display) { x,y -> EvidenceCoordinates.point(x,y,crop,200,160,rotation) }
            for(i in line.points.indices) {
                val raw=line.points[i]
                val expected=FrameTransform.toDisplay((40+20+raw.x*60)/200,(30+10+raw.y*40)/160,rotation)
                assertEquals(expected.first,saved.points[i].x,.00001f)
                assertEquals(expected.second,saved.points[i].y,.00001f)
                assertTrue(saved.points[i].x in saved.bounds.left..saved.bounds.right)
                assertTrue(saved.points[i].y in saved.bounds.top..saved.bounds.bottom)
            }
        }
    }
    @Test fun evidenceStatsTransformLineAndHazeGeometryTogetherWithoutMovingTheirScores() {
        val stats=RoiStats.EMPTY.copy(scratchLocations=listOf(line),regions=RegionCandidates(7.0,2,listOf(line)),
            localizedTypes=setOf(DefectType.SCRATCH,DefectType.HAZE))
        val mapped=EvidenceCoordinates.stats(stats,FrameCrop(40,30,140,110),200,160,0)
        assertEquals(.3f,mapped.scratchLocations[0].bounds.left,.00001f)
        assertEquals(mapped.scratchLocations,mapped.regions.haze)
        assertEquals(7.0,mapped.regions.score,0.0)
        assertEquals(stats.localizedTypes,mapped.localizedTypes)
    }
    @Test fun typedReportRetainsAllLocationsAndDoesNotMixPeakFrames() {
        fun frame(time: Long,stats: RoiStats)=EvidenceFrame(GraySnapshot(100,100,0,ByteArray(10000)),time,"time",
            Roi(.5f,.5f,1f),stats,AppliedCamera(),ManualSettings(),"profile")
        val scratch=frame(100,RoiStats.EMPTY.copy(scratchLocations=List(12){line},localizedTypes=setOf(DefectType.SCRATCH)))
        val haze=frame(200,RoiStats.EMPTY.copy(regions=RegionCandidates(8.0,2,listOf(line)),localizedTypes=setOf(DefectType.HAZE)))
        fun result(type: DefectType,f: EvidenceFrame)=InspectionTypeResult(type,8.0,Verdict.NOT_READY,Verdict.NOT_READY,DefectModel(),f,true)
        val record=InspectionRecord("id","start","end",8,Face.ALL,"","v28","profile",Verdict.NOT_READY,null,30,100.0,
            listOf(result(DefectType.SCRATCH,scratch),result(DefectType.HAZE,haze)))
        val types=InspectionJson.encode(record,emptyMap()).getJSONArray("types")
        val a=types.getJSONObject(0);val b=types.getJSONObject(1)
        assertEquals("type_candidates_v1",a.getString("location_mode"))
        assertEquals("polyline",a.getString("candidate_shape"))
        assertEquals(10,a.getInt("max_displayed_candidates"))
        assertEquals(12,a.getJSONObject("frame").getJSONArray("localized_candidates").length())
        assertEquals(100,a.getJSONObject("frame").getLong("camera_timestamp_ns"))
        assertEquals(200,b.getJSONObject("frame").getLong("camera_timestamp_ns"))
        assertEquals("shaded_polygon",b.getString("candidate_shape"))
        assertEquals(1,b.getJSONObject("frame").getJSONArray("localized_candidates").length())
    }
    @Test fun legacyFramesCannotClaimNewLocalizationWhenItWasNeverComputed() {
        assertFalse(DefectLocations.localized(DefectType.SCRATCH,RoiStats.EMPTY))
        assertFalse(DefectLocations.localized(DefectType.HAZE,RoiStats.EMPTY))
        assertTrue(DefectLocations.localized(DefectType.DIG,RoiStats.EMPTY))
    }
    @Test fun nativeRecordDecoderRejectsTruncationAndInvalidBounds() {
        for(data in listOf(DoubleArray(5),DoubleArray(31),DoubleArray(31).apply { this[0]=Double.NaN })) {
            try { DefectLocations.decode(data,0,1,100,100);fail("Invalid geometry must be rejected") }
            catch(_: IllegalArgumentException) { }
        }
    }
    @Test fun csvSchemaIncludesSixTypesWithoutAppendingToTheOldFiveTypeFile() {
        val header=Store.csvHeader.split(',')
        assertTrue("haze_v1_score" in header)
        assertEquals(6,header.count { it.endsWith("_good_n") })
        assertEquals(header.size,header.toSet().size)
    }
}
