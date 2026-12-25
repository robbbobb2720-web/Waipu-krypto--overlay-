package de.crypto.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

class BootReceiver : BroadcastReceiver() {
 override fun onReceive(context: Context, intent: Intent) {
  if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
  if (!Settings.canDrawOverlays(context)) return
  try {
   context.startService(Intent(context, OverlayService::class.java))
  } catch (_: Exception) {
   // Some Android TV versions restrict background service launches.
  }
 }
}
