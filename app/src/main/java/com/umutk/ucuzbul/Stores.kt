package com.umutk.ucuzbul

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.Locale

/** Bir mağaza kaynağı: api = JSON/HTML arama adresi, web = tarayıcıda açılacak arama sayfası. */
class Src(
    val name: String,
    val host: String,
    val api: (String) -> String,
    val web: (String) -> String,
    val imgBase: String,
    val kurus: Boolean = false,
)

val SRC = listOf(
    Src("Cimri", "cimri.com", { q -> "https://www.cimri.com/arama?q=$q" }, { q -> "https://www.cimri.com/arama?q=$q" }, "https://www.cimri.com"),
    Src(
        "Migros", "migros.com.tr",
        { q -> "https://rest.migros.com.tr/product-bff/products/search?query=$q&page=1&sort=price-asc" },
        { q -> "https://www.migros.com.tr/arama?q=$q" },
        "https://images.migrosone.com", true,
    ),
    Src(
        "A101", "a101.com.tr",
        { q -> "https://www.a101.com.tr/arama?k=$q" },
        { q -> "https://www.a101.com.tr/arama?k=$q" },
        "https://www.a101.com.tr",
    ),
    Src(
        "Şok", "sokmarket.com.tr",
        { q -> "https://buyer-api.ec.ceptesok.com/v2/search?q=$q&size=20&page=0" },
        { q -> "https://www.sokmarket.com.tr/arama?q=$q" },
        "https://www.sokmarket.com.tr",
    ),
    Src("Hepsiburada", "hepsiburada.com", { q -> "https://www.hepsiburada.com/ara?q=$q" }, { q -> "https://www.hepsiburada.com/ara?q=$q" }, "https://productimages.hepsiburada.net"),
    Src("n11", "n11.com", { q -> "https://www.n11.com/arama?q=$q" }, { q -> "https://www.n11.com/arama?q=$q" }, "https://n11scdn.akamaized.net"),
    Src("PTT AVM", "pttavm.com", { q -> "https://www.pttavm.com/arama?q=$q" }, { q -> "https://www.pttavm.com/arama?q=$q" }, "https://cdn.pttavm.com"),
    Src("Çiçeksepeti", "ciceksepeti.com", { q -> "https://www.ciceksepeti.com/arama?query=$q" }, { q -> "https://www.ciceksepeti.com/arama?query=$q" }, "https://cdn03.ciceksepeti.com"),
    Src("Teknosa", "teknosa.com", { q -> "https://www.teknosa.com/arama/?s=$q" }, { q -> "https://www.teknosa.com/arama/?s=$q" }, "https://cdn.teknosa.com"),
    Src("MediaMarkt", "mediamarkt.com.tr", { q -> "https://www.mediamarkt.com.tr/tr/search.html?query=$q" }, { q -> "https://www.mediamarkt.com.tr/tr/search.html?query=$q" }, "https://assets.mmsrg.com"),
    Src("Vatan", "vatanbilgisayar.com", { q -> "https://www.vatanbilgisayar.com/arama/$q/" }, { q -> "https://www.vatanbilgisayar.com/arama/$q/" }, "https://cdn.vatanbilgisayar.com"),
    Src(
        "Trendyol", "trendyol.com",
        { q -> "https://apigw.trendyol.com/discovery-web-searchgw-service/v2/api/infinite-scroll/sr?q=$q&pi=1" },
        { q -> "https://www.trendyol.com/sr?q=$q" },
        "https://cdn.dsmcdn.com",
    ),
)

fun favicon(host: String) = "https://www.google.com/s2/favicons?domain=$host&sz=64"

private val NAMEK = listOf("name", "title", "displayName", "productName")
private val PRICEK = listOf("salePrice", "discountedPrice", "sellingPrice", "shownPrice", "currentPrice", "price", "regularPrice", "amount", "value", "prices")
private val IMG = Regex("""^((https?:)?//|/)\S+\.(jpg|jpeg|png|webp)(\?\S*)?$""", RegexOption.IGNORE_CASE)

fun num(v: Any?): Double? = when (v) {
    is Number -> v.toDouble().takeIf { it > 0 }
    is String -> {
        val s = v.replace("TL", "").replace("₺", "").trim()
        val x = if (s.contains(',')) s.replace(".", "").replace(',', '.') else s
        x.toDoubleOrNull()?.takeIf { it > 0 }
    }
    is JSONObject -> PRICEK.firstNotNullOfOrNull { num(v.opt(it)) }
    else -> null
}

