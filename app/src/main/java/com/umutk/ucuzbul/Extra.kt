package com.umutk.ucuzbul

import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gitems
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CategoriesScreen(onPick: (String) -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(12.dp)) {
        Text(tr("Kategoriler"), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            gitems(CATS) { (n, q) ->
                Card(Modifier.fillMaxWidth().height(92.dp).clickable { onPick(q) }) {
                    Column(Modifier.fillMaxSize().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(n.substringBefore(" "), fontSize = 28.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(n.substringAfter(" "), maxLines = 1, fontSize = 13.sp, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
fun CampaignsScreen(onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    var camps by remember { mutableStateOf<List<Camp>?>(null) }
    var deals by remember { mutableStateOf<List<Item>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            camps = emptyList()
            deals = migrosCampaigns()
        }
    }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(tr("Kampanya ve kuponlar"), style = MaterialTheme.typography.headlineSmall) }
        item {
            Text(tr("Yeni üyelik/ilk sipariş indirimleri ve kuponlar hesaba bağlı; ilgili mağazada açılır."), style = MaterialTheme.typography.bodySmall)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Migros" to "https://www.migros.com.tr/kampanyalar", "A101" to "https://www.a101.com.tr/kampanyalar", "Getir" to "https://getir.com/kampanyalar/").forEach { (n, u) ->
                    AssistChip(onClick = { openUrl(ctx, u) }, label = { Text(n) })
                }
            }
        }
        item {
            var sel by remember { mutableStateOf<String?>(null) }
            var list by remember { mutableStateOf<List<Item>>(emptyList()) }
            var m by remember { mutableStateOf("") }
            val sc = rememberCoroutineScope()
            Column {
                Text(tr("Broşürler (Akakçe aktüel)"), style = MaterialTheme.typography.titleMedium)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BROS) { (n, slug) ->
                        FilterChip(selected = sel == n, onClick = {
                            sel = n; m = "..."; list = emptyList()
                            sc.launch(Dispatchers.IO) {
                                try { list = brosur(slug, n); m = if (list.isEmpty()) "Broşür sayfası açıldı ama ürün çıkarılamadı" else "" } catch (x: Exception) { m = x.message ?: "Hata" }
                            }
                        }, label = { Text(n) })
                    }
                }
                if (m.isNotEmpty()) Text(m, style = MaterialTheme.typography.bodySmall)
                if (m.isNotEmpty() && LAST_BR_HTML != null) TextButton(onClick = {
                    val r = try { saveDownload(ctx, "brosur_" + System.currentTimeMillis() / 1000 + ".html", LAST_BR_HTML!!) } catch (x: Exception) { "Hata: " + x.message }
                    android.widget.Toast.makeText(ctx, r, android.widget.Toast.LENGTH_LONG).show()
                }) { Text("Broşür sayfasını kaydet (düzeltme için)") }
                list.take(60).forEach { d ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(d.title) }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Pic(d.img, 48.dp, "B")
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) { Text(d.title, maxLines = 2) }
                        d.price?.let { Text(tl(it)) }
                    }
                }
            }
        }
        if (camps == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        err?.let { e -> item { Text(e, color = MaterialTheme.colorScheme.error) } }
        items(camps ?: emptyList()) { c ->
            Card(Modifier.fillMaxWidth().clickable { openUrl(ctx, c.link) }) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pic(c.img, 56.dp, c.shop.take(1))
                    Spacer(Modifier.width(10.dp))
                    Column { Text(c.title, maxLines = 2); if (c.desc.isNotBlank()) Text(c.desc, style = MaterialTheme.typography.bodySmall, maxLines = 2); Text(c.shop, style = MaterialTheme.typography.labelSmall) }
                }
            }
        }
        if (deals.isNotEmpty()) item { Text(tr("Migros indirimli"), style = MaterialTheme.typography.titleMedium) }
        items(deals) { d ->
            Card(Modifier.fillMaxWidth().clickable { onPick(d.title) }) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pic(d.img, 48.dp, "M")
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) { Text(d.title, maxLines = 2) }
                    d.price?.let { Text(tl(it)) }
                }
            }
        }
    }
}

