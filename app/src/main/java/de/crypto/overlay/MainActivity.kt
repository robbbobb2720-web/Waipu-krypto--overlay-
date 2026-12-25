package de.crypto.overlay
import android.app.*
import android.os.*
import android.content.*
import android.net.Uri
import android.provider.Settings
import android.widget.*

class MainActivity: Activity() {
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  val prefs=getSharedPreferences("family",MODE_PRIVATE)
  val l=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(35,35,35,35) }
  val t=TextView(this).apply { text="Crypto TV Overlay\nKryptokurse oben, Familiennotizen unten"; textSize=20f }
  l.addView(t)
  l.addView(Button(this).apply { text="Overlay-Berechtigung öffnen"; setOnClickListener { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName"))) } })
  l.addView(Button(this).apply { text="Kursanzeige starten"; setOnClickListener {
   if (!Settings.canDrawOverlays(this@MainActivity)) Toast.makeText(this@MainActivity,"Zuerst Berechtigung erteilen",Toast.LENGTH_LONG).show()
   else startService(Intent(this@MainActivity,OverlayService::class.java))
  } })
  l.addView(Button(this).apply { text="Anzeige stoppen"; setOnClickListener { stopService(Intent(this@MainActivity,OverlayService::class.java)) } })
  l.addView(TextView(this).apply { text="TV-Zugangscode für Familiennotizen"; textSize=18f; setPadding(0,20,0,8) })
  l.addView(Button(this).apply {
   text="TV-Code eingeben / ändern"
   isFocusable=true
   setOnClickListener {
    val input=EditText(this@MainActivity).apply {
     hint="TV-Code"
     setSingleLine(true)
     inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
     setText(prefs.getString("tv_code","").orEmpty())
     selectAll()
     isFocusableInTouchMode=true
    }
    val dialog=AlertDialog.Builder(this@MainActivity)
     .setTitle("TV-Zugangscode")
     .setMessage("Code mit der Fernbedienung eingeben")
     .setView(input)
     .setNegativeButton("Abbrechen",null)
     .setPositiveButton("Speichern"){_,_->
      val code=input.text.toString().trim()
      if(code.isBlank()) Toast.makeText(this@MainActivity,"Bitte TV-Code eingeben",Toast.LENGTH_SHORT).show()
      else {
       prefs.edit().putString("tv_code",code).apply()
       Toast.makeText(this@MainActivity,"TV-Code gespeichert",Toast.LENGTH_SHORT).show()
       if(Settings.canDrawOverlays(this@MainActivity))startService(Intent(this@MainActivity,OverlayService::class.java))
      }
     }.create()
    dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
    dialog.setOnShowListener {
     input.requestFocus()
     input.post {
      (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
       .showSoftInput(input,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
     }
    }
    dialog.show()
    input.requestFocus()
    dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
   }
  })
  val syncStatus=TextView(this).apply { text="Cloud-Verbindung noch nicht getestet"; textSize=15f; setPadding(0,12,0,12) }
  l.addView(Button(this).apply {
   text="Familiennotiz jetzt synchronisieren"
   setOnClickListener {
    val code=prefs.getString("tv_code","").orEmpty().trim()
    if(code.isBlank()){syncStatus.text="TV-Code fehlt. Bitte zuerst eingeben.";return@setOnClickListener}
    syncStatus.text="Verbindung wird geprüft ..."
    Thread {
     val result=try {
      val url=java.net.URL("https://zkjgrspqdrcbxtkoidmd.supabase.co/functions/v1/waipu-family?action=read&code="+java.net.URLEncoder.encode(code,"UTF-8"))
      val conn=url.openConnection() as java.net.HttpURLConnection
      conn.connectTimeout=10000;conn.readTimeout=10000
      try {
       val status=conn.responseCode
       if(status!=200) "Cloud-Fehler HTTP $status. TV-Code prüfen."
       else {
        val json=org.json.JSONObject(conn.inputStream.bufferedReader().use{it.readText()})
        val msg=json.optString("message","").trim().take(12000)
        if(msg.isBlank()) "Cloud verbunden, aber keine Nachricht gespeichert."
        else {
         prefs.edit().putString("note",msg).apply()
         sendBroadcast(Intent(OverlayService.ACTION_NOTE_REFRESH).setPackage(packageName))
         "Verbunden! Nachricht geladen: $msg"
        }
       }
      }finally{conn.disconnect()}
     }catch(e:Exception){"Verbindungsfehler: "+(e.localizedMessage?:e.javaClass.simpleName)}
     runOnUiThread { syncStatus.text=result }
    }.start()
   }
  })
  l.addView(syncStatus)
  val tickerSwitch=Switch(this).apply {
   text="Familiennotizen unten anzeigen"
   textSize=17f
   isChecked=prefs.getBoolean("ticker_enabled",true)
   setPadding(0,22,0,10)
   setOnCheckedChangeListener { _,enabled ->
    prefs.edit().putBoolean("ticker_enabled",enabled).apply()
    sendBroadcast(Intent(OverlayService.ACTION_TICKER_VISIBILITY).setPackage(packageName))
   }
  }
  l.addView(tickerSwitch)
  l.addView(TextView(this).apply { text="Handy-Steuerung im selben WLAN: http://TV-IP:8765"; textSize=14f })
  setContentView(ScrollView(this).apply { addView(l) })
 }
}