fun priceOf(o: JSONObject): Double? = PRICEK.firstNotNullOfOrNull { num(o.opt(it)) }

fun nameOf(o: JSONObject): String? =
    NAMEK.firstNotNullOfOrNull { k -> (o.opt(k) as? String)?.trim()?.takeIf { it.length >= 3 } }

fun walkS(n: Any?, out: MutableList<JSONObject>, depth: Int = 0) {
    if (depth > 14) return
    if (n is JSONObject) {
        if (nameOf(n) != null && priceOf(n) != null) {
            out.add(n)
        } else {
            val k = n.keys()
            while (k.hasNext()) walkS(n.opt(k.next()), out, depth + 1)
        }
    } else if (n is JSONArray) {
        for (i in 0 until n.length()) walkS(n.opt(i), out, depth + 1)
    }
}

private fun imgIn(n: Any?, s: Src, depth: Int = 0): String? {
    if (depth > 4) return null
    when (n) {
        is String -> if (IMG.matches(n)) return if (n.startsWith("//")) "https:$n" else if (n.startsWith("/")) s.imgBase + n else n
        is JSONObject -> {
            val k = n.keys()
            while (k.hasNext()) imgIn(n.opt(k.next()), s, depth + 1)?.let { return it }
        }
        is JSONArray -> for (i in 0 until minOf(n.length(), 3)) imgIn(n.opt(i), s, depth + 1)?.let { return it }
    }
    return null
}

private fun linkOf(s: Src, o: JSONObject, q: String): String {
    for (k in listOf("url", "link", "slug", "seoUrl", "path", "productUrl", "pdpUrl")) {
        val v = o.optString(k)
        if (v.isNotBlank()) return if (v.startsWith("http")) v else "https://www." + s.host + (if (v.startsWith("/")) v else "/$v")
    }
    return s.web(q)
}

private fun jsonOf(txt: String): Any? {
    val t = txt.trim()
    if (t.startsWith("{") || t.startsWith("[")) return JSONTokener(t).nextValue()
    val d = Jsoup.parse(t)
    val nd = d.selectFirst("script#__NEXT_DATA__")?.data()
    if (!nd.isNullOrBlank()) return JSONTokener(nd).nextValue()
    val arr = JSONArray()
    for (sc in d.select("script[type=application/ld+json]")) {
        try {
            arr.put(JSONTokener(sc.data()).nextValue())
        } catch (e: Exception) {
        }
    }
    return arr
}

fun searchSrc(s: Src, q: String): List<Item> {
    val enc = URLEncoder.encode(q, "UTF-8")
    if (s.name != "Migros") {
        val raw = render(s.web(enc), CARDS_JS)
        if (raw.isBlank()) return emptyList()
        val a = JSONArray(raw)
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Item(o.getString("n"), o.getString("u"), o.getDouble("p"), o.optString("i").ifBlank { null }, s.name, favicon(s.host))
        }
    }
    val hdr = HashMap<String, String>()
    hdr["Referer"] = "https://www." + s.host + "/"
    if (s.name == "Şok") hdr["Authorization"] = sokToken()
    val j = jsonOf(String(http(s.api(enc), hdr), Charsets.UTF_8))
    val c = ArrayList<JSONObject>()
    walkS(j, c)
    val seen = HashSet<String>()
    val out = ArrayList<Item>()
    for (o in c) {
        val t = nameOf(o) ?: continue
        var p = priceOf(o) ?: continue
        if (s.kurus) p /= 100.0
        if (!seen.add(t + p)) continue
        out.add(Item(t, linkOf(s, o, enc), p, imgIn(o, s), s.name, favicon(s.host)))
        if (out.size >= 30) break
    }
    return out
}

suspend fun searchAll(q: String, onPart: (List<Item>) -> Unit = {}): List<Item> = coroutineScope {
    val so = ArrayList<Item>()
    fun relevant(l: List<Item>): List<Item> {
        val tk = toks(q)
        val f = l.filter { x -> val t = fold(x.title); tk.all { it in t } }
        return f.ifEmpty { l }
    }
    fun emit(l: List<Item>): List<Item> {
        if (l.isNotEmpty()) synchronized(so) { so.addAll(l); onPart(relevant(so).sortedBy { it.price ?: Double.MAX_VALUE }) }
        return l
    }
    var err: Exception? = null
    val a = async(Dispatchers.IO) {
        try {
            emit(tracked("Akakçe") { search(q) })
        } catch (e: Exception) {
            err = e
            emptyList<Item>()
        }
    }
    val b = SRC.map { s -> async(Dispatchers.IO) { emit(tracked(s.name) { searchSrc(s, q) }) } }
    val r = ArrayList<Item>()
    r.addAll(a.await())
    for (x in b) r.addAll(x.await())
    val e = err
    if (r.isEmpty() && e != null) throw e
    relevant(r).sortedBy { it.price ?: Double.MAX_VALUE }
}