@Composable
fun OrderScreen() {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(12.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Sipariş ve yemek"), style = MaterialTheme.typography.headlineSmall)
        YemekBlock()
        MarketBlock()
        CartBlock()
    }
}

/** Market siparişi: sepet, giriş, kupon ve ödeme mağazanın kendi sitesinde, uygulama içinde. */
@Composable
fun MarketBlock() {
    var site by remember { mutableStateOf<String?>(null) }
    Text(tr("Market siparişi"), style = MaterialTheme.typography.titleMedium)
    Text(tr("Giriş yapınca sana özel kuponlar sitede görünür. Ödeme sitede yapılır."), style = MaterialTheme.typography.bodySmall)
    listOf(
        "Şok" to "https://www.sokmarket.com.tr/",
        "A101" to "https://www.a101.com.tr/",
        "Migros" to "https://www.migros.com.tr/",
        "Trendyol" to "https://www.trendyol.com/sepetim",
        "Hepsiburada" to "https://checkout.hepsiburada.com/sepetim",
    ).chunked(3).forEach { r ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            r.forEach { (n, u) -> androidx.compose.material3.OutlinedButton(onClick = { site = u }) { Text(n) } }
        }
    }
    site?.let { u -> SiteDialog(u) { site = null } }
}

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val sp = ctx.getSharedPreferences("u", android.content.Context.MODE_PRIVATE)
    var ttl by remember { mutableStateOf(sp.getLong("ttl", 30L)) }
    var msg by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("Ayarlar"), style = MaterialTheme.typography.headlineSmall)
        Text(tr("Önbellek süresi: ") + ttl + " dk")
        Slider(ttl.toFloat(), { ttl = it.toLong(); sp.edit().putLong("ttl", ttl).apply(); TTL_MIN = ttl }, valueRange = 5f..240f)
        Button(onClick = { LANG = if (LANG == "en") "tr" else "en"; sp.edit().putString("lang", LANG).apply(); msg = LANG }) { Text(tr("Dil: Türkçe / English")) }
        Button(onClick = { CACHE?.listFiles()?.forEach { it.delete() }; msg = tr("Önbellek temizlendi") }) { Text(tr("Önbelleği temizle")) }
        Button(onClick = { (ctx as? MainActivity)?.askNotif(); msg = tr("Bildirim izni istendi") }) { Text(tr("Bildirim izni")) }
        Text(tr("Konum (yemek araması için)"), style = MaterialTheme.typography.titleSmall)
        var lat by remember { mutableStateOf(sp.getFloat("lat", 39.93f).toString()) }
        var lon by remember { mutableStateOf(sp.getFloat("lon", 32.86f).toString()) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(lat, { lat = it; it.toFloatOrNull()?.let { v -> sp.edit().putFloat("lat", v).apply() } }, Modifier.weight(1f), label = { Text(tr("Enlem")) }, singleLine = true)
            OutlinedTextField(lon, { lon = it; it.toFloatOrNull()?.let { v -> sp.edit().putFloat("lon", v).apply() } }, Modifier.weight(1f), label = { Text(tr("Boylam")) }, singleLine = true)
        }
        Text(tr("Arka plan fiyat kontrolü: 3 saatte bir, düşüşte bildirim."), style = MaterialTheme.typography.bodySmall)
        if (msg.isNotEmpty()) Text(msg)
    }
}

data class Line(val title: String, val shop: String, val price: Double, val link: String, val qty: Int)

