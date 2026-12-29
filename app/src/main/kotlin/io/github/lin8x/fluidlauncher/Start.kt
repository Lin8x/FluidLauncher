package io.github.lin8x.fluidlauncher

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.view.accessibility.AccessibilityEvent

// Placeholders until each part is ported from the approved mockup.
class FluidApp : Application()
class MainActivity : Activity()
class LockActivity : Activity()
class BadgeService : NotificationListenerService()
class ScreenLockService : AccessibilityService() {
    override fun onAccessibilityEvent(e: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
}
class InstallReceiver : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = Unit }
