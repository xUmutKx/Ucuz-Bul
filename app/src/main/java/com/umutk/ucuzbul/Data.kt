package com.umutk.ucuzbul

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

const val BASE = "https://www.akakce.com"
const val API6 = "https://api6.akakce.com"
const val LEGACY = "https://api.akakce.com"
private val APPID: String = java.util.UUID.randomUUID().toString().replace("-", "")
const val UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

data class Item(val title: String, val url: String, val price: Double?, val img: String?, val shop: String? = null, val logo: String? = null)
data class Offer(val shop: String, val price: Double, val link: String, val logo: String?, val note: String = "")
data class Detail(val title: String, val img: String?, val offers: List<Offer>)
data class Tracked(
    val url: String,
    val title: String,
    val img: String?,
    val target: Double,
    val last: Double,
    val prev: Double,
    val hist: List<Pair<Long, Double>>,
)

fun tl(d: Double): String = String.format(Locale.forLanguageTag("tr-TR"), "%,.2f", d) + " ₺"

// ---------- network ----------

var CACHE: java.io.File? = null
var TTL_MIN = 30L

fun cached(key: String, ttlMin: Long = TTL_MIN, f: () -> ByteArray): ByteArray {
    val dir = CACHE ?: return f()
    val file = java.io.File(dir, Integer.toHexString(key.hashCode()) + key.length)
    if (file.exists() && System.currentTimeMillis() - file.lastModified() < ttlMin * 60000) {
        try { return file.readBytes() } catch (e: Exception) {}
    }
    val b = f()
    try { file.writeBytes(b) } catch (e: Exception) {}
    return b
}

fun http(u: String, extra: Map<String, String> = emptyMap()): ByteArray =
    cached(u + extra.toString()) { httpRaw(u, extra) }

fun httpPost(u: String, form: String, extra: Map<String, String> = emptyMap()): ByteArray {
    val c = URL(u).openConnection() as HttpURLConnection
    c.requestMethod = "POST"
    c.doOutput = true
    c.connectTimeout = 15000
    c.readTimeout = 20000
    c.setRequestProperty("User-Agent", UA)
    c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
    for ((k, v) in extra) c.setRequestProperty(k, v)
    c.outputStream.use { it.write(form.toByteArray()) }
    val code = try { c.responseCode } catch (e: Exception) { throw Exception(e.javaClass.simpleName + ": " + (e.message ?: "").take(60)) }
    if (code >= 400) {
        val body = try { c.errorStream?.use { String(it.readBytes().take(200).toByteArray()) } } catch (e: Exception) { null }
        throw Exception("HTTP $code " + (body ?: "").replace(Regex("\\s+"), " ").take(80))
    }
    return c.inputStream.use { it.readBytes() }
}

fun httpRaw(u: String, extra: Map<String, String> = emptyMap()): ByteArray {
    val c = URL(u.replace("http://", "https://")).openConnection() as HttpURLConnection
    c.connectTimeout = 15000
    c.readTimeout = 20000
    c.setRequestProperty("User-Agent", UA)
    c.setRequestProperty("Accept-Language", "tr-TR,tr;q=0.9")
    for ((k, v) in extra) c.setRequestProperty(k, v)
    if (u.contains("akakce")) {
        c.setRequestProperty("Accept", "application/json, text/html, */*")
        c.setRequestProperty("Cookie", "AAUSERAPPID=$APPID")
    }
    val code = try { c.responseCode } catch (e: Exception) { throw Exception(e.javaClass.simpleName + ": " + (e.message ?: "").take(80)) }
    if (code >= 400) {
        val body = try { c.errorStream?.use { String(it.readBytes().take(160).toByteArray()) } } catch (e: Exception) { null }
        throw Exception("HTTP $code " + (body ?: "").replace(Regex("\\s+"), " ").take(60))
    }
    return c.inputStream.use { it.readBytes() }
}

fun html(u: String): String = String(http(u), Charsets.UTF_8)

private val PRICE = Regex("""(\d{1,3}(?:\.\d{3})+|\d+)(?:,(\d{1,2}))?\s*(?:TL|₺)""")
private val PRODUCT = Regex("""fiyati,\d+\.html""")

fun prices(t: String): List<Double> = PRICE.findAll(t).map { m ->
    val frac = if (m.groupValues[2].isNotEmpty()) "." + m.groupValues[2] else ""
    (m.groupValues[1].replace(".", "") + frac).toDouble()
}.toList()