// ---------- ürün eşleştirme ----------

fun fold(s: String): String = s.lowercase(Locale.forLanguageTag("tr-TR"))
    .replace('ç', 'c').replace('ş', 's').replace('ğ', 'g').replace('ı', 'i')
    .replace('ö', 'o').replace('ü', 'u').replace('â', 'a').replace('î', 'i').replace('û', 'u')

fun toks(s: String): List<String> = fold(s).replace(Regex("[^a-z0-9]+"), " ").split(" ").filter { it.isNotEmpty() }

fun score(a: List<String>, b: List<String>): Double {
    val sa = a.toSet()
    val sb = b.toSet()
    if (sa.isEmpty()) return 0.0
    if (!sa.filter { t -> t.any { it.isDigit() } }.all { it in sb }) return 0.0
    return sa.count { it in sb }.toDouble() / sa.size
}

private fun shortQ(t: String) = t.split(" ").filter { it.isNotBlank() }.take(6).joinToString(" ")

fun bestOf(items: List<Item>, title: String): Item? {
    val tt = toks(title)
    val sc = items.filter { it.price != null }.map { it to score(tt, toks(it.title)) }.filter { it.second >= 0.6 }
    if (sc.isEmpty()) return null
    val top = sc.maxOf { it.second }
    return sc.filter { it.second >= top - 0.15 }.minByOrNull { it.first.price!! }?.first
}

fun cimriOffers(url: String): List<Offer> {
    val raw = render(url, CIMRI_JS)
    if (raw.isBlank()) return emptyList()
    val a = JSONArray(raw)
    return (0 until a.length()).map { a.getJSONObject(it) }
        .sortedBy { it.getDouble("p") }
        .distinctBy { it.getString("n").lowercase() }
        .map { Offer(it.getString("n"), it.getDouble("p"), url, null, it.optString("s")) }
}

private fun akakceLink(title: String) = "$BASE/arama/?q=" + URLEncoder.encode(title, "UTF-8")

/** Aynı ürünü Akakçe + tüm mağazalarda eşleştirip fiyatları tek listede verir (ucuzdan pahalıya). */
suspend fun compare(title: String, base: Item?): List<Offer> = coroutineScope {
    val jobs = ArrayList<Deferred<Offer?>>()
    val basePrice = base?.price
    val baseShop = base?.shop
    val baseIsAkakce = base != null && basePrice != null && baseShop != null && SRC.none { it.name == baseShop }
    jobs.add(
        async(Dispatchers.IO) {
            try {
                if (baseIsAkakce && base != null && basePrice != null) {
                    Offer(baseShop ?: "Diğer satıcı", basePrice, akakceLink(title), base.logo)
                } else {
                    bestOf(search(shortQ(title)), title)?.let { Offer(it.shop ?: "Diğer satıcı", it.price!!, akakceLink(title), it.logo) }
                }
            } catch (e: Exception) {
                null
            }
        },
    )
    jobs.add(async(Dispatchers.IO) { null })
    val extra = if (base != null) withContext(Dispatchers.IO) { tracked("Akakçe satıcıları") { akakceOffers(base.url) } } else emptyList()
    for (s in SRC) {
        jobs.add(
            async(Dispatchers.IO) {
                bestOf(tracked(s.name) { searchSrc(s, shortQ(title)) }, title)?.let { Offer(s.name, it.price!!, it.url, favicon(s.host)) }
            },
        )
    }
    val list = jobs.awaitAll().filterNotNull().toMutableList()
    list.addAll(extra.filter { x -> list.none { it.shop.equals(x.shop, true) } })
    if (extra.isNotEmpty()) list.removeAll { it.shop == "Diğer satıcı" }
    val cimri = list.firstOrNull { it.shop == "Cimri" }
    if (cimri != null) {
        val more = withContext(Dispatchers.IO) { tracked("Cimri satıcıları") { cimriOffers(cimri.link) } }
        list.addAll(more.filter { x -> list.none { it.shop.equals(x.shop, true) } })
    }
    // Akakçe kendi başına bir kaynak: en ucuz fiyatı ayrı satır
    if (base != null && basePrice != null && baseIsAkakce) list.add(Offer("Akakçe", basePrice, base.url.ifBlank { akakceLink(title) }, null))
    if (base != null && basePrice != null && !baseIsAkakce && list.none { it.shop == baseShop }) {
        list.add(Offer(baseShop ?: "Mağaza", basePrice, base.url, base.logo))
    }
    list.distinctBy { it.shop + it.price }.sortedBy { it.price }
}


/** Şok anonim token (APK: client_credentials, client_id=public-buyer-android). */
fun sokToken(): String {
    val b = cached("soktoken", 20) {
        httpPost(
            "https://buyer-api.ec.ceptesok.com/auth/token",
            "client_id=public-buyer-android&grant_type=client_credentials&scope=app",
        )
    }
    val o = JSONObject(String(b))
    return (o.optString("token_type").ifBlank { "Bearer" }) + " " + o.optString("access_token")
}

// ---------- kampanyalar ----------
data class Camp(val title: String, val desc: String, val img: String?, val link: String, val shop: String)

private fun campWalk(n: Any?, out: MutableList<JSONObject>, d: Int = 0) {
    if (d > 8) return
    if (n is JSONObject) {
        val t = listOf("title", "name", "campaignName").firstNotNullOfOrNull { k -> n.optString(k).takeIf { it.length > 3 } }
        if (t != null && (n.has("imageUrl") || n.has("image") || n.has("images") || n.has("description"))) out.add(n)
        else { val k = n.keys(); while (k.hasNext()) campWalk(n.opt(k.next()), out, d + 1) }
    } else if (n is JSONArray) for (i in 0 until n.length()) campWalk(n.opt(i), out, d + 1)
}

fun sokCampaigns(): List<Camp> {
    val j = jsonOf(String(http("https://buyer-api.ec.ceptesok.com/v1/cms/campaigns?page=0&size=30", mapOf("Authorization" to sokToken())), Charsets.UTF_8))
    val l = ArrayList<JSONObject>()
    campWalk(j, l)
    val s = SRC.first { it.name == "Şok" }
    return l.map { o ->
        val t = listOf("title", "name", "campaignName").firstNotNullOf { k -> o.optString(k).takeIf { it.length > 3 } }
        Camp(t, o.optString("description").take(140), imgIn(o, s), "https://www.sokmarket.com.tr/kampanyalar", "Şok")
    }.distinctBy { it.title }
}

fun migrosCampaigns(): List<Item> = try { searchSrc(SRC.first { it.name == "Migros" }, "indirim") } catch (e: Exception) { emptyList() }

val CATS = listOf(
    "🛒 Market" to "süt", "🥦 Meyve Sebze" to "domates", "🍫 Atıştırmalık" to "çikolata", "🥤 İçecek" to "kola",
    "🧴 Temizlik" to "çamaşır deterjanı", "🧼 Kişisel Bakım" to "şampuan", "🍼 Bebek" to "bebek bezi",
    "💻 Bilgisayar" to "laptop", "📱 Telefon" to "telefon", "🎧 Kulaklık" to "kulaklık", "📺 TV" to "televizyon",
    "🏠 Ev" to "nevresim", "👕 Giyim" to "tişört", "👟 Ayakkabı" to "spor ayakkabı", "📚 Kitap" to "roman",
    "🏋 Spor" to "dumbbell", "🚗 Oto" to "motor yağı", "🧸 Oyuncak" to "hot wheels", "🐾 Evcil Hayvan" to "kedi maması",
    "🍳 Mutfak" to "tencere seti", "🔧 Hırdavat" to "matkap", "💄 Kozmetik" to "ruj", "🎮 Oyun" to "ps5 oyun", "🌸 Çiçek" to "buket",
)
val CATS_OLD = listOf(
    "Market" to "süt", "Meyve Sebze" to "domates", "Atıştırmalık" to "çikolata", "İçecek" to "kola",
    "Temizlik" to "çamaşır deterjanı", "Kişisel Bakım" to "şampuan", "Bebek" to "bebek bezi",
    "Elektronik" to "kulaklık", "Telefon" to "telefon", "Ev" to "nevresim", "Giyim" to "tişört",
    "Kitap" to "roman", "Spor" to "dumbbell", "Oto" to "motor yağı",
)

/** Sipariş/yemek: kurulu uygulamayı (app link) ya da siteyi açar. */
val ORDER = listOf(
    "Getir" to "https://getir.com", "Getir Yemek" to "https://getir.com/yemek/",
    "Migros" to "https://www.migros.com.tr", "Migros Yemek" to "https://www.migros.com.tr/yemek",
    "Şok" to "https://www.sokmarket.com.tr", "A101 Kapıda" to "https://www.a101.com.tr/kapida",
    "Trendyol Go" to "https://www.trendyol.com/go", "Yemeksepeti" to "https://www.yemeksepeti.com",
)

// ---------- yemek (Trendyol Go / Getir Yemek, APK'dan: MealSearchService restaurants/search) ----------
fun restWalk(n: Any?, out: MutableList<JSONObject>, d: Int = 0) {
    if (d > 10) return
    if (n is JSONObject) {
        if (n.optString("name").length > 2 && (n.has("restaurantId") || n.has("id")) && (n.has("minAmount") || n.has("ratingDescription") || n.has("imageUrl") || n.has("logoUrl") || n.has("distance"))) out.add(n)
        else { val k = n.keys(); while (k.hasNext()) restWalk(n.opt(k.next()), out, d + 1) }
    } else if (n is JSONArray) for (i in 0 until n.length()) restWalk(n.opt(i), out, d + 1)
}

fun yemekAra(q: String, lat: Double, lon: Double): List<Camp> {
    val e = URLEncoder.encode(q, "UTF-8")
    val u = "https://api.tgoapis.com/meal-mmrestaurant-sfxrestaurantsearch-santral/restaurants/search?latitude=$lat&longitude=$lon&searchQuery=$e&searchText=$e&query=$e"
    val j = jsonOf(String(http(u, mapOf("Accept" to "application/json", "x-correlationid" to java.util.UUID.randomUUID().toString())), Charsets.UTF_8))
    val l = ArrayList<JSONObject>()
    restWalk(j, l)
    val s = Src("Yemek", "trendyol.com", { it }, { it }, "https://cdn.dsmcdn.com")
    return l.map { o ->
        val min = o.opt("minAmount")?.let { num(it) }
        Camp(o.optString("name"), listOfNotNull(o.optString("ratingDescription").takeIf { it.isNotBlank() }, min?.let { "Min. " + tl(it) }).joinToString(" • "), imgIn(o, s), "https://www.trendyol.com/yemek", "Trendyol Go Yemek")
    }.distinctBy { it.title }
}


// ---------- en ucuz yemek: Trendyol Go menüleri + Migros Yemek, yemek bazında fiyat sıralaması ----------
const val TGO = "https://api.tgoapis.com/"
val FOODH = mapOf("Accept" to "application/json")

private fun dishesIn(j: Any?, q: List<String>, shop: String, rest: String, link: String, out: MutableList<Item>) {
    val c = ArrayList<JSONObject>()
    walkS(j, c)
    val s = Src(shop, "trendyol.com", { it }, { it }, "https://cdn.dsmcdn.com")
    for (o in c) {
        val t = nameOf(o) ?: continue
        val p = priceOf(o) ?: continue
        if (p > 5000 || (q.isNotEmpty() && score(q, toks(t + " " + rest)) < 0.5)) continue
        out.add(Item(t + " · " + rest, link, p, imgIn(o, s), shop, null))
    }
}

fun enUcuzYemek(q: String, lat: Double, lon: Double): List<Item> {
    val out = ArrayList<Item>()
    val qt = toks(q)
    val e = URLEncoder.encode(q, "UTF-8")
    try {
        val rs = yemekAra(q, lat, lon)
        // restoran kimlikleri için ham yanıtı yeniden oku (önbellekten gelir)
        val raw = jsonOf(String(http(TGO + "meal-mmrestaurant-sfxrestaurantsearch-santral/restaurants/search?latitude=$lat&longitude=$lon&searchQuery=$e&searchText=$e&query=$e", FOODH), Charsets.UTF_8))
        val l = ArrayList<JSONObject>()
        restWalk(raw, l)
        for (o in l.take(8)) {
            val id = o.opt("restaurantId")?.toString() ?: o.opt("id")?.toString() ?: continue
            val name = o.optString("name")
            try {
                val m = jsonOf(String(http(TGO + "meal-mmrestaurant-sfxrestaurantdetail-santral/restaurants/$id?latitude=$lat&longitude=$lon", FOODH), Charsets.UTF_8))
                dishesIn(m, qt, "Trendyol Go", name, "https://www.trendyol.com/yemek", out)
            } catch (x: Exception) {
            }
        }
        if (out.isEmpty()) rs.forEach { out.add(Item(it.title, it.link, null, it.img, "Trendyol Go", null)) }
    } catch (x: Exception) {
    }
    try {
        val j = jsonOf(String(http("https://rest.migros.com.tr/food-bff/api/search/food?query=$e&page=1", FOODH), Charsets.UTF_8))
        dishesIn(j, qt, "Migros Yemek", "", "https://www.migros.com.tr/yemek", out)
    } catch (x: Exception) {
    }
    // aynı yemek+restoran farklı kaynaklarda ise en ucuz olanı tut
    return out.groupBy { fold(it.title) }.map { (_, v) -> v.minByOrNull { it.price ?: Double.MAX_VALUE }!! }
        .sortedBy { it.price ?: Double.MAX_VALUE }
}


// ---------- restoran akışı: Trendyol Go + Yemeksepeti (APK: listing/api/v1/pandora/vendors) ----------
data class Rest(val name: String, val img: String?, val sub: String, val src: String, val id: String, val link: String)
data class Dish(val item: Item, val other: Double?, val otherSrc: String?)

private val DISCO = mapOf("Accept" to "application/json", "x-disco-client-id" to "web", "X-Global-Entity-Id" to "YS_TR")

/** "tam ifade" ve -hariç operatörleri: döner -tavuk "iskender" */
fun parseQ(q: String): Triple<String, List<String>, List<String>> {
    val must = Regex("\"([^\"]+)\"").findAll(q).map { toks(it.groupValues[1]).joinToString(" ") }.toList()
    val rest = q.replace(Regex("\"[^\"]*\""), " ")
    val not = Regex("(?:^|\\s)-(\\S+)").findAll(rest).map { fold(it.groupValues[1]) }.toList()
    val clean = (rest.replace(Regex("(?:^|\\s)-\\S+"), " ") + " " + must.joinToString(" ")).trim().replace(Regex("\\s+"), " ")
    return Triple(clean, must, not)
}

private fun okQ(text: String, must: List<String>, not: List<String>): Boolean {
    val t = toks(text).joinToString(" ")
    return must.all { t.contains(it) } && not.none { t.contains(it) }
}

private val WEB = mapOf("Accept" to "text/html,application/xhtml+xml", "Accept-Language" to "tr-TR,tr;q=0.9")

private fun pageDoc(u: String): org.jsoup.nodes.Document {
    val sel = when {
        u.contains("tgoyemek.com/restoranlar/") -> "h6"
        u.contains("tgoyemek.com") -> "a[href*=\"restoranlar/\"]"
        u.contains("/restaurant/") -> "[data-testid*=product],[class*=product]"
        else -> "a[data-testid^=bds-c-vendor-tile__link]"
    }
    val html = render(u, "var n=document.querySelectorAll('$sel').length;return n+'\\u0001'+document.documentElement.outerHTML")
    return org.jsoup.Jsoup.parse(html, u)
}

/** Web scraper: tgoyemek.com (Trendyol Go / eski Getir Yemek) restoran kartları. */
private fun tgoWeb(q: String): List<Rest> {
    val doc = pageDoc(if (q.isBlank()) "https://tgoyemek.com/restoranlar" else "https://tgoyemek.com/arama?searchQuery=" + URLEncoder.encode(q, "UTF-8"))
    return doc.select("a[href*=/restoranlar/]").mapNotNull { a ->
        val href = a.absUrl("href")
        val id = Regex("/restoranlar/(\\d+)").find(href)?.groupValues?.get(1) ?: return@mapNotNull null
        val name = a.attr("title").ifBlank { a.selectFirst("img[alt]")?.attr("alt").orEmpty() }.trim()
        if (name.isBlank()) return@mapNotNull null
        val t = a.select("*").filter { it.children().isEmpty() }.map { it.text().trim() }.filter { it.isNotEmpty() }
        val rate = t.firstOrNull { Regex("^\\d(\\.\\d)?$").matches(it) }
        val time = t.firstOrNull { Regex("\\d+-\\d+\\s?dk").containsMatchIn(it) }
        val min = t.firstOrNull { it.startsWith("Min.") }
        val cuisine = t.lastOrNull { it.contains(",") || it.contains("&") }
        Rest(name, a.selectFirst("img")?.absUrl("src")?.ifBlank { null }, listOfNotNull(rate?.let { "★ $it" }, time, min, cuisine).joinToString(" • "), "Trendyol Go", id, href)
    }.distinctBy { it.id }
}

/** Web scraper: yemeksepeti.com restoran kartları (bds-c-vendor-tile). Aramaya uyan yoksa şehir listesi adla/mutfakla süzülür. */
private fun ysWeb(q: String, lat: Double, lon: Double): List<Rest> {
    val eq = URLEncoder.encode(q, "UTF-8")
    val urls = (if (q.isBlank()) emptyList() else listOf(
        "https://www.yemeksepeti.com/restaurants?lat=$lat&lng=$lon&query=$eq",
        "https://www.yemeksepeti.com/restaurants/new?lat=$lat&lng=$lon&query=$eq",
    )) + listOf("https://www.yemeksepeti.com/?lat=$lat&lng=$lon", "https://www.yemeksepeti.com/restaurants?lat=$lat&lng=$lon")
    var last: Exception? = null
    for (u in urls) {
        try {
            val doc = pageDoc(u)
            val l = doc.select("a[data-testid^=bds-c-vendor-tile__link]").mapNotNull { a ->
                val href = a.absUrl("href")
                val code = Regex("/restaurant/([a-z0-9]+)/").find(href)?.groupValues?.get(1) ?: return@mapNotNull null
                val name = a.selectFirst(".bds-c-vendor-tile__name")?.text()?.trim().orEmpty()
                if (name.isBlank()) return@mapNotNull null
                val t = a.select("*").filter { it.children().isEmpty() }.map { it.text().trim() }.filter { it.isNotEmpty() && it != "•" && !it.startsWith("A11Y") }
                val rate = t.firstOrNull { Regex("^\\d\\.\\d$").matches(it) }
                val time = t.firstOrNull { Regex("^\\d+-\\d+ min$").matches(it) }
                val min = t.firstOrNull { it.startsWith("Min.") }?.removePrefix("Min. sepet tutarı ")
                val cuisine = t.firstOrNull { it.startsWith("Mutfak") }?.removePrefix("Mutfak ")
                val promo = t.firstOrNull { it.contains("indirim", true) }
                Rest(name, a.selectFirst("img.bds-c-vendor-tile__vendor-image")?.absUrl("src")?.ifBlank { null } ?: a.selectFirst("img")?.absUrl("src"),
                    listOfNotNull(rate?.let { "★ $it" }, time, min?.let { "Min. $it" }, cuisine, promo).joinToString(" • "), "Yemeksepeti", code, href)
            }.distinctBy { it.id }
            if (l.isNotEmpty()) return l
        } catch (e: Exception) { last = e }
    }
    throw last ?: Exception("restoran kartı bulunamadı")
}

fun restoranlar(q: String, lat: Double, lon: Double): List<Rest> {
    STATUS.keys.filter { it.startsWith("Yemek:") }.forEach { STATUS.remove(it) }
    val (clean, must, not) = parseQ(q)
    val out = ArrayList<Rest>()
    out.addAll(tracked("Yemek: Trendyol Go") { tgoWeb(clean) })
    out.addAll(tracked("Yemek: Yemeksepeti") { ysWeb(clean, lat, lon) })
    val ft = toks(clean)
    return out.filter { r ->
        val txt = r.name + " " + r.sub
        okQ(txt, must, not) && (ft.isEmpty() || r.src == "Trendyol Go" || score(ft, toks(txt)) > 0.0)
    }.distinctBy { it.src + it.id }
}

private fun vendWalk(n: Any?, out: MutableList<JSONObject>, d: Int = 0) {
    if (d > 10) return
    if (n is JSONObject) {
        if (n.optString("code").isNotBlank() && n.optString("name").length > 2) out.add(n)
        else { val k = n.keys(); while (k.hasNext()) vendWalk(n.opt(k.next()), out, d + 1) }
    } else if (n is JSONArray) for (i in 0 until n.length()) vendWalk(n.opt(i), out, d + 1)
}

