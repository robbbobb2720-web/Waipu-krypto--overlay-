package de.crypto.overlay
import android.app.*
import android.os.*
import android.graphics.Color
import android.graphics.BitmapFactory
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
 companion object { const val ACTION_TICKER_VISIBILITY="de.crypto.overlay.TICKER_VISIBILITY"; const val ACTION_NOTE_REFRESH="de.crypto.overlay.NOTE_REFRESH" }
 private var tickerReceiver:android.content.BroadcastReceiver?=null
 private fun updateTickerVisibility(){if(::noteBar.isInitialized)noteBar.visibility=if(overlayVisible && getSharedPreferences("family",MODE_PRIVATE).getBoolean("ticker_enabled",true))View.VISIBLE else View.GONE}
 private val handler=Handler(Looper.getMainLooper())
 private lateinit var wm:WindowManager
 private lateinit var panel:LinearLayout
 private lateinit var clock:TextView
 private lateinit var noteBar:TextView
 private lateinit var noteParams:WindowManager.LayoutParams
 @Volatile private var familyNote="Familiennotizen hier eintragen"
 private fun updateNote(){if(!::noteBar.isInitialized)return;noteBar.text="   ✦  "+familyNote+"     ✦  ";noteBar.post{noteBar.translationX=resources.displayMetrics.widthPixels.toFloat();noteBar.animate().cancel();scrollNote()}}
 private fun scrollNote(){if(!running||!::noteBar.isInitialized)return;val screen=resources.displayMetrics.widthPixels.toFloat();val distance=screen+noteBar.paint.measureText(noteBar.text.toString());noteBar.animate().translationX(-distance).setDuration(((distance/65f)*1000).toLong().coerceAtLeast(6000)).setInterpolator(android.view.animation.LinearInterpolator()).withEndAction{if(running){noteBar.translationX=screen;scrollNote()}}.start()}

 private lateinit var weather:TextView
 private lateinit var prices:LinearLayout
 private var barWidth=0
 private val logos=java.util.concurrent.ConcurrentHashMap<String,android.graphics.Bitmap>()
 private val coinTickers=mapOf("bitcoin" to "btc","ripple" to "xrp","ethereum" to "eth","solana" to "sol","chainlink" to "link","dogecoin" to "doge","cardano" to "ada","litecoin" to "ltc","avalanche-2" to "avax")
 private fun loadLogos(){thread {
  coinTickers.forEach{(id,ticker)->try{
   val conn=URL("https://raw.githubusercontent.com/spothq/cryptocurrency-icons/master/128/color/$ticker.png").openConnection()
   conn.connectTimeout=6000;conn.readTimeout=6000
   val bmp=conn.getInputStream().use{BitmapFactory.decodeStream(it)}
   if(bmp!=null){logos[id]=bmp;handler.post{if(running)refreshPrices()}}
  }catch(_:Exception){}}
 }}

 @Volatile private var running=true
 @Volatile private var coins=listOf("bitcoin","ripple","ethereum")
 private var server:ServerSocket?=null
 @Volatile private var overlayVisible=true
 private val wsClient=OkHttpClient()
 private var ws:WebSocket?=null
 private val latest=java.util.concurrent.ConcurrentHashMap<String,Double>()
 @Volatile private var lastTick=0L
 @Volatile private var lastHeartbeat=0L
 private val lastCoinTick=java.util.concurrent.ConcurrentHashMap<String,Long>()
 private lateinit var status:TextView
 private lateinit var gold:TextView
 private val pairs=mapOf("bitcoin" to "BTC-EUR","ripple" to "XRP-EUR","ethereum" to "ETH-EUR","solana" to "SOL-EUR","chainlink" to "LINK-EUR","dogecoin" to "DOGE-EUR","cardano" to "ADA-EUR","litecoin" to "LTC-EUR","avalanche-2" to "AVAX-EUR")
 private fun refreshPrices() { if(!running)return
 prices.removeAllViews()
 coins.forEach { c-> val price=latest[c] ?: Double.NaN
 val label=if(price.isNaN()) "–" else if(price>=1000) String.format(Locale.GERMANY,"%,.2f",price) else if(price>=1) String.format(Locale.GERMANY,"%.3f",price) else String.format(Locale.GERMANY,"%.5f",price)
 val cell=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER}
 val bmp=logos[c]
 if(bmp!=null)cell.addView(ImageView(this).apply{setImageBitmap(bmp);scaleType=ImageView.ScaleType.FIT_CENTER},LinearLayout.LayoutParams((17*resources.displayMetrics.density).toInt(),(17*resources.displayMetrics.density).toInt()))
 else cell.addView(text(symbols[c] ?: "●",13f).apply{setTextColor(when(c){"bitcoin"->0xFFF7931A.toInt();"ethereum"->0xFF8C8CFF.toInt();"solana"->0xFF8B5CF6.toInt();else->0xFF64E0C0.toInt()})})
 cell.addView(text(" ${label} €",11f).apply{maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END})
 prices.addView(cell,LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.MATCH_PARENT,1f)) }
 val age=System.currentTimeMillis()-lastTick
 status.text=if(lastTick==0L)"…" else if(age>20000)"● Verzögert" else "● Live"
 }
 private fun connectLive() {
 val request=Request.Builder().url("wss://ws-feed.exchange.coinbase.com").build()
 ws=wsClient.newWebSocket(request,object:WebSocketListener(){
 override fun onOpen(webSocket:WebSocket,response:okhttp3.Response) {
 val products=org.json.JSONArray();pairs.values.forEach {products.put(it)}
 webSocket.send(JSONObject().put("type","subscribe").put("product_ids",products).put("channels",org.json.JSONArray().put("ticker").put("heartbeat")).toString())
 }
 override fun onMessage(webSocket:WebSocket,text:String) {try {
 val j=JSONObject(text);if(j.optString("type")=="heartbeat"){lastHeartbeat=System.currentTimeMillis();return};if(j.optString("type")!="ticker")return
 val id=pairs.entries.firstOrNull{it.value==j.optString("product_id")}?.key?:return
 val price=j.optString("price").toDoubleOrNull()?:return
 latest[id]=price;lastTick=System.currentTimeMillis();lastCoinTick[id]=lastTick
 handler.post{refreshPrices()}
 }catch(_:Exception){}}
 override fun onFailure(webSocket:WebSocket,t:Throwable,response:okhttp3.Response?) {if(running)handler.postDelayed({if(running)connectLive()},5000)}
 override fun onClosed(webSocket:WebSocket,code:Int,reason:String){if(running)handler.postDelayed({if(running)connectLive()},5000)}
 })
 }
 private val symbols=mapOf("bitcoin" to "₿","ripple" to "✕","ethereum" to "◆","solana" to "◎","chainlink" to "⬡","dogecoin" to "Ð","cardano" to "₳","litecoin" to "Ł","avalanche-2" to "▲")
 private val clockTick=object:Runnable { override fun run() { if(!running)return; clock.text=SimpleDateFormat("HH:mm",Locale.GERMANY).apply {timeZone=TimeZone.getTimeZone("Europe/Berlin")}.format(Date());handler.postDelayed(this,15000) } }
 override fun onBind(intent:android.content.Intent?)=null
 private fun text(value:String,size:Float):TextView=TextView(this).apply {text=value;textSize=size;setTextColor(Color.WHITE);gravity=Gravity.CENTER;setSingleLine(true);setPadding(2,0,2,0)}
 override fun onCreate() {super.onCreate()
 val notificationManager=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
 if(Build.VERSION.SDK_INT>=26)notificationManager.createNotificationChannel(NotificationChannel("crypto_overlay","Krypto-Leiste",NotificationManager.IMPORTANCE_LOW))
 val pending=PendingIntent.getActivity(this,0,android.content.Intent(this,MainActivity::class.java),PendingIntent.FLAG_UPDATE_CURRENT or (if(Build.VERSION.SDK_INT>=23)PendingIntent.FLAG_IMMUTABLE else 0))
 val notification=Notification.Builder(this,if(Build.VERSION.SDK_INT>=26)"crypto_overlay" else "").setContentTitle("Crypto TV Overlay").setContentText("Krypto-Leiste läuft").setSmallIcon(android.R.drawable.ic_menu_info_details).setContentIntent(pending).build()
 startForeground(1001,notification)
 loadLogos()
 familyNote=getSharedPreferences("family",MODE_PRIVATE).getString("note","Familiennotizen hier eintragen") ?: ""
 wm=getSystemService(WINDOW_SERVICE) as WindowManager
 panel=LinearLayout(this).apply {orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(8,2,8,2);background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0xBB0D1C30.toInt(),0x9907101C.toInt())).apply {cornerRadius=18f;setStroke(1,0x88FFFFFF.toInt())}}
 prices=LinearLayout(this).apply {orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
 clock=text("--:--",12f)
 weather=text("Waldbronn …",11f)
 gold=text("585 – €/g",11f)
 status=text("…",10f)
 panel.addView(prices,LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.MATCH_PARENT,5f));panel.addView(gold,LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.MATCH_PARENT,1.7f));panel.addView(status,LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.MATCH_PARENT,1.2f));panel.addView(clock,LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.MATCH_PARENT,0.8f));panel.addView(weather,LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.MATCH_PARENT,1.5f))
 val p=WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,(32*resources.displayMetrics.density).toInt(),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,PixelFormat.TRANSLUCENT).apply {gravity=Gravity.TOP or Gravity.LEFT;x=0;y=0}
 try {wm.addView(panel,p)} catch(e:Exception){stopSelf();return}
 noteBar=text("",12f).apply{setTextColor(Color.WHITE);gravity=Gravity.CENTER_VERTICAL;setBackgroundColor(0xB5112238.toInt())}
 noteParams=WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,(25*resources.displayMetrics.density).toInt(),WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.BOTTOM or Gravity.LEFT;x=0;y=0}
 try{wm.addView(noteBar,noteParams);updateNote();updateTickerVisibility()}catch(_:Exception){}
 tickerReceiver=object:android.content.BroadcastReceiver(){override fun onReceive(context:android.content.Context,intent:android.content.Intent){if(intent.action==ACTION_NOTE_REFRESH){familyNote=getSharedPreferences("family",MODE_PRIVATE).getString("note","").orEmpty();updateNote()}else updateTickerVisibility()}}
 if(Build.VERSION.SDK_INT>=33)registerReceiver(tickerReceiver,android.content.IntentFilter().apply{addAction(ACTION_TICKER_VISIBILITY);addAction(ACTION_NOTE_REFRESH)},android.content.Context.RECEIVER_NOT_EXPORTED)
 else registerReceiver(tickerReceiver,android.content.IntentFilter().apply{addAction(ACTION_TICKER_VISIBILITY);addAction(ACTION_NOTE_REFRESH)})

 thread { while(running) { try {
 val tvCode=getSharedPreferences("family",MODE_PRIVATE).getString("tv_code","").orEmpty()
 if(tvCode.isBlank()){Thread.sleep(10000);continue}
 val remote=JSONObject(readUrl("https://zkjgrspqdrcbxtkoidmd.supabase.co/functions/v1/waipu-family?action=read&code="+java.net.URLEncoder.encode(tvCode,"UTF-8")))
 val msg=remote.optString("message","").trim().take(350)
 if(msg.isNotBlank() && msg!=familyNote){familyNote=msg;getSharedPreferences("family",MODE_PRIVATE).edit().putString("note",msg).apply();handler.post{if(running)updateNote()}}
 }catch(_:Exception){};try{Thread.sleep(10000)}catch(_:InterruptedException){} } }
 handler.post(clockTick)
 connectLive()
 handler.post(object:Runnable {override fun run(){if(running){refreshPrices();if(lastHeartbeat>0L && System.currentTimeMillis()-lastHeartbeat>20000L){lastHeartbeat=0L;try{ws?.cancel()}catch(_:Exception){};connectLive()};handler.postDelayed(this,1000)}}})
 thread {while(running) {try {
 val ids=coins.joinToString(",")
 val url="https://api.coingecko.com/api/v3/simple/price?ids=$ids&vs_currencies=eur"
 val json=JSONObject(readUrl(url))
 val selected=coins
 selected.forEach {c->val v=json.optJSONObject(c)?.optDouble("eur",Double.NaN) ?: Double.NaN;if(!v.isNaN() && (System.currentTimeMillis()-(lastCoinTick[c]?:0L)>30000L))latest[c]=v}
 handler.post {if(running)refreshPrices()}
 }catch(_:Exception){handler.post {if(running && prices.childCount==0)prices.addView(text("Kurse nicht verfügbar",12f))}}
 try {
 val metal=JSONObject(readUrl("https://api.gold-api.com/price/XAU"))
 val usdOunce=metal.optDouble("price",Double.NaN)
 val fx=JSONObject(readUrl("https://api.frankfurter.dev/v1/latest?base=USD&symbols=EUR")).getJSONObject("rates").optDouble("EUR",Double.NaN)
 if(!usdOunce.isNaN() && !fx.isNaN() && usdOunce>0 && fx>0) {
 val gram585=usdOunce*fx/31.1034768*0.585
 handler.post {if(running)gold.text="585 ${String.format(Locale.GERMANY,"%.2f",gram585)} €/g"}
 } else handler.post {if(running)gold.text=" Au 585 – €/g"}
 }catch(_:Exception){handler.post{if(running)gold.text=" Au 585 – €/g"}}
 try {val w=JSONObject(readUrl("https://api.open-meteo.com/v1/forecast?latitude=48.93&longitude=8.47&current=temperature_2m,weather_code&timezone=Europe%2FBerlin")).getJSONObject("current")
 val temp=w.optDouble("temperature_2m",Double.NaN);val code=w.optInt("weather_code")
 val ico=when(code){0->"☀";1,2->"⛅";3->"☁";45,48->"🌫";in 51..67->"🌧";in 71..77->"❄";else->"☁"}
 handler.post {if(running)weather.text=if(temp.isNaN())"Waldbronn –" else "$ico ${String.format(Locale.GERMANY,"%.0f",temp)}° Waldbronn"}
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
 if(path.startsWith("/toggle?")) { val show=path.substringAfter("show=").substringBefore("&")=="1";overlayVisible=show;handler.post {if(running)panel.visibility=if(show)View.VISIBLE else View.GONE;updateTickerVisibility()} }
 if(path.startsWith("/set?")){val raw=URLDecoder.decode(path.substringAfter("coins=","").substringBefore("&"),"UTF-8")
 val allowed=symbols.keys;val selected=raw.split(",").filter{it in allowed}.distinct().take(4);if(selected.isNotEmpty()){coins=selected;handler.post{refreshPrices()}}}
 if(path.startsWith("/tvcode?")){val code=URLDecoder.decode(path.substringAfter("code=","").substringBefore("&"),"UTF-8").trim().take(100);if(code.isNotBlank())getSharedPreferences("family",MODE_PRIVATE).edit().putString("tv_code",code).apply()}
 if(path.startsWith("/note?")){val raw=path.substringAfter("text=","").substringBefore("&");val msg=URLDecoder.decode(raw,"UTF-8").trim().take(350);familyNote=msg.ifBlank{"Keine Familiennotizen"};getSharedPreferences("family",MODE_PRIVATE).edit().putString("note",familyNote).apply();handler.post{updateNote()}}
 val options=listOf("bitcoin" to "Bitcoin","ripple" to "XRP / Ripple","ethereum" to "Ethereum","solana" to "Solana","chainlink" to "Chainlink","dogecoin" to "Dogecoin","cardano" to "Cardano","litecoin" to "Litecoin","avalanche-2" to "Avalanche")
 val cards=options.joinToString("") { (id,name)->"<label class='coin'><input type='checkbox' value='$id' ${if(id in coins)"checked" else ""}> $name</label>"}
 val body="""<!doctype html><html lang="de"><meta name="viewport" content="width=device-width,initial-scale=1"><meta charset="utf-8"><title>Crypto Glass Fernbedienung</title>
 <style>body{font-family:system-ui;background:#0b1220;color:#fff;padding:20px;max-width:480px;margin:auto}h2{margin-bottom:6px}p{color:#b7c5d8}.coin{display:block;padding:14px;margin:8px 0;background:#1c2c42;border:1px solid #47617e;border-radius:15px}input{transform:scale(1.4);margin-right:12px}button{background:#87b9ff;border:0;border-radius:15px;padding:15px;width:100%;font-size:17px;font-weight:700;margin-top:14px}#msg{min-height:22px;color:#b9e6bd}</style>
 <h2>Crypto Glass TV</h2><p>Wähle bis zu vier Coins. Die Auswahl erscheint direkt auf deinem Fernseher.</p>$cards
 <h2>TV-Zugang einrichten</h2><p>Einmalig den TV-Code eingeben, damit die Cloud-Nachrichten erscheinen.</p><input id="tvCode" type="password" placeholder="TV-Code" style="box-sizing:border-box;width:100%;padding:12px;border-radius:12px;font:inherit"><button onclick="setTvCode()">TV-Code speichern</button>
 <h2>Familiennotizen</h2><p>Auf Android oder iPhone im selben WLAN bearbeiten. Die Nachricht läuft unten am Fernseher durch.</p>
 <textarea id="familyNote" maxlength="350" rows="3" style="box-sizing:border-box;width:100%;padding:12px;border-radius:12px;font:inherit" placeholder="Wichtige Nachricht für die Familie"></textarea>
 <button onclick="saveNote()">Familiennotiz anzeigen</button>
 <button onclick="save()">Auf Fernseher anzeigen</button><button onclick="toggle(true)">Leiste einschalten</button><button onclick="toggle(false)">Leiste ausblenden</button><p id="msg"></p>
 <p>Gold 585, Uhrzeit und Waldbronner Wetter bleiben eingeblendet.</p>
 <script>
 async function setTvCode(){const code=document.getElementById('tvCode').value.trim();if(!code)return;await fetch('/tvcode?code='+encodeURIComponent(code));document.getElementById('msg').textContent='TV-Code gespeichert.'}
 const boxes=[...document.querySelectorAll('input[type=checkbox]')];
 boxes.forEach(b=>b.addEventListener('change',()=>{if(boxes.filter(x=>x.checked).length>4){b.checked=false;document.getElementById('msg').textContent='Maximal vier Coins möglich.'}}));
 async function saveNote(){const v=document.getElementById('familyNote').value.trim();if(!v)return;try{await fetch('/note?text='+encodeURIComponent(v));document.getElementById('msg').textContent='Familiennotiz gespeichert.'}catch(e){document.getElementById('msg').textContent='Verbindung fehlgeschlagen.'}}
 async function toggle(show){try{await fetch("/toggle?show="+(show?1:0));document.getElementById("msg").textContent=show?"Leiste eingeschaltet.":"Leiste ausgeblendet."}catch(e){document.getElementById("msg").textContent="Verbindung fehlgeschlagen."}}
 async function save(){let ids=boxes.filter(x=>x.checked).map(x=>x.value);if(!ids.length){document.getElementById('msg').textContent='Bitte mindestens einen Coin wählen.';return}
 try{await fetch('/set?coins='+encodeURIComponent(ids.join(',')));document.getElementById('msg').textContent='Auswahl an den Fernseher gesendet.'}catch(e){document.getElementById('msg').textContent='Verbindung zum Fernseher fehlgeschlagen.'}}
 </script></html>"""
 val bytes=body.toByteArray(Charsets.UTF_8);val out=socket.getOutputStream()
 out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray());out.write(bytes);out.flush()
 }}catch(_:Exception){}}
 override fun onDestroy(){running=false;try{tickerReceiver?.let{unregisterReceiver(it)}}catch(_:Exception){};try{ws?.close(1000,"stop");wsClient.dispatcher.executorService.shutdown()}catch(_:Exception){};handler.removeCallbacks(clockTick);try{server?.close()}catch(_:Exception){};try{wm.removeView(panel)}catch(_:Exception){};if(::noteBar.isInitialized){noteBar.animate().cancel();try{wm.removeView(noteBar)}catch(_:Exception){}};super.onDestroy()}
}