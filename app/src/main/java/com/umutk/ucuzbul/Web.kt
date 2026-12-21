package com.umutk.ucuzbul

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONTokener
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/** Görünmez tarayıcı: JavaScript ile yüklenen sayfaları arkada açar, sonucu native ekranda gösteririz. */
@SuppressLint("StaticFieldLeak")
var APP: Context? = null

private val GATE = Semaphore(3)

@SuppressLint("SetJavaScriptEnabled")
private fun setup(w: WebView) {
    w.settings.javaScriptEnabled = true
    w.settings.domStorageEnabled = true
    w.settings.userAgentString = w.settings.userAgentString.replace("; wv", "").replace("Version/4.0 ", "")
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
}

/** Sayfayı yükler, `js` sonucu (sayı, metin) sabitlenene kadar bekler. js -> "adet\u0001veri". Ana thread'den ÇAĞIRMA. */
fun render(url: String, js: String, timeoutMs: Long = 18000): String {
    val ctx = APP ?: throw Exception("tarayıcı hazır değil")
    GATE.acquire()
    try {
        val main = Handler(Looper.getMainLooper())
        val latch = CountDownLatch(1)
        var result = ""
        var web: WebView? = null
        var done = false
        fun finish() {
            if (done) return
            done = true
            web?.destroy()
            web = null
            latch.countDown()
        }
        main.post {
            try {
                val w = WebView(ctx)
                web = w
                setup(w)
                w.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(4000, View.MeasureSpec.EXACTLY))
                w.layout(0, 0, 1080, 4000)
                w.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                        request.url.scheme != "https" && request.url.scheme != "http"
                }
                w.loadUrl(url)
                val start = System.currentTimeMillis()
                var last = -1
                var stable = 0
                val poll = object : Runnable {
                    override fun run() {
                        val cur = web ?: return
                        cur.evaluateJavascript("(function(){try{window.scrollBy(0,900);$js}catch(e){return '0\\u0001'}})()") { raw ->
                            val s = try { JSONTokener(raw).nextValue() as? String } catch (e: Exception) { null } ?: ""
                            val n = s.substringBefore('\u0001').toIntOrNull() ?: 0
                            if (n > 0) result = s.substringAfter('\u0001')
                            stable = if (n > 0 && n == last) stable + 1 else 0
                            last = n
                            if (stable >= 2 || System.currentTimeMillis() - start > timeoutMs) finish() else main.postDelayed(this, 700)
                        }
                    }
                }
                main.postDelayed(poll, 1200)
            } catch (e: Exception) {
                finish()
            }
        }
        if (!latch.await(timeoutMs + 6000, TimeUnit.MILLISECONDS)) main.post { finish() }
        return result
    } finally {
        GATE.release()
    }
}

/** Fiyat yazan ürün kartlarını herhangi bir mağazadan toplar. */
const val CARDS_JS = """
var re=/(?:₺\s*(\d[\d.]*(?:,\d{1,2})?))|(\d[\d.]*(?:,\d{1,2})?)\s*(?:TL|₺)(?!\s*\/)/g;
var out=[],seen={};
var as=document.querySelectorAll('a[href]');
for(var i=0;i<as.length&&out.length<30;i++){
 var a=as[i],h=a.href;
 if(!h||h.indexOf('http')!==0||seen[h])continue;
 var box=a;
 for(var k=0;k<4;k++){
  re.lastIndex=0;
  if(re.test(box.textContent)&&box.querySelector('img'))break;
  var p=box.parentElement;
  if(!p)break;
  var l=p.querySelectorAll('a[href]'),same=true;
  for(var j=0;j<l.length;j++)if(l[j].href!==h){same=false;break;}
  if(!same)break;
  box=p;
 }
 var t=box.innerText||box.textContent||'',m,pr=[];
 t=t.replace(/\d+\s*x\s*[\d.,]+\s*TL/gi,'').replace(/[\d.,]+\s*(?:TL|₺)['’]?(?:ye|ya)?\s*(?:kupon|üzeri|indirim|kazan|puan)/gi,'').replace(/(?:kupon|plus ile)\s*:?\s*[\d.,]+\s*TL/gi,'');
 re.lastIndex=0;
 while((m=re.exec(t))){var v=parseFloat((m[1]||m[2]).replace(/\./g,'').replace(',','.'));if(v>0)pr.push(v);}
 var img=box.querySelector('img');
 if(!pr.length||!img)continue;
 var hd=box.querySelector('h1,h2,h3,h4,h5,h6,[class*=name],[class*=title],[class*=Name],[class*=Title]');
 var n=(hd&&hd.innerText.trim().length>5?hd.innerText:'')||a.getAttribute('title')||(img.alt&&img.alt.length>8&&img.alt!=='product-thumb'?img.alt:'');
 if(!n)n=t.split('\n').map(function(x){return x.trim()}).filter(function(x){return x.length>8&&!/TL|₺|%|Kargo|Sepete/.test(x)}).sort(function(x,y){return y.length-x.length})[0]||'';
 n=n.trim().replace(/\s+/g,' ');
 if(n.length<4)continue;
 seen[h]=1;
 var src=img.currentSrc||img.getAttribute('data-src')||img.src||'';
 out.push({n:n,p:Math.min.apply(null,pr),u:h,i:src.indexOf('http')===0?src:''});
}
return out.length+'\u0001'+JSON.stringify(out);
"""

/** Cimri ürün sayfasındaki satıcı teklifleri (reklam kartları atlanır). */
const val CIMRI_JS = """
var out=[],bs=document.querySelectorAll('button');
for(var i=0;i<bs.length;i++){
 var b=bs[i],l=(b.getAttribute('aria-label')||b.getAttribute('title')||b.textContent||'');
 if(l.indexOf('teklife git')<0)continue;
 var c=b.parentElement,t=c.innerText||'';
 if(/(^|\n)\s*Reklam\s*(\n|$)/.test(t))continue;
 var img=c.querySelector('img[alt]'),n=img?img.alt.trim():'';
 if(!n)n=(t.split('\n').map(function(x){return x.trim()}).filter(function(x){return x.length>2&&!/^[\d.,]+$/.test(x)})[0]||'');
 var re=/(\d[\d.]*(?:,\d{1,2})?)\s*TL(?!\s*\/)/g,m,p=0;
 while((m=re.exec(t)))p=parseFloat(m[1].replace(/\./g,'').replace(',','.'));
 if(n&&p>0)out.push({n:n,p:p,s:/Ücretsiz Kargo/.test(t)?'Ücretsiz kargo':''});
}
return out.length+'\u0001'+JSON.stringify(out);
"""

/** Siteyi uygulama içinde açar: adres seçme (çerez kalır, arkadaki tarama da o adresi kullanır) ve kartla ödeme burada. */
@Composable
fun SiteDialog(url: String, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding()) {
                TextButton(onClick = onClose) { Text("← " + tr("Geri")) }
                AndroidView(factory = { c ->
                    WebView(c).also { w ->
                        setup(w)
                        w.webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                                request.url.scheme != "https" && request.url.scheme != "http"
                        }
                        w.loadUrl(url)
                    }
                }, modifier = Modifier.fillMaxWidth().weight(1f), onRelease = { CookieManager.getInstance().flush(); it.destroy() })
            }
        }
    }
}
