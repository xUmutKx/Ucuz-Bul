@file:OptIn(ExperimentalMaterial3Api::class)

package com.umutk.ucuzbul

import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class Sel(val url: String, val title: String, val img: String?, val price: Double? = null, val shop: String? = null, val logo: String? = null)

private val QUICK = listOf(
    "iPhone 15", "Kulaklık", "Süpürge", "Çamaşır makinesi", "Lego", "Ayçiçek yağı",
    "Süt", "Deterjan", "Kahve makinesi", "Powerbank", "Airfryer", "Televizyon",
)

fun openUrl(c: Context, u: String) {
    try {
        c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
    }
}

@Composable
fun App(open: MutableState<String?>) {
    var sel by remember { mutableStateOf<Sel?>(null) }
    var ver by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var preset by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(open.value) {
        open.value?.let {
            sel = Sel(it, "", null)
            open.value = null
        }
    }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                NavigationBar(containerColor = Color.Black) {
                    listOf(Icons.Filled.Search to "Ara", Icons.Filled.Menu to "Kategori", Icons.Filled.Star to "Kampanya", Icons.Filled.ShoppingCart to "Sipariş")
                        .forEachIndexed { i, (ic, l) ->
                            NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(ic, l) }, label = { Text(tr(l), maxLines = 1, fontSize = 11.sp) }, colors = NavigationBarItemDefaults.colors(indicatorColor = Color(0xFF2A2A2A), selectedIconColor = Color.White, selectedTextColor = Color.White))
                        }
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad)) {
                if (tab == 4) BackHandler { tab = 0 }
                when (tab) {
                    0 -> Home(ver, preset) { sel = it }
                    1 -> CategoriesScreen { preset = it; tab = 0 }
                    2 -> CampaignsScreen { preset = it; tab = 0 }
                    3 -> OrderScreen()
                    else -> SettingsScreen()
                }
                if (tab != 4) IconButton(onClick = { tab = 4 }, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding()) {
                    Icon(Icons.Filled.Settings, tr("Ayarlar"), tint = Color.White)
                }
            }
        }
        val s = sel
        if (s != null) {
            BackHandler {
                sel = null
                ver++
            }
            Surface(Modifier.fillMaxSize()) {
                DetailScreen(s) {
                    sel = null
                    ver++
                }
            }
        }
    }
}

