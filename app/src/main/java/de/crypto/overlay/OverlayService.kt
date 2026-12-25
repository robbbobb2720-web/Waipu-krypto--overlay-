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
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener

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
 private val wsClient=OkHttpClient()
 private var ws:WebSocket?=null
 private val latest=java.util.concurrent.ConcurrentHashMap<String,Double>()
 @Volatile private var lastTick=0L
 private lateinit var status:TextView
 private lateinit var gold:TextView
 private val pairs=mapOf("bitcoin" to "BTC-EUR","ripple" to "XRP-EUR","ethereum" to "ETH-EUR","solana" to "SOL-EUR","chainlink" to "LINK-EUR","dogecoin" to "DOGE-EUR","cardano" to "ADA-EUR","litecoin" to "LTC-EUR","avalanche-2" to "AVAX-EUR")
 private fun refreshPrices() { if(!running)return
 prices.removeAllViews()
 coins.forEach { c-> val price=latest[c] ?: Double.NaN
 val label=if(price.isNaN()) "–" else if(price>=1000) String.format(Locale.GERMANY,"%,.2f",price) else if(price>=1) String.format(Locale.GERMANY,"%.3f",price) else String.format(Locale.GERMANY,"%.5f",price)
 prices.addView(text("${symbols[c] ?: "●"} ${label} €",13f)) }
 val age=System.currentTimeMillis()-lastTick
 status.text=if(lastTick==0L)" · Verbinde…" else if(age>15000)" · Kurs veraltet" else " · Live"
 }
 private fun connectLive() {
 val request=Request.Builder().url("wss://ws-feed.exchange.coinbase.com").build()
 ws=wsClient.newWebSocket(request,object:WebSocketListener(){
 override fun onOpen(webSocket:WebSocket,response:okhttp3.Response) {
 val products=org.json.JSONArray();pairs.values.forEach {products.put(it)}
 webSocket.send(JSONObject().put("type","subscribe").put("product_ids",products).put("channels",org.json.JSONArray().put("ticker")).toString())
 }
 override fun onMessage(webSocket:WebSocket,text:String) {try {
 val j=JSONObject(text);if(j.optString("type")!="ticker")return
 val id=pairs.entries.firstOrNull{it.value==j.optString("product_id")}?.key?:return
 val price=j.optString("price").toDoubleOrNull()?:return
 latest[id]=price;lastTick=System.currentTimeMillis()
 handler.post{refreshPrices()}
 }catch(_:Exception){}}
 override fun onFailure(webSocket:WebSocket,t:Throwable,response:okhttp3.Response?) {if(running)handler.postDelayed({if(running)connectLive()},5000)}
 override fun onClosed(webSocket:WebSocket,code:Int,reason:String){if(running)handler.postDelayed({if(running)connectLive()},5000)}
 })
 }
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
 gold=text("Au 585 – €/g",12f)
 status=text(" · Verbinde…",10f)
 panel.addView(prices);panel.addView(gold);panel.addView(status);panel.addView(text("│",12f));panel.addView(clock);panel.addView(weather)
 val p=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,PixelFormat.TRANSLUCENT).apply {gravity=Gravity.TOP or Gravity.LEFT;x=12;y=12}
 try {wm.addView(panel,p)} catch(e:Exception){stopSelf();return}
 handler.post(clockTick)
 connectLive()
 handler.post(object:Runnable {override fun run(){if(running){refreshPrices();handler.postDelayed(this,1000)}}})
 thread {while(running) {try {
 val ids=coins.joinToString(",")
 val url="https://api.coingecko.com/api/v3/simple/price?ids=$ids&vs_currencies=eur"
 val json=JSONObject(readUrl(url))
 val selected=coins
 selected.forEach {c->val v=json.optJSONObject(c)?.optDouble("eur",Double.NaN) ?: Double.NaN;if(!v.isNaN() && !latest.containsKey(c))latest[c]=v}
 handler.post {if(running)refreshPrices()}
 }catch(_:Exception){handler.post {if(running && prices.childCount==0)prices.addView(text("Kurse nicht verfügbar",12f))}}
 try {
 val metal=JSONObject(readUrl("https://api.gold-api.com/price/XAU"))
 val usdOunce=metal.optDouble("price",Double.NaN)
 val fx=JSONObject(readUrl("https://api.frankfurter.dev/v1/latest?base=USD&symbols=EUR")).getJSONObject("rates").optDouble("EUR",Double.NaN)
 if(!usdOunce.isNaN() && !fx.isNaN() && usdOunce>0 && fx>0) {
 val gram585=usdOunce*fx/31.1034768*0.585
 handler.post {if(running)gold.text=" Au 585 ${String.format(Locale.GERMANY,"%.2f",gram585)} €/g"}
 } else handler.post {if(running)gold.text=" Au 585 – €/g"}
 }catch(_:Exception){handler.post{if(running)gold.text=" Au 585 – €/g"}}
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
 val allowed=symbols.keys;val selected=raw.split(",").filter{it in allowed}.distinct().take(4);if(selected.isNotEmpty()){coins=selected;handler.post{refreshPrices()}}}
 val body="<html><meta name='viewport' content='width=device-width,initial-scale=1'><body style='font-family:sans-serif;background:#101927;color:white;padding:25px'><h2>Crypto Glass TV</h2><p>Uhrzeit: Europe/Berlin · Wetter: 76337 Waldbronn</p><form action='/set'><input name='coins' value='${coins.joinToString(",")}' style='padding:12px;width:95%'><p>bitcoin, ripple, ethereum, solana, chainlink, dogecoin, cardano, litecoin, avalanche-2 (max. 4)</p><button style='padding:12px'>Speichern</button></form></body></html>"
 val bytes=body.toByteArray(Charsets.UTF_8);val out=socket.getOutputStream()
 out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray());out.write(bytes);out.flush()
 }}catch(_:Exception){}}
 override fun onDestroy(){running=false;try{ws?.close(1000,"stop");wsClient.dispatcher.executorService.shutdown()}catch(_:Exception){};handler.removeCallbacks(clockTick);try{server?.close()}catch(_:Exception){};try{wm.removeView(panel)}catch(_:Exception){};super.onDestroy()}
}