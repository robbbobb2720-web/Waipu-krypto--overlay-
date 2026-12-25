package de.crypto.overlay
import android.app.*
import android.os.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import org.json.JSONObject
import java.net.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.concurrent.thread

class OverlayService: Service() {
 private val handler=Handler(Looper.getMainLooper())
 private lateinit var wm:WindowManager
 private lateinit var panel:LinearLayout
 private lateinit var clock:TextView
 private lateinit var weather:TextView
 private lateinit var prices:LinearLayout
 @Volatile private var running=true
 @Volatile private var coins=listOf("bitcoin","ripple","ethereum")
 private var server:ServerSocket?=null
 private val symbols=mapOf("bitcoin" to "₿","ripple" to "✕","ethereum" to "◆","solana" to "◎","chainlink" to "⬡","dogecoin" to "Ð","cardano" to "₳","litecoin" to "Ł","avalanche-2" to "▲")
 private val clockTick=object:Runnable { override fun run() { if(!running)return; clock.text=SimpleDateFormat("HH:mm",Locale.GERMANY).apply {timeZone=TimeZone.getTimeZone("Europe/Berlin")}.format(Date());handler.postDelayed(this,15000) } }
 override fun onBind(intent:android.content.Intent?)=null
 private fun text(value:String,size:Float):TextView=TextView(this).apply {text=value;textSize=size;setTextColor(Color.WHITE);gravity=Gravity.CENTER_VERTICAL;setPadding(7,4,7,4)}
 override fun onCreate() {super.onCreate()
 wm=getSystemService(WINDOW_SERVICE) as WindowManager
 panel=LinearLayout(this).apply {orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(12,5,12,5);background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0x550D1C30,0x3307101C)).apply {cornerRadius=26f;setStroke(1,0x66FFFFFF)}}
 prices=LinearLayout(this).apply {orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
 clock=text("--:--",13f)
 weather=text("Waldbronn …",12f)
 panel.addView(prices);panel.addView(text("│",12f));panel.addView(clock);panel.addView(weather)
 val p=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,PixelFormat.TRANSLUCENT).apply {gravity=Gravity.TOP or Gravity.LEFT;x=12;y=12}
 try {wm.addView(panel,p)} catch(e:Exception){stopSelf();return}
 handler.post(clockTick)
 thread {while(running) {try {
 val ids=coins.joinToString(",")
 val url="https://api.coingecko.com/api/v3/simple/price?ids=$ids&vs_currencies=eur"
 val json=JSONObject(readUrl(url))
 val selected=coins
 handler.post {if(running){prices.removeAllViews();selected.forEach {c->
 val price=json.optJSONObject(c)?.optDouble("eur",Double.NaN) ?: Double.NaN
 val label=if(price.isNaN()) "–" else if(price>=1000) String.format(Locale.GERMANY,"%,.0f",price) else if(price>=1) String.format(Locale.GERMANY,"%.2f",price) else String.format(Locale.GERMANY,"%.4f",price)
 prices.addView(text("${symbols[c] ?: "●"}  ${label} €",13f))
 }}}
 }catch(_:Exception){handler.post {if(running && prices.childCount==0)prices.addView(text("Kurse nicht verfügbar",12f))}}
 try {val w=JSONObject(readUrl("https://api.open-meteo.com/v1/forecast?latitude=48.93&longitude=8.47&current=temperature_2m,weather_code&timezone=Europe%2FBerlin")).getJSONObject("current")
 val temp=w.optDouble("temperature_2m",Double.NaN);val code=w.optInt("weather_code")
 val ico=when(code){0->"☀";1,2->"⛅";3->"☁";45,48->"🌫";in 51..67->"🌧";in 71..77->"❄";else->"☁"}
 handler.post {if(running)weather.text=if(temp.isNaN())"Waldbronn –" else " $ico ${String.format(Locale.GERMANY,"%.0f",temp)}° Waldbronn"}
 }catch(_:Exception){handler.post {if(running)weather.text=" Waldbronn –"}}
 try {Thread.sleep(60000)}catch(_:InterruptedException){}
 }}
 thread {try {server=ServerSocket(8765);while(running){val s=server!!.accept();thread {handle(s)}}}catch(_:Exception){}}
 }
 private fun readUrl(u:String):String {val c=URL(u).openConnection() as HttpURLConnection;c.connectTimeout=10000;c.readTimeout=10000;return try {c.inputStream.bufferedReader().use {it.readText()}}finally{c.disconnect()}}
 private fun handle(s:Socket) {try {s.use {socket->
 socket.soTimeout=5000;val reader=socket.getInputStream().bufferedReader();val first=reader.readLine()?:return
 while(true){val line=reader.readLine()?:return;if(line.isEmpty())break}
 val path=first.split(" ").getOrNull(1)?:"/"
 if(path.startsWith("/set?")){val raw=URLDecoder.decode(path.substringAfter("coins=","").substringBefore("&"),"UTF-8")
 val allowed=symbols.keys;val selected=raw.split(",").filter{it in allowed}.distinct().take(4);if(selected.isNotEmpty())coins=selected}
 val body="<html><meta name='viewport' content='width=device-width,initial-scale=1'><body style='font-family:sans-serif;background:#101927;color:white;padding:25px'><h2>Crypto Glass TV</h2><p>Uhrzeit: Europe/Berlin · Wetter: 76337 Waldbronn</p><form action='/set'><input name='coins' value='${coins.joinToString(",")}' style='padding:12px;width:95%'><p>bitcoin, ripple, ethereum, solana, chainlink, dogecoin, cardano, litecoin, avalanche-2 (max. 4)</p><button style='padding:12px'>Speichern</button></form></body></html>"
 val bytes=body.toByteArray(Charsets.UTF_8);val out=socket.getOutputStream()
 out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray());out.write(bytes);out.flush()
 }}catch(_:Exception){}}
 override fun onDestroy(){running=false;handler.removeCallbacks(clockTick);try{server?.close()}catch(_:Exception){};try{wm.removeView(panel)}catch(_:Exception){};super.onDestroy()}
}