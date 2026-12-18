package com.umutk.ucuzbul

import androidx.compose.foundation.clickable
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun CategoriesScreen(onPick: (String) -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(12.dp)) {
        Text("Kategoriler", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            gitems(CATS) { (n, q) ->
                Card(Modifier.fillMaxWidth().height(80.dp).clickable { onPick(q) }) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(n, maxLines = 2) }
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
            try { camps = sokCampaigns() } catch (e: Exception) { err = "Şok kampanyaları alınamadı"; camps = emptyList() }
            deals = migrosCampaigns()
        }
    }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Kampanya ve kuponlar", style = MaterialTheme.typography.headlineSmall) }
        item {
            Text("Yeni üyelik/ilk sipariş indirimleri ve kuponlar hesaba bağlı; ilgili mağazada açılır.", style = MaterialTheme.typography.bodySmall)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Migros" to "https://www.migros.com.tr/kampanyalar", "A101" to "https://www.a101.com.tr/kampanyalar", "Getir" to "https://getir.com/kampanyalar/").forEach { (n, u) ->
                    AssistChip(onClick = { openUrl(ctx, u) }, label = { Text(n) })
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
        if (deals.isNotEmpty()) item { Text("Migros indirimli", style = MaterialTheme.typography.titleMedium) }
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
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Sipariş ve yemek", style = MaterialTheme.typography.headlineSmall)
        Text("Sipariş giriş/OTP/ödeme gerektirir; güvenlik için ilgili uygulama ya da sitede verilir.", style = MaterialTheme.typography.bodySmall)
        LazyVerticalGrid(GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            gitems(ORDER) { (n, u) ->
                Card(Modifier.fillMaxWidth().height(72.dp).clickable { openUrl(ctx, u) }) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(n) }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val sp = ctx.getSharedPreferences("u", android.content.Context.MODE_PRIVATE)
    var ttl by remember { mutableStateOf(sp.getLong("ttl", 30L)) }
    var msg by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Ayarlar", style = MaterialTheme.typography.headlineSmall)
        Text("Önbellek süresi: $ttl dk")
        Slider(ttl.toFloat(), { ttl = it.toLong(); sp.edit().putLong("ttl", ttl).apply(); TTL_MIN = ttl }, valueRange = 5f..240f)
        Button(onClick = { CACHE?.listFiles()?.forEach { it.delete() }; msg = "Önbellek temizlendi" }) { Text("Önbelleği temizle") }
        Button(onClick = { (ctx as? MainActivity)?.askNotif(); msg = "Bildirim izni istendi" }) { Text("Bildirim izni") }
        Text("Arka plan fiyat kontrolü: 3 saatte bir, düşüşte bildirim.", style = MaterialTheme.typography.bodySmall)
        if (msg.isNotEmpty()) Text(msg)
    }
}