private fun imgOf(e: Element): String? {
    val i = e.selectFirst("img") ?: return null
    return listOf("data-src", "data-original", "src")
        .map { i.absUrl(it) }
        .firstOrNull { it.isNotBlank() && !it.startsWith("data:") }
}

private fun absImg(u: String?): String? = when {
    u.isNullOrBlank() -> null
    u.startsWith("http") -> u
    u.startsWith("//") -> "https:$u"
    u.startsWith("/") -> "https://cdn.akakce.com$u"
    else -> "https://cdn.akakce.com/$u"
}

private fun walk(n: Any?, out: MutableList<JSONObject>) {
    if (n is JSONObject) {
        if (n.has("name") && n.opt("price") is Number) {
            out.add(n)
        } else {
            val k = n.keys()
            while (k.hasNext()) walk(n.opt(k.next()), out)
        }
    } else if (n is JSONArray) {
        for (i in 0 until n.length()) walk(n.opt(i), out)
    }
}

fun search(q: String): List<Item> {
    val txt = html("$API6/search/query?phrase=" + URLEncoder.encode(q, "UTF-8")).trim()
    if (!txt.startsWith("{") && !txt.startsWith("[")) throw Exception("Beklenmeyen yanıt: " + txt.take(60))
    val prods = ArrayList<JSONObject>()
    walk(JSONTokener(txt).nextValue(), prods)
    val seen = HashSet<String>()
    val out = ArrayList<Item>()
    for (o in prods) {
        val code = o.optInt("code", 0)
        var u = o.optString("url").ifBlank { if (code > 0) "$LEGACY/p/?$code" else "" }
        if (u.startsWith("/")) u = BASE + u
        val t = o.optString("name").trim()
        if (u.isBlank() || t.isBlank() || !seen.add(u)) continue
        val p = o.optDouble("price", Double.NaN)
        out.add(
            Item(
                t, u, if (p.isNaN() || p <= 0) null else p,
                absImg(o.optString("imageUrl").ifBlank { null }),
                o.optString("vdName").ifBlank { null },
                absImg(o.optString("sellerLogoUrl").ifBlank { null }),
            ),
        )
    }
    return out.sortedBy { it.price ?: Double.MAX_VALUE }
}

// ---------- image cache ----------

object Img {
    private val cache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun get(url: String): Bitmap? {
        cache.get(url)?.let { return it }
        return try {
            val b = http(url)
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(b, 0, b.size, o)
            var s = 1
            while (o.outWidth / s > 500) s *= 2
            val bm = BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s })
            val out = if (bm != null) unwhite(bm) else null
            if (out != null) cache.put(url, out)
            out
        } catch (e: Exception) {
            null
        }
    }
}

// ---------- storage ----------

object Store {
    private fun sp(c: Context) = c.getSharedPreferences("u", Context.MODE_PRIVATE)

    fun load(c: Context): List<Tracked> {
        val a = JSONArray(sp(c).getString("t", "[]"))
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val h = o.getJSONArray("h")
            Tracked(
                o.getString("u"),
                o.getString("t"),
                if (o.has("i")) o.getString("i") else null,
                o.optDouble("g", 0.0),
                o.optDouble("l", 0.0),
                o.optDouble("p", 0.0),
                (0 until h.length()).map { j ->
                    val x = h.getJSONArray(j)
                    x.getLong(0) to x.getDouble(1)
                },
            )
        }
    }

    private fun save(c: Context, l: List<Tracked>) {
        val a = JSONArray()
        for (t in l) {
            val o = JSONObject()
            o.put("u", t.url)
            o.put("t", t.title)
            if (t.img != null) o.put("i", t.img)
            o.put("g", t.target)
            o.put("l", t.last)
            o.put("p", t.prev)
            val h = JSONArray()
            for (p in t.hist) h.put(JSONArray().put(p.first).put(p.second))
            o.put("h", h)
            a.put(o)
        }
        sp(c).edit().putString("t", a.toString()).apply()
    }

    fun find(c: Context, url: String): Tracked? = load(c).firstOrNull { it.url == url }

    fun upsert(c: Context, t: Tracked) {
        val l = load(c).toMutableList()
        val i = l.indexOfFirst { it.url == t.url }
        if (i >= 0) l[i] = t else l.add(0, t)
        save(c, l)
    }

    fun remove(c: Context, url: String) = save(c, load(c).filter { it.url != url })

    fun record(c: Context, url: String, p: Double): Tracked? {
        val l = load(c).toMutableList()
        val i = l.indexOfFirst { it.url == url }
        if (i < 0) return null
        val t = l[i]
        val now = System.currentTimeMillis()
        val lastPt = t.hist.lastOrNull()
        val h = if (lastPt != null && lastPt.second == p && now - lastPt.first < 3_600_000L) t.hist
        else (t.hist + (now to p)).takeLast(120)
        val n = t.copy(prev = if (p != t.last) t.last else t.prev, last = p, hist = h)
        l[i] = n
        save(c, l)
        return n
    }
}

