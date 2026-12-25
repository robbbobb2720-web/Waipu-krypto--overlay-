package de.crypto.overlay
import android.app.*
import android.os.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.*
import android.widget.*
import org.json.JSONObject
import java.net.*
import kotlin.concurrent.thread
class OverlayService: Service() {
 private val handler=Handler(Looper.getMainLooper())
 private lateinit var wm:WindowManager
 private lateinit var view:TextView
 @Volatile private var running=true
 @Volatile private var coins=listOf("bitcoin","ripple","ethereum")
 private var server:ServerSocket?=null
 override fun onBind(intent:android.content.Intent?)=null
 override fun onCreate() { super.onCreate()
 wm=getSystemService(WINDOW_SERVICE) as WindowManager
 view=TextView(this).apply { setTextColor(Color.WHITE); textSize=17f; setPadding(15,10,15,10); setBackgroundColor(0xB8000000.toInt()); text="Kurse werden geladen..." }
 val p=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,PixelFormat.TRANSLUCENT).apply { gravity=Gravity.TOP or Gravity.LEFT; x=10; y=10 }
 try { wm.addView(view,p) } catch(e:Exception) { stopSelf(); return }
 thread { while(running) { try {
 val ids=coins.joinToString(",")
 val conn=URL("https://api.coingecko.com/api/v3/simple/price?ids=$ids&vs_currencies=eur").openConnection() as HttpURLConnection
 conn.connectTimeout=10000; conn.readTimeout=10000
 val json=JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
 val lines=coins.joinToString("\n") { c -> val price=json.optJSONObject(c)?.optDouble("eur",Double.NaN); "${c.uppercase()}: "+(if(price==null || price.isNaN()) "–" else String.format(java.util.Locale.GERMANY,"%,.4f €",price)) }
 handler.post { if(running) view.text=lines }
 } catch(e:Exception) { handler.post { if(running) view.text="Kursabruf nicht verfügbar" } }
 try { Thread.sleep(30000) } catch(_:InterruptedException) {}
 } }
 thread { try { server=ServerSocket(8765); while(running) { val socket=server!!.accept(); thread { handle(socket) } } } catch(_:Exception) {} }
 }
 private fun handle(s:Socket) { try { s.use { socket ->
 socket.soTimeout=5000
 val reader=socket.getInputStream().bufferedReader()
 val first=reader.readLine() ?: return
 while(true) { val line=reader.readLine() ?: return; if(line.isEmpty()) break }
 val path=first.split(" ").getOrNull(1) ?: "/"
 if(path.startsWith("/set?")) {
 val raw=URLDecoder.decode(path.substringAfter("coins=",""),"UTF-8")
 val allowed=setOf("bitcoin","ripple","ethereum","solana","chainlink","dogecoin","cardano","litecoin","avalanche-2")
 val selected=raw.split(",").filter { it in allowed }.distinct().take(4)
 if(selected.isNotEmpty()) coins=selected
 }
 val body="<html><meta name='viewport' content='width=device-width,initial-scale=1'><body style='font-family:sans-serif;background:#111;color:white;padding:25px'><h2>Crypto TV Overlay</h2><form action='/set'><input name='coins' value='${coins.joinToString(",")}' style='padding:12px;width:95%'><p>bitcoin, ripple, ethereum, solana, chainlink, dogecoin, cardano, litecoin, avalanche-2</p><button style='padding:12px'>Speichern</button></form></body></html>"
 val bytes=body.toByteArray(Charsets.UTF_8)
 val out=socket.getOutputStream()
 out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray()); out.write(bytes); out.flush()
 } } catch(_:Exception) {} }
 override fun onDestroy() { running=false; try { server?.close() } catch(_:Exception) {}; try { wm.removeView(view) } catch(_:Exception) {}; super.onDestroy() }
}