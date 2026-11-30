package com.prismtest.scope

import android.content.Context

/**
 * 사용자가 고른 운영 설정.
 *
 * 판정 기준([DefectModel])과 달리 이쪽은 "어떻게 검사할지"에 대한 취향이다.
 * 앱을 껐다 켜도 유지되어야 한다 — 매번 다시 맞추게 하면 결국 기본값으로 쓰게 되고,
 * 그러면 설정이 있으나 마나다.
 */
object Prefs {
    private const val PREF = "prismscope"

    /** 검사 시간 후보. 짧으면 각도를 못 훑고, 길면 손이 흔들린다. */
    val INSPECT_CHOICES = listOf(5, 8, 12, 20)

    /** 등록 시간 후보. 기준을 만드는 작업이라 검사보다 넉넉하게 훑는다. */
    val ENROLL_CHOICES = listOf(10, 20, 30, 45)

    private fun p(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun inspectSec(c: Context) = p(c).getInt("sec_inspect", 8)
    fun setInspectSec(c: Context, v: Int) = p(c).edit().putInt("sec_inspect", v).apply()

    fun enrollSec(c: Context) = p(c).getInt("sec_enroll", 20)
    fun setEnrollSec(c: Context, v: Int) = p(c).edit().putInt("sec_enroll", v).apply()

    fun autoTrack(c: Context) = p(c).getBoolean("auto_track", false)
    fun setAutoTrack(c: Context, v: Boolean) = p(c).edit().putBoolean("auto_track", v).apply()

    fun roiSize(c: Context) = p(c).getFloat("roi_size_v23", 0.65f).coerceIn(0.10f, 0.90f)
    fun setRoiSize(c: Context, v: Float) = p(c).edit().putFloat("roi_size_v23", v.coerceIn(0.10f, 0.90f)).apply()

    fun captureQuality(c: Context) = CaptureQuality.of(p(c).getString("capture_quality", null))
    fun setCaptureQuality(c: Context, v: CaptureQuality) = p(c).edit().putString("capture_quality", v.key).apply()

    fun lighting(c: Context) = InspectionLighting.of(p(c).getString("inspection_lighting", null))
    fun setLighting(c: Context, v: InspectionLighting) = p(c).edit().putString("inspection_lighting", v.key).apply()

    fun activeTypes(c: Context): Set<DefectType> {
        val keys = p(c).getStringSet("active_types_v1", null) ?: setOf(DefectType.DIG.key)
        return DefectType.values().filter { it.key in keys }.toSet().ifEmpty { setOf(DefectType.DIG) }
    }
    fun setActiveTypes(c: Context, types: Set<DefectType>) =
        p(c).edit().putStringSet("active_types_v1", types.map { it.key }.toSet()).apply()

    fun modelProfile(c: Context, type: DefectType, lighting: InspectionLighting = InspectionLighting.DARK_FIELD): String? =
        p(c).getString("profile_${lighting.storageKey(type)}", null)
    fun setModelProfile(c: Context, type: DefectType, profile: String?, lighting: InspectionLighting = InspectionLighting.DARK_FIELD) =
        p(c).edit().apply {
            if (profile == null) remove("profile_${lighting.storageKey(type)}") else putString("profile_${lighting.storageKey(type)}", profile)
        }.apply()

    /** 어느 면을 봤는지. 판정에는 쓰지 않고 CSV 에만 남긴다 — 아직 면별 기준이 없다. */
    fun face(c: Context) = Face.of(p(c).getString("face", null))
    fun setFace(c: Context, v: Face) = p(c).edit().putString("face", v.key).apply()

    fun lastInspection(c: Context): String? = p(c).getString("last_inspection_uri", null)
    fun setLastInspection(c: Context, uri: String) = p(c).edit().putString("last_inspection_uri", uri).apply()
}