fun menuOf(r: Rest, lat: Double, lon: Double): List<Item> {
    val doc = pageDoc(r.link)
    val out = ArrayList<Item>()
    if (r.src == "Trendyol Go") {
        val price = Regex("""(\d[\d.]*(?:,\d{1,2})?)\s*TL""")
        for (h in doc.select("h6")) {
            var box: org.jsoup.nodes.Element? = h.parent()
            var k = 0
            while (box != null && k < 3 && !price.containsMatchIn(box.text())) { box = box.parent(); k++ }
            val b = box ?: continue
            val p = price.findAll(b.text()).lastOrNull()?.let { num(it.groupValues[1].replace(".", "").replace(',', '.')) } ?: continue
            var card: org.jsoup.nodes.Element = b
            var up = 0
            while (card.selectFirst("img") == null && up < 2) { card = card.parent() ?: break; up++ }
            out.add(Item(h.text(), r.link, p, card.selectFirst("img")?.absUrl("src")?.ifBlank { null }, r.src, null))
        }
        if (out.isNotEmpty()) return out.distinctBy { it.title }
    }
    // 1) gömülü JSON (varsa)
    for (sc in doc.select("script")) {
        val t = sc.data()
        if (t.length < 200 || !(t.startsWith("{") || t.startsWith("["))) continue
        try {
            val c = ArrayList<JSONObject>()
            walkS(JSONTokener(t).nextValue(), c)
            for (o in c) {
                val n = nameOf(o) ?: continue
                val p = priceOf(o) ?: continue
                if (p in 1.0..5000.0) out.add(Item(n, r.link, p, null, r.src, null))
            }
        } catch (e: Exception) {}
    }
    // 2) HTML: fiyat içeren küçük kutular
    if (out.isEmpty()) for (el in doc.select("li, article, div")) {
        if (el.select("li, article, div").size > 6) continue
        val txt = el.text()
        val p = prices(txt.replace("₺", " TL").replace(Regex("(\\d)TL"), "$1 TL")).firstOrNull() ?: continue
        if (p > 5000) continue
        val name = el.select("h3, h4, h5, [class*=name], [class*=title], b, strong").map { it.text().trim() }.firstOrNull { it.length in 3..80 && prices(it.replace("₺", " TL")).isEmpty() }
            ?: el.select("*").filter { it.children().isEmpty() }.map { it.text().trim() }.firstOrNull { it.length in 3..80 && prices(it.replace("₺", " TL")).isEmpty() } ?: continue
        out.add(Item(name, r.link, p, el.selectFirst("img")?.absUrl("src")?.ifBlank { null }, r.src, null))
    }
    return out.distinctBy { it.title + it.price }.sortedBy { it.price }
}

/** Seçilen restoranın menüsü + aynı restoran diğer kaynakta varsa aynı yemeğin orada fiyatı. */
fun menuKarsilastir(r: Rest, all: List<Rest>, lat: Double, lon: Double, q: String): List<Dish> {
    val (_, must, not) = parseQ(q)
    val base = menuOf(r, lat, lon).filter { okQ(it.title, must, not) || (must.isEmpty() && not.isEmpty()) }
    val twin = all.firstOrNull { it.src != r.src && fold(it.name) == fold(r.name) }
    val other = if (twin != null) try { menuOf(twin, lat, lon) } catch (x: Exception) { emptyList() } else emptyList()
    return base.map { d ->
        val m = bestOf(other, d.title)
        Dish(d, m?.price, if (m != null) twin?.src else null)
    }.sortedBy { minOf(it.item.price ?: 1e9, it.other ?: 1e9) }
}


/** Kaynak durumu: ad -> "N sonuç" ya da hata. Arayüzde gösterilir. */
val STATUS = java.util.concurrent.ConcurrentHashMap<String, String>()

fun <T> tracked(name: String, f: () -> List<T>): List<T> = try {
    val r = f()
    STATUS[name] = if (r.isEmpty()) "0 sonuç" else "${r.size} sonuç"
    r
} catch (e: Exception) {
    STATUS[name] = "hata: " + (e.message ?: e.javaClass.simpleName).take(110)
    emptyList()
}

fun statusText(): String = STATUS.entries.sortedBy { it.key }.joinToString("\n") { it.key + ": " + it.value }


/** Adres -> (enlem, boylam). Önce OpenStreetMap Nominatim, olmazsa cihaz Geocoder'ı. */
fun geocode(ctx: android.content.Context, addr: String): Pair<Double, Double>? {
    try {
        val j = JSONArray(String(httpRaw("https://nominatim.openstreetmap.org/search?format=json&limit=1&countrycodes=tr&q=" + URLEncoder.encode(addr, "UTF-8"), mapOf("User-Agent" to "UcuzBul/1.0 (xUmutKx)", "Accept" to "application/json")), Charsets.UTF_8))
        if (j.length() > 0) return j.getJSONObject(0).getString("lat").toDouble() to j.getJSONObject(0).getString("lon").toDouble()
    } catch (e: Exception) {
        STATUS["Adres: OSM"] = "hata: " + (e.message ?: "").take(80)
    }
    return try {
        @Suppress("DEPRECATION")
        android.location.Geocoder(ctx, java.util.Locale("tr", "TR")).getFromLocationName(addr, 1)?.firstOrNull()?.let { it.latitude to it.longitude }
    } catch (e: Exception) { null }
}