@Composable
fun Pic(url: String?, size: Dp, letter: String) {
    val bmp by produceState<Bitmap?>(null, url) {
        value = if (url.isNullOrBlank()) null else withContext(Dispatchers.IO) { Img.get(url) }
    }
    val b = bmp
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(if (b != null) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (b != null) {
            Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        } else {
            Text(
                letter.uppercase(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                fontSize = (size.value / 2.4f).sp,
            )
        }
    }
}

@Composable
fun Chart(h: List<Pair<Long, Double>>, modifier: Modifier) {
    val col = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        if (h.size < 2) return@Canvas
        val mn = h.minOf { it.second }
        val mx = h.maxOf { it.second }
        val rng = if (mx - mn > 0) mx - mn else 1.0
        fun pt(i: Int): Offset {
            val x = i.toFloat() / (h.size - 1) * size.width
            val y = size.height - 8f - ((h[i].second - mn) / rng).toFloat() * (size.height - 16f)
            return Offset(x, y)
        }
        val path = Path()
        for (i in h.indices) {
            val o = pt(i)
            if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
        }
        val fill = Path()
        fill.addPath(path)
        fill.lineTo(size.width, size.height)
        fill.lineTo(0f, size.height)
        fill.close()
        drawPath(fill, Brush.verticalGradient(listOf(col.copy(alpha = 0.3f), Color.Transparent)))
        drawPath(path, col, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (i in h.indices) drawCircle(col, 4.dp.toPx(), pt(i))
    }
}

@Composable
fun ItemCard(
    title: String,
    img: String?,
    price: String,
    sub: String?,
    subColor: Color,
    tag: String?,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Pic(img, 76.dp, title.take(1))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                if (tag != null) {
                    Text(tag, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        price,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (sub != null) {
                        Spacer(Modifier.width(8.dp))
                        Text(sub, color = subColor, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun Home(ver: Int, preset: String?, onOpen: (Sel) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var q by rememberSaveable { mutableStateOf("") }
    var res by remember { mutableStateOf<List<Item>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var tracked by remember { mutableStateOf(Store.load(ctx)) }
    LaunchedEffect(ver) { tracked = Store.load(ctx) }

    var src by remember { mutableStateOf("") }
    fun go(s: String) {
        if (s.isBlank()) return
        q = s
        focus.clearFocus()
        busy = true
        err = null
        scope.launch {
            try {
                STATUS.clear()
                val r = searchAll(s.trim()) { part -> res = part }
                res = r
                src = statusText()
                if (r.isEmpty()) err = "Sonuç bulunamadı"
            } catch (e: Exception) {
                res = null
                err = "Hata: " + (e.message ?: e.javaClass.simpleName)
            }
            busy = false
        }
    }
    LaunchedEffect(preset) { if (!preset.isNullOrBlank()) { q = preset; go(preset) } }

    val pad = WindowInsets.systemBars.asPaddingValues()
    val green = Color(0xFF69F0AE)
    val red = Color(0xFFFF6B6B)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, pad.calculateTopPadding() + 12.dp, 16.dp, pad.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column {
                Text(tr("Ucuz Bul"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(tr("En ucuz fiyat, tek dokunuşta"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (src.isNotEmpty()) item { Text(src, style = MaterialTheme.typography.labelSmall, color = Color.Gray) }
        item {
            OutlinedTextField(
                value = q,
                onValueChange = { q = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(tr("Ürün ara…")) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (q.isNotEmpty()) {
                        IconButton(onClick = {
                            q = ""
                            res = null
                            err = null
                        }) { Icon(Icons.Default.Close, "Temizle") }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { go(q) }),
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(QUICK) { s -> SuggestionChip(onClick = { go(s) }, label = { Text(s) }) }
            }
        }
        if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        val e = err
        if (e != null) item { Text(e, color = MaterialTheme.colorScheme.error) }
        val r = res
        if (r != null) {
            val bestUrl = r.firstOrNull { it.price != null }?.url
            items(r) { it ->
                ItemCard(
                    it.title, it.img,
                    if (it.price != null) tl(it.price) else "—",
                    it.shop, MaterialTheme.colorScheme.onSurfaceVariant,
                    if (it.url == bestUrl) "EN UCUZ" else null,
                ) { onOpen(Sel(it.url, it.title, it.img, it.price, it.shop, it.logo)) }
            }
        } else {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Takip ettiklerim"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (tracked.isNotEmpty()) {
                        TextButton(onClick = {
                            busy = true
                            scope.launch {
                                withContext(Dispatchers.IO) { checkAll(ctx) }
                                tracked = Store.load(ctx)
                                busy = false
                            }
                        }) { Text(tr("Yenile")) }
                    }
                }
            }
            if (tracked.isEmpty()) {
                item {
                    Text(
                        "Bir ürün ara, en ucuz fiyatı gör ve takibe al. Fiyat düşünce bildirim gelir.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(tracked) { t ->
                var sub: String? = null
                var sc = green
                if (t.prev > 0 && t.prev != t.last) {
                    val pct = (t.last / t.prev - 1) * 100
                    sub = (if (pct < 0) "▼ " else "▲ ") + String.format("%.1f", abs(pct)) + "%"
                    sc = if (pct < 0) green else red
                }
                ItemCard(
                    t.title, t.img, tl(t.last), sub, sc,
                    if (t.target > 0) "Hedef: " + tl(t.target) else null,
                ) { onOpen(Sel(t.url, t.title, t.img)) }
            }
        }
    }
}

@Composable
fun DetailScreen(sel: Sel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var d by remember { mutableStateOf<Detail?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var tr by remember { mutableStateOf(Store.find(ctx, sel.url)) }
    var tgt by remember { mutableStateOf(tr?.target?.takeIf { it > 0 }?.toLong()?.toString() ?: "") }

    LaunchedEffect(sel.url) {
        try {
            val t0 = sel.title.ifBlank { tr?.title ?: "" }
            val base = if (sel.price != null) Item(t0, sel.url, sel.price, sel.img, sel.shop, sel.logo) else null
            val o = compare(t0, base)
            d = Detail(t0, sel.img ?: tr?.img, o)
            val m = o.firstOrNull()
            if (m != null) tr = Store.record(ctx, sel.url, m.price) ?: tr
        } catch (e: Exception) {
            err = "Hata: " + (e.message ?: e.javaClass.simpleName)
        }
    }

    val pad = WindowInsets.systemBars.asPaddingValues()
    val offers = d?.offers.orEmpty()
    val best = offers.firstOrNull()
    val title = d?.title?.ifBlank { null } ?: sel.title.ifBlank { "Ürün" }
    val img = d?.img ?: sel.img
    val green = Color(0xFF69F0AE)
    val cardColors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, pad.calculateTopPadding() + 4.dp, 16.dp, pad.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } }
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Pic(img, 160.dp, title.take(1))
                Spacer(Modifier.height(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
        }
        if (d == null && err == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        val e = err
        if (e != null) item { Text(e, color = MaterialTheme.colorScheme.error) }

        if (best != null) {
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = cardColors) {
                    Column(Modifier.padding(16.dp)) {
                        Text(tr("EN UCUZ"), color = green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(tl(best.price), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = green)
                        Text(best.shop, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { openUrl(ctx, best.link) }, Modifier.fillMaxWidth()) { Text(tr("Mağazaya git")) }
                        var site by remember { mutableStateOf<String?>(null) }
                        androidx.compose.material3.OutlinedButton(onClick = { site = best.link }, modifier = Modifier.fillMaxWidth()) { Text(tr("Uygulama içinde sipariş ver")) }
                        site?.let { u -> SiteDialog(u) { site = null } }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = cardColors) {
                    Column(Modifier.padding(16.dp)) {
                        Text(tr("Fiyat takibi"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        val t0 = tr
                        if (t0 != null && t0.hist.size >= 2) {
                            Spacer(Modifier.height(8.dp))
                            Chart(t0.hist, Modifier.fillMaxWidth().height(110.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(tr("En düşük ") + tl(t0.hist.minOf { it.second }), style = MaterialTheme.typography.labelSmall, color = green)
                                Text(tr("En yüksek ") + tl(t0.hist.maxOf { it.second }), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = tgt,
                            onValueChange = { tgt = it.filter(Char::isDigit) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(tr("Hedef fiyat ₺ (isteğe bağlı)")) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val g = tgt.toDoubleOrNull() ?: 0.0
                                    val cur = tr
                                    if (cur == null) {
                                        (ctx as? MainActivity)?.askNotif()
                                        val t = Tracked(sel.url, title, img, g, best.price, best.price, listOf(System.currentTimeMillis() to best.price))
                                        Store.upsert(ctx, t)
                                        tr = t
                                    } else {
                                        val t = cur.copy(target = g)
                                        Store.upsert(ctx, t)
                                        tr = t
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text(if (tr == null) "Takibe al" else "Hedefi kaydet") }
                            if (tr != null) {
                                OutlinedButton(onClick = {
                                    Store.remove(ctx, sel.url)
                                    tr = null
                                }) { Text(tr("Bırak")) }
                            }
                        }
                        if (tr == null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Takibe alınca fiyat grafiği oluşur, fiyat düşünce bildirim gelir.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item { Text(tr("Tüm mağazalar (") + offers.size + ")", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            LAST_GRAPH?.let { g -> item {
                Column {
                    Text("Akakçe fiyat grafiği", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val gb by produceState<android.graphics.Bitmap?>(null, g) { value = withContext(Dispatchers.IO) { try { Img.get(g) } catch (e: Exception) { null } } }
                    gb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFF2F2F2)).padding(6.dp), contentScale = androidx.compose.ui.layout.ContentScale.FillWidth) }
                }
            } }
            item {
                Text(statusText(), style = MaterialTheme.typography.labelSmall, color = Color.Gray)
            }
            if (offers.size <= 2) item {
                Column {
                    Text(if (LAST_AK_ERR != null) "Akakçe satıcı listesi açılmadı: " + LAST_AK_ERR else "Akakçe sayfasından satıcı çıkarılamadı.", style = MaterialTheme.typography.bodySmall)
                    val h = LAST_AK_HTML
                    if (h != null) TextButton(onClick = {
                        val r = try { saveDownload(ctx, "akakce_" + System.currentTimeMillis() / 1000 + ".html", h) } catch (e: Exception) { "Hata: " + e.message }
                        android.widget.Toast.makeText(ctx, r, android.widget.Toast.LENGTH_LONG).show()
                    }) { Text("Akakçe sayfasını kaydet (düzeltme için)") }
                }
            }
            items(offers) { o ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { openUrl(ctx, o.link) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Pic(o.logo, 40.dp, o.shop.take(1))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(o.shop, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        val cheap = o.price <= best.price + 0.001
                        if (o.note.isNotBlank()) Text(o.note, style = MaterialTheme.typography.labelSmall, color = Color.Gray, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (cheap) "En ucuz" else "+%" + String.format("%.1f", (o.price / best.price - 1) * 100),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (cheap) green else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(tl(o.price), fontWeight = FontWeight.Bold)
                    IconButton(onClick = { Cart.add(ctx, title, o); android.widget.Toast.makeText(ctx, "Sepete eklendi", android.widget.Toast.LENGTH_SHORT).show() }) {
                        Icon(Icons.Filled.ShoppingCart, "Sepete ekle")
                    }
                }
            }
        } else if (d != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Eşleşen mağaza bulunamadı."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { openUrl(ctx, "$BASE/arama/?q=" + java.net.URLEncoder.encode(title, "UTF-8")) }) { Text(tr("Akakçe'de ara")) }
                }
            }
        }
    }
}
