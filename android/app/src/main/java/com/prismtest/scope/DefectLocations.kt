package com.prismtest.scope

import kotlin.math.max
import kotlin.math.min

data class MarkPoint(val x: Float, val y: Float)
data class LocalizedCandidate(val bounds: NormalizedBounds, val points: List<MarkPoint> = emptyList(),
    val contrast: Double, val pixels: Int)
data class RegionCandidates(val score: Double = 0.0, val sampleStep: Int = 1,
    val haze: List<LocalizedCandidate> = emptyList(), val dark: List<LocalizedCandidate> = emptyList())

/** Geometry is normalized in the same display frame as the camera preview and saved PNG.
 * A selected type specifies a candidate search; a shape is not a material diagnosis. */
object DefectLocations {
    const val STYLE = "type-shapes-v1"
    fun map(candidate: LocalizedCandidate, point: (Float, Float) -> Pair<Float, Float>): LocalizedCandidate {
        val b = candidate.bounds
        val a = point(b.left,b.top); val z = point(b.right,b.bottom)
        return candidate.copy(bounds = NormalizedBounds(min(a.first,z.first),min(a.second,z.second),
            max(a.first,z.first),max(a.second,z.second)), points = candidate.points.map {
            val p = point(it.x,it.y); MarkPoint(p.first,p.second)
        })
    }
    fun fromRoi(candidate: LocalizedCandidate, roi: PixelBounds, width: Int, height: Int, rotation: Int) =
        map(candidate) { x,y -> FrameTransform.toDisplay((roi.left+x*(roi.right-roi.left+1))/width,
            (roi.top+y*(roi.bottom-roi.top+1))/height,rotation) }

    fun candidates(type: DefectType, stats: RoiStats): List<LocalizedCandidate> = when(type) {
        DefectType.DIG, DefectType.WHITE -> stats.dig.spots.map { p ->
            LocalizedCandidate(NormalizedBounds(p.cx-p.rx,p.cy-p.ry,p.cx+p.rx,p.cy+p.ry),
                contrast = p.contrast,pixels = p.pixels)
        }
        DefectType.SCRATCH -> stats.scratchLocations
        DefectType.HAZE, DefectType.STAIN -> stats.regions.haze
        DefectType.BLACK -> stats.regions.dark
    }
    fun localized(type: DefectType, stats: RoiStats) = type == DefectType.DIG || type in stats.localizedTypes
    fun ready(stats: RoiStats,types: Set<DefectType>) = stats.pixels>0 && types.all { it in stats.localizedTypes }
    fun shape(type: DefectType) = when(type) {
        DefectType.DIG -> "circle"
        DefectType.WHITE -> "diamond"
        DefectType.BLACK -> "cross"
        DefectType.SCRATCH -> "polyline"
        DefectType.HAZE -> "shaded_polygon"
        DefectType.STAIN -> "rounded_box"
    }
    fun legend(type: DefectType) = when(type) {
        DefectType.DIG -> "원 = 디그 후보"
        DefectType.WHITE -> "마름모 = 흰 이물 후보"
        DefectType.BLACK -> "× = 검정 이물 후보"
        DefectType.SCRATCH -> "선 = 스크래치 후보"
        DefectType.HAZE -> "반투명 영역 = 안개 후보 · 내부 여부는 확인이 필요합니다"
        DefectType.STAIN -> "둥근 사각형 = 표면 얼룩 후보 · 표면 여부는 확인이 필요합니다"
    }
    fun summary(stats: RoiStats, types: Set<DefectType>): String = types.joinToString(" · ") {
        "${it.label} ${candidates(it,stats).size}"
    }.ifEmpty { "표시할 검사 유형을 선택해주세요" }

    /** Native records contain pixel bounds and up to 12 path vertices. */
    fun decode(values: DoubleArray, start: Int, count: Int, width: Int, height: Int): List<LocalizedCandidate> {
        require(width>0 && height>0 && count in 0..32 && start>=0 && start.toLong()+count*31L<=values.size)
        return List(count) { i ->
            val at=start+i*31; val points=values[at+6].toInt()
            require(points in 0..12 && (0 until 31).all { values[at+it].isFinite() })
            val bounds=NormalizedBounds((values[at]/width).toFloat(),(values[at+1]/height).toFloat(),
                (values[at+2]/width).toFloat(),(values[at+3]/height).toFloat())
            require(bounds.left>=0f && bounds.top>=0f && bounds.right<=1f && bounds.bottom<=1f &&
                bounds.left<bounds.right && bounds.top<bounds.bottom)
            LocalizedCandidate(bounds,List(points) { p ->
                MarkPoint((values[at+7+p*2]/width).toFloat(),(values[at+8+p*2]/height).toFloat())
            },values[at+4],values[at+5].toInt())
        }
    }
}
