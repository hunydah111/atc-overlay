package com.neulbom.atcoverlay

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * 다른 앱(예: 아이파킹)에서 입력칸에 포커스가 가거나 글자가 바뀌면
 * OverlayService 에 알려 복약창을 잠시 숨긴다.
 */
class FieldWatchService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: ""
        // 자기 앱 이벤트는 무시
        if (pkg == packageName) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
                // 글자 입력 중 → 숨김 + 타이머 리셋
                OverlayService.instance?.onInputActivity()
            }
            AccessibilityEvent.TYPE_VIEW_FOCUSED,
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                val editable = try { event.source?.isEditable == true } catch (_: Exception) { false }
                if (editable) {
                    OverlayService.instance?.onInputActivity()
                }
            }
        }
    }

    override fun onInterrupt() {}
}