// ---------- background check + notification ----------

fun checkAll(c: Context) {
    for (t in Store.load(c)) {
        try {
            val m = kotlinx.coroutines.runBlocking { compare(t.title, null) }.firstOrNull() ?: continue
            val old = Store.find(c, t.url)?.last ?: t.last
            Store.record(c, t.url, m.price)
            val drop = m.price < old - 0.5
            val hit = t.target > 0 && m.price <= t.target && old > t.target
            if (drop || hit) notifyDrop(c, t, m, old)
        } catch (e: Exception) {
        }
    }
}

fun notifyDrop(c: Context, t: Tracked, m: Offer, old: Double) {
    val nm = c.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel("p", "Fiyat düşüşü", NotificationManager.IMPORTANCE_DEFAULT))
    val i = Intent(c, MainActivity::class.java)
        .putExtra("url", t.url)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    val pi = PendingIntent.getActivity(c, t.url.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val pct = if (old > 0) " (↓ %" + String.format(Locale.US, "%.1f", (1 - m.price / old) * 100) + ")" else ""
    val n = Notification.Builder(c, "p")
        .setSmallIcon(R.drawable.ic_stat)
        .setContentTitle(t.title.take(60))
        .setContentText(tl(m.price) + " · " + m.shop + pct)
        .setContentIntent(pi)
        .setAutoCancel(true)
        .build()
    nm.notify(t.url.hashCode(), n)
}

class CheckWorker(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        APP = applicationContext
        checkAll(applicationContext)
        return Result.success()
    }
}

/** Kenardan başlayıp bağlantılı beyaz arka planı şeffaf yapar. */
fun unwhite(src: Bitmap): Bitmap {
    val w = src.width
    val h = src.height
    val px = IntArray(w * h)
    src.getPixels(px, 0, w, 0, 0, w, h)
    fun white(c: Int) = ((c ushr 16) and 255) > 238 && ((c ushr 8) and 255) > 238 && (c and 255) > 238 || (c ushr 24) < 20
    val seen = BooleanArray(w * h)
    val q = IntArray(w * h)
    var qs = 0
    var qe = 0
    fun push(i: Int) { if (!seen[i] && white(px[i])) { seen[i] = true; q[qe++] = i } }
    for (x in 0 until w) { push(x); push((h - 1) * w + x) }
    for (y in 0 until h) { push(y * w); push(y * w + w - 1) }
    while (qs < qe) {
        val i = q[qs++]
        val x = i % w
        val y = i / w
        if (x > 0) push(i - 1)
        if (x < w - 1) push(i + 1)
        if (y > 0) push(i - w)
        if (y < h - 1) push(i + w)
    }
    if (qe < w * h / 20) return src
    for (i in 0 until qe) px[q[i]] = 0
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
}

var LAST_AK_HTML: String? = null
var LAST_AK_ERR: String? = null
var LAST_BR_HTML: String? = null

private val SELLER_KEYS = listOf("vdName", "sellerName", "merchantName", "vendorName", "storeName", "shopName", "vName")

private fun rowShop(el: org.jsoup.nodes.Element): String? {
    el.select("img[alt]").map { it.attr("alt").trim().removeSuffix(" logo").removeSuffix(" Logo").trim() }
        .firstOrNull { it.length in 2..30 && !it.contains(" ürün", true) }?.let { return it }
    el.select("[class*=v_], [class*=seller], [class*=vd], [class*=shop], [class*=store], [class*=merchant]")
        .map { it.ownText().trim() }.firstOrNull { it.length in 2..30 && prices(it).isEmpty() }?.let { return it }
    return null
}

