package com.prismtest.scope

import android.Manifest
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraTypeOverlayTest {
    private val instrumentation get()=InstrumentationRegistry.getInstrumentation()
    private fun nodes(root: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> =
        if(root==null)emptyList() else listOf(root)+(0 until root.childCount).flatMap { nodes(root.getChild(it)) }
    private fun await(description: String,condition: (List<AccessibilityNodeInfo>)->Boolean) {
        val until=SystemClock.elapsedRealtime()+60_000;var last=emptyList<AccessibilityNodeInfo>()
        while(SystemClock.elapsedRealtime()<until) {
            last=nodes(instrumentation.uiAutomation.rootInActiveWindow)
            if(condition(last))return
            SystemClock.sleep(200)
        }
        error("Timed out: $description; UI=${last.mapNotNull { it.text?.toString() }}")
    }
    private fun toggle(label: String)=await("toggle type $label") { list ->
        var target=list.firstOrNull { it.text?.toString()==label }
        while(target!=null && !target.isClickable)target=target.parent
        if(target?.isVisibleToUser==true && target.isEnabled)target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        else {
            list.firstOrNull {it.isScrollable && it.className?.toString()=="android.widget.ScrollView"}
                ?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            false
        }
    }
    private fun summary(types: Set<DefectType>)=await("live candidates only for selected types $types") { list ->
        val text=list.firstOrNull {it.text?.startsWith("유형별 후보 · ")==true}?.text?.toString().orEmpty()
        DefectType.entries.all { (it.label in text)==(it in types) }
    }
    @Test fun realtimeOverlayFollowsTypeSelectionAndDoesNotKeepDigCirclesWhenDigIsOff() {
        val context=instrumentation.targetContext
        val previousTypes=Prefs.activeTypes(context);val previousLighting=Prefs.lighting(context);val previousQuality=Prefs.captureQuality(context)
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName,Manifest.permission.CAMERA)
        Prefs.setLighting(context,InspectionLighting.DARK_FIELD);Prefs.setCaptureQuality(context,CaptureQuality.FHD)
        Prefs.setActiveTypes(context,setOf(DefectType.SCRATCH,DefectType.HAZE))
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                summary(setOf(DefectType.SCRATCH,DefectType.HAZE))
                toggle("안개불량");summary(setOf(DefectType.SCRATCH))
                toggle("디그");summary(setOf(DefectType.SCRATCH,DefectType.DIG))
                toggle("스크래치");summary(setOf(DefectType.DIG))
                assertEquals(setOf(DefectType.DIG),Prefs.activeTypes(context))
            }
        } finally {
            Prefs.setActiveTypes(context,previousTypes);Prefs.setLighting(context,previousLighting);Prefs.setCaptureQuality(context,previousQuality)
        }
    }
}
