package com.prismtest.scope

import android.Manifest
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Run with the emulated (movable, AF-failing) camera, not the fixed virtual scene.
 * CaptureResult acknowledgement exercises manual control; it cannot measure optical sharpness. */
@RunWith(AndroidJUnit4::class)
class CameraSurfaceFocusTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun nodes(root: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> =
        if (root == null) emptyList() else listOf(root) + (0 until root.childCount).flatMap { nodes(root.getChild(it)) }
    private fun await(description: String, condition: (List<AccessibilityNodeInfo>) -> Boolean): List<AccessibilityNodeInfo> {
        val deadline = SystemClock.elapsedRealtime()+60_000
        var last = emptyList<AccessibilityNodeInfo>()
        while (SystemClock.elapsedRealtime() < deadline) {
            last = nodes(instrumentation.uiAutomation.rootInActiveWindow)
            if (condition(last)) return last
            SystemClock.sleep(200)
        }
        error("Timed out: $description; UI=${last.mapNotNull { it.text?.toString() }}")
    }
    private fun click(text: String) = await("click $text") { list ->
        var node = list.firstOrNull { it.text?.toString() == text }
        while (node != null && !node.isClickable) node = node.parent
        node?.let { it.isEnabled && it.isVisibleToUser && it.performAction(AccessibilityNodeInfo.ACTION_CLICK) } == true
    }
    private fun has(list: List<AccessibilityNodeInfo>, text: String) = list.any { it.text?.toString() == text }
    private fun confirmed() = await("actual manual distance with AE/WB held") {
        has(it,"수동 초점 적용됨") && has(it,"촬영 조건 고정됨")
    }
    private fun selectDistance(fraction: Float) {
        await("manual focus slider with a movable lens") { list ->
            val node = list.firstOrNull { it.contentDescription?.toString() == "수동 초점 거리" && it.rangeInfo != null }
            if (node == null) false else {
                val range = node.rangeInfo!!
                assertTrue("This test requires a manual-focus camera",range.max > 0f)
                node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id,
                    Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,
                        range.min + fraction*(range.max-range.min)) })
            }
        }
        await("requested lens distance acknowledged") { has(it,"수동 초점 적용 확인됨") }
    }
    private fun withCamera(block: () -> Unit) {
        val context = instrumentation.targetContext
        val oldQuality = Prefs.captureQuality(context); val oldLighting = Prefs.lighting(context)
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName,Manifest.permission.CAMERA)
        Prefs.setCaptureQuality(context,CaptureQuality.FHD)
        Prefs.setLighting(context,InspectionLighting.DARK_FIELD)
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                await("first camera frame") { list -> list.any { node ->
                    Regex("수신 [1-9]\\d*×[1-9]\\d* · 저장 [1-9]\\d*×[1-9]\\d*").matches(node.text?.toString().orEmpty())
                } }
                block()
            }
        } finally { Prefs.setCaptureQuality(context,oldQuality); Prefs.setLighting(context,oldLighting) }
    }
    @Test fun manualSurfaceFocusStartsBeforeAfLockAndPersistsUntilUnlockAndQualityRebind() = withCamera {
        click("수동 초점")
        selectDistance(.60f)
        click("가까운 쪽 +")
        await("fine movement acknowledged") { has(it,"수동 초점 적용 확인됨") }
        click("적용하고 닫기")
        confirmed()
        SystemClock.sleep(6_500)
        confirmed()
        click("자동")
        await("manual lock released") { has(it,"현재 초점 고정") && !has(it,"촬영 조건 고정됨") }
        click("수동 초점")
        selectDistance(.40f)
        click("적용하고 닫기")
        confirmed()
        click("4K")
        await("quality rebind invalidates old focus") { has(it,"현재 초점 고정") && !has(it,"수동 초점 적용됨") }
        click("수동 초점")
        selectDistance(.55f)
        click("적용하고 닫기")
        confirmed()
        Log.i("PrismFocus", "Manual UI test: AF-independent lens requests, fine movement, >5s hold, unlock and quality rebind passed")
    }
    @Test fun failedAutofocusCanRecoverThroughManualSurfaceFocus() = withCamera {
        click("초점 다시 맞춤")
        await("emulated AF honestly reports failure") { list -> list.any {
            it.text?.toString()?.startsWith("초점이 잡히지 않았습니다") == true
        } }
        click("수동 초점")
        selectDistance(.65f)
        click("적용하고 닫기")
        confirmed()
        await("surface protocol switch") { list ->
            var node = list.firstOrNull { it.text?.toString() == "표면광 스크래치" }
            while (node != null && !node.isClickable) node = node.parent
            if (node?.isVisibleToUser == true && node.isEnabled) node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            else {
                list.firstOrNull { it.isScrollable && it.className?.toString() == "android.widget.ScrollView" }
                    ?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                false
            }
        }
        await("live full-resolution surface feature") { list -> list.any {
            it.text?.toString()?.startsWith("표면 선형 특징 ") == true
        } }
        assertEquals(InspectionLighting.SURFACE_SCRATCH, Prefs.lighting(instrumentation.targetContext))
        Log.i("PrismFocus", "Manual UI test: actual AF failure -> AF off with requested distance acknowledged")
    }
}