/** Akakçe ürün sayfası (gerçek yapı: ul#PL > li; fiyat .pt_v8, mağaza .v_v8 img[alt], kargo .n_uk_v8/.uk_v8, kampanya .vdcam_v8). */
var LAST_GRAPH: String? = null

fun akakceOffers(url: String): List<Offer> {
    LAST_AK_ERR = null
    LAST_GRAPH = null
    if (!url.contains("akakce")) return emptyList()
    val html = try { String(http(url, mapOf("Accept" to "text/html,application/xhtml+xml", "Accept-Language" to "tr-TR,tr")), Charsets.UTF_8) }
    catch (e: Exception) { LAST_AK_ERR = e.message ?: e.toString(); throw e }
    LAST_AK_HTML = html
    LAST_GRAPH = Regex("https://akakce-g\\.akamaized\\.net/[^\"&)\\s]+").find(html)?.value
    val doc = org.jsoup.Jsoup.parse(html, "https://www.akakce.com/")
    val out = ArrayList<Offer>()
    for (li in doc.select("ul#PL > li")) {
        val shop = li.selectFirst(".v_v8 img[alt]")?.attr("alt")?.trim().orEmpty()
        val price = prices(li.selectFirst(".pt_v8")?.text().orEmpty()).firstOrNull() ?: continue
        if (shop.isBlank()) continue
        val logo = li.selectFirst(".v_v8 img")?.absUrl("src")?.ifBlank { null }
        val ship = li.selectFirst(".n_uk_v8, .uk_v8")?.text()?.trim().orEmpty()
        val cam = li.selectFirst(".vdcam_v8")?.text()?.trim().orEmpty()
        val prod = li.selectFirst(".pn_v8")?.text()?.trim().orEmpty()
        out.add(Offer(shop, price, url, logo, listOf(ship, cam, prod).filter { it.isNotBlank() }.joinToString(" • ")))
    }
    return out
}

/** Hata ayıklama: sayfayı İndirilenler klasörüne kaydeder. */
fun saveDownload(ctx: android.content.Context, name: String, text: String): String {
    val bytes = text.toByteArray()
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        val v = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/html")
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Download/")
        }
        val uri = ctx.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: throw Exception("kaydedilemedi")
        ctx.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
        return "İndirilenler/$name"
    }
    val f = java.io.File(ctx.getExternalFilesDir(null), name)
    f.writeBytes(bytes)
    return f.absolutePath
}

val BROS = listOf("BİM" to "bim", "A101" to "a101", "Şok" to "sok", "Migros" to "migros", "CarrefourSA" to "carrefoursa", "Metro" to "metro-tr", "Hakmar" to "hakmarexpress")

/** Akakçe aktüel/broşür sayfasını yerel çözümler (WebView yok). Sayfa yapısı doğrulanmadı: görsel+fiyat içeren kutuları alır. */
fun brosur(slug: String, shop: String): List<Item> {
    var doc: org.jsoup.nodes.Document? = null
    for (h in listOf("https://www.akakce.com", "https://api.akakce.com")) {
        try { doc = org.jsoup.Jsoup.parse(String(http("$h/brosurler/$slug", mapOf("Accept" to "text/html,application/xhtml+xml", "Accept-Language" to "tr-TR,tr")), Charsets.UTF_8), "$h/"); break } catch (e: Exception) { LAST_AK_ERR = e.message }
    }
    val dd = doc ?: throw Exception("Broşür sayfası açılmadı: " + (LAST_AK_ERR ?: ""))
    LAST_BR_HTML = dd.outerHtml()
    val out = LinkedHashMap<String, Item>()
    for (el in dd.select("li, article, a, div")) {
        if (el.select("li, article, div").size > 8) continue
        val img = el.selectFirst("img") ?: continue
        val p = prices(el.text()).firstOrNull() ?: continue
        val name = (img.attr("alt").ifBlank { el.text().replace(Regex("[0-9.,]+\\s*(TL|₺).*"), "") }).trim()
        if (name.length < 3) continue
        val a = if (el.tagName() == "a") el else el.selectFirst("a[href]")
        out.putIfAbsent(name, Item(name, a?.absUrl("href")?.takeIf { it.startsWith("http") } ?: ("https://www.akakce.com/brosurler/" + slug), p, img.absUrl("src").ifBlank { img.absUrl("data-src") }.ifBlank { null }, shop, null))
    }
    return out.values.toList()
}
