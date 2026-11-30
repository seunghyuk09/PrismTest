package com.prismtest.scope

/** Sampling/lighting protocols have independent learned criteria. Dark-field keys retain
 * their v26 spelling, so opting into surface lighting cannot erase the old criteria. */
enum class InspectionLighting(val key: String, val label: String, val storageSuffix: String) {
    DARK_FIELD("dark-field", "암시야", ""),
    SURFACE_SCRATCH("surface-scratch-v1", "표면광 스크래치", "_surface_scratch_v1");

    val surface: Boolean get() = this == SURFACE_SCRATCH
    fun storageKey(type: DefectType): String = type.key + storageSuffix
    fun profile(base: String): String = if (surface) "$base|lighting=$key|scratch=ridge-v1" else base
    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: DARK_FIELD
    }
}

/** Weak reflected illumination is valid in the surface protocol. Clipped glare, empty
 * frames and mixed/unsupported defect types still cannot become an inspection result. */
object CaptureScenePolicy {
    const val DARK_LIMIT = 45
    const val SAT_LIMIT = .02
    fun issue(stats: RoiStats, types: Set<DefectType>, lighting: InspectionLighting): String? = when {
        stats.pixels < 100 -> "검사 영역에 유효한 영상이 없습니다"
        lighting.surface && types != setOf(DefectType.SCRATCH) -> "표면광 모드는 스크래치만 검사합니다"
        !lighting.surface && types.any { it != DefectType.DIG } && stats.median > DARK_LIMIT ->
            "밝은 띠·손가락을 피해 어두운 검사면을 조준하세요"
        stats.satRatio > SAT_LIMIT || (!lighting.surface && stats.dig.maskedFraction > .10) ->
            "반사광이 검사 영역을 가립니다. 각도를 바꾸거나 노출을 낮추세요"
        stats.median < 3 && stats.p99 < 6 -> "검사면이 보이지 않습니다. 조명·초점을 확인하세요"
        else -> null
    }
}
