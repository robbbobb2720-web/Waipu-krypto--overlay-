package de.crypto.overlay
import android.app.*
import android.os.*
import android.content.*
import android.net.Uri
import android.provider.Settings
import android.widget.*
class MainActivity: Activity() {
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState)
 val l=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(35,35,35,35) }
 val t=TextView(this).apply { text="Crypto TV Overlay\n1. Overlay-Berechtigung erlauben\n2. Anzeige starten\n3. Handy im selben WLAN: TV-IP:8765"; textSize=20f }
 l.addView(t)
 l.addView(Button(this).apply { text="Overlay-Berechtigung öffnen"; setOnClickListener { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName"))) } })
 l.addView(Button(this).apply { text="Kursanzeige starten"; setOnClickListener {
 if (!Settings.canDrawOverlays(this@MainActivity)) Toast.makeText(this@MainActivity,"Zuerst Berechtigung erteilen",Toast.LENGTH_LONG).show()
 else startService(Intent(this@MainActivity,OverlayService::class.java))
 } })
 l.addView(Button(this).apply { text="Anzeige stoppen"; setOnClickListener { stopService(Intent(this@MainActivity,OverlayService::class.java)) } })
 setContentView(l)
 }
}