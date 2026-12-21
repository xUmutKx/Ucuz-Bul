package com.umutk.ucuzbul

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

val Scheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0D0D0D),
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF151515),
    surfaceContainerHighest = Color(0xFF181818),
    surfaceTint = Color.Black,
    background = Color.Black,
    onBackground = Color(0xFFE6E6E6),
    surface = Color.Black,
    onSurface = Color(0xFFE6E6E6),
    surfaceVariant = Color(0xFF141414),
    onSurfaceVariant = Color(0xFFB0B0B0),
    secondaryContainer = Color(0xFF2A2A2A),
    onSecondaryContainer = Color.White,
    outline = Color(0xFF3A3A3A),
)

class MainActivity : ComponentActivity() {
    val open = mutableStateOf<String?>(null)
    private val perm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    fun askNotif() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) perm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        LANG = getSharedPreferences("u", MODE_PRIVATE).getString("lang", LANG) ?: LANG
        APP = applicationContext
        CACHE = java.io.File(cacheDir, "http").also { it.mkdirs() }
        TTL_MIN = getSharedPreferences("u", MODE_PRIVATE).getLong("ttl", 30L)
        open.value = intent.getStringExtra("url")
        val req = PeriodicWorkRequest.Builder(CheckWorker::class.java, 3, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("chk", ExistingPeriodicWorkPolicy.KEEP, req)
        setContent {
            MaterialTheme(colorScheme = Scheme) {
                Surface(Modifier.fillMaxSize(), color = Scheme.background) { App(open) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("url")?.let { open.value = it }
    }
}
