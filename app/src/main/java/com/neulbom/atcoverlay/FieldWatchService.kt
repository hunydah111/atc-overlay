package com.neulbom.atcoverlay

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * 다른 앱(예: 아이파킹)에서 뭔가를 누르거나 입력/스크롤하면
 * OverlayService 에 알려 복약창을 잠시 숨긴다. (2초간 아무 동작 없으면 다시 뜸)
 */
class FieldWatchService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: ""
        // 자기 앱(복약창) 이벤트는 무시
        if (pkg == packageName) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED,
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED,
            AccessibilityEvent.TYPE_VIEW_FOCUSED -> {
                // 다른 앱에서 뭔가 상호작용 중 → 숨김 + 타이머 리셋
                OverlayService.instance?.onInputActivity()
            }
        }
    }

    override fun onInterrupt() {}
}