object Cart {
    private fun sp(c: android.content.Context) = c.getSharedPreferences("u", android.content.Context.MODE_PRIVATE)
    fun load(c: android.content.Context): List<Line> = try {
        val a = org.json.JSONArray(sp(c).getString("cart", "[]"))
        (0 until a.length()).map { val o = a.getJSONObject(it); Line(o.getString("t"), o.getString("s"), o.getDouble("p"), o.getString("l"), o.getInt("q")) }
    } catch (e: Exception) { emptyList() }
    fun save(c: android.content.Context, l: List<Line>) {
        val a = org.json.JSONArray()
        l.forEach { a.put(org.json.JSONObject().put("t", it.title).put("s", it.shop).put("p", it.price).put("l", it.link).put("q", it.qty)) }
        sp(c).edit().putString("cart", a.toString()).apply()
    }
    fun add(c: android.content.Context, title: String, o: Offer) {
        val l = load(c).toMutableList()
        val i = l.indexOfFirst { it.title == title && it.shop == o.shop }
        if (i >= 0) l[i] = l[i].copy(qty = l[i].qty + 1) else l.add(Line(title, o.shop, o.price, o.link, 1))
        save(c, l)
    }
}

@Composable
fun CartBlock() {
    val ctx = LocalContext.current
    var l by remember { mutableStateOf(Cart.load(ctx)) }
    Text(tr("Sepetim"), style = MaterialTheme.typography.titleMedium)
    if (l.isEmpty()) Text(tr("Boş. Ürün detayında mağaza satırındaki sepet ikonuna dokun."), style = MaterialTheme.typography.bodySmall)
    l.forEach { x ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable { openUrl(ctx, x.link) }) {
                Text(x.title, maxLines = 2)
                Text(x.shop + " • " + x.qty + " x " + tl(x.price), style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = { l = l.map { if (it === x) it.copy(qty = it.qty + 1) else it }; Cart.save(ctx, l) }) { Text(tr("+")) }
            TextButton(onClick = { l = l.mapNotNull { if (it === x) (if (it.qty > 1) it.copy(qty = it.qty - 1) else null) else it }; Cart.save(ctx, l) }) { Text(tr("-")) }
        }
    }
    if (l.isNotEmpty()) {
        l.groupBy { it.shop }.forEach { (s, xs) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(s + ": " + tl(xs.sumOf { it.price * it.qty }), Modifier.weight(1f))
                TextButton(onClick = { openUrl(ctx, xs.first().link) }) { Text(tr("Mağazada aç")) }
            }
        }
        Text(tr("Toplam: ") + tl(l.sumOf { it.price * it.qty }), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { l = emptyList(); Cart.save(ctx, l) }) { Text(tr("Sepeti boşalt")) }
    }
}

@Composable
fun YemekBlock() {
    val ctx = LocalContext.current
    val sp = ctx.getSharedPreferences("u", android.content.Context.MODE_PRIVATE)
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var addr by remember { mutableStateOf(sp.getString("addr", "") ?: "") }
    var rests by remember { mutableStateOf<List<Rest>?>(null) }
    var sel by remember { mutableStateOf<Rest?>(null) }
    var dishes by remember { mutableStateOf<List<Dish>?>(null) }
    var msg by remember { mutableStateOf("") }
    var site by remember { mutableStateOf<String?>(null) }
    var step by remember { mutableStateOf(0) }
    var order by remember { mutableStateOf<String?>(null) }
    fun lat() = sp.getFloat("lat", 39.93f).toDouble()
    fun lon() = sp.getFloat("lon", 32.86f).toDouble()
    fun load() {
        msg = tr("Aranıyor..."); rests = null; sel = null; dishes = null
        scope.launch(Dispatchers.IO) {
            try { val r = restoranlar(q, lat(), lon()); rests = r; msg = if (r.isEmpty()) tr("Bu konumda restoran listesi alınamadı, aşağıdaki kaynak durumuna bak") else "" }
            catch (x: Exception) { rests = emptyList(); msg = "Hata: " + (x.message ?: "") }
        }
    }
    fun locate() {
        if (addr.isBlank()) return
        msg = tr("Aranıyor...")
        scope.launch(Dispatchers.IO) {
            val g = geocode(ctx, addr)
            if (g != null) {
                sp.edit().putFloat("lat", g.first.toFloat()).putFloat("lon", g.second.toFloat()).putString("addr", addr).apply()
                msg = ""
                step = 1
            } else msg = tr("Adres bulunamadı")
        }
    }
    OutlinedTextField(addr, { addr = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Adres")) }, placeholder = { Text("Süleymanpaşa, Tekirdağ") },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { locate() }),
        trailingIcon = { TextButton(onClick = { locate() }) { Text(tr("Konumu bul")) } })
    LaunchedEffect(Unit) { if (addr.isNotBlank() && rests == null) load() }
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { site = "https://tgoyemek.com/" }) { Text(tr("Trendyol Go adresi")) }
        OutlinedButton(onClick = { site = "https://www.yemeksepeti.com/" }) { Text(tr("Yemeksepeti adresi")) }
    }
    site?.let { u -> SiteDialog(u, auto = locationJs(lat(), lon())) { site = null; if (addr.isNotBlank()) load() } }
    val hint = tr("Konum otomatik seçilmezse elle seç, sonra Geri'ye bas.")
    if (step == 1) SiteDialog("https://tgoyemek.com/restoranlar", locationJs(lat(), lon()), "Trendyol Go • $addr. $hint") { step = 2 }
    if (step == 2) SiteDialog("https://www.yemeksepeti.com/", locationJs(lat(), lon()), "Yemeksepeti • $addr. $hint") { step = 0; load() }
    order?.let { u ->
        val js = if (u.contains("tgoyemek")) addToCartJs(Cart.load(ctx).filter { it.link == u }.map { it.title to it.qty }) else null
        SiteDialog(u, js) { order = null }
    }
    OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Yemek / restoran")) }, placeholder = { Text("döner -tavuk \"iskender\"") },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { load() }))
    if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall)
    if (rests != null) Text(STATUS.filterKeys { it.startsWith("Yemek:") }.entries.joinToString("\n") { it.key.removePrefix("Yemek: ") + " → " + it.value }, style = MaterialTheme.typography.labelSmall)
    rests?.forEach { r ->
        Row(Modifier.fillMaxWidth().clickable {
            sel = r; dishes = null; msg = tr("Aranıyor...")
            scope.launch(Dispatchers.IO) {
                try { dishes = menuKarsilastir(r, rests ?: emptyList(), lat(), lon(), q); msg = if (dishes.isNullOrEmpty()) tr("Menü alınamadı") else "" }
                catch (x: Exception) { dishes = emptyList(); msg = "Hata: " + (x.message ?: "") }
            }
        }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Pic(r.img, 56.dp, r.name.take(1))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) { Text(r.name, maxLines = 2); Text(r.src + (if (r.sub.isNotBlank()) " • " + r.sub else ""), style = MaterialTheme.typography.labelSmall) }
        }
        if (sel === r) {
            dishes?.sortedWith(compareBy<Dish>({ d -> val t = fold(d.item.title); !toks(q.replace(Regex("-\\S+"), "")).all { it in t } },
                { d -> Regex("sos|ketcap|mayonez|hardal|jalapeno|^su$|ayran|kola").containsMatchIn(fold(d.item.title)) },
                { d -> d.item.price ?: Double.MAX_VALUE }))?.forEach { d ->
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(d.item.title, maxLines = 2)
                        if (d.other != null) Text(d.otherSrc + ": " + tl(d.other), style = MaterialTheme.typography.labelSmall)
                    }
                    d.item.price?.let { p ->
                        Text(tl(p), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        TextButton(onClick = {
                            Cart.add(ctx, d.item.title, Offer(r.name, p, r.link, null))
                            android.widget.Toast.makeText(ctx, "Sepete eklendi", android.widget.Toast.LENGTH_SHORT).show()
                        }) { Text("+") }
                    }
                }
            }
            if (!dishes.isNullOrEmpty()) Button(onClick = { order = r.link }) { Text(tr("Sipariş ver / öde")) }
        }
    }
}
