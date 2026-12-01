package app.myoza.wear

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import app.myoza.designsystem.MyozaThemes
import app.myoza.wear.ui.WearRoot
import app.myoza.wear.ui.WearTheme
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope

class MainActivity : ComponentActivity() {
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = (application as WearApp).container
        val needed = buildList {
            if (Build.VERSION.SDK_INT >= 36) add("android.permission.health.READ_HEART_RATE") else add(Manifest.permission.BODY_SENSORS)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { ContextCompat.checkSelfPermission(this, it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (needed.isNotEmpty()) permissions.launch(needed.toTypedArray())
        lifecycleScope.launch { c.refreshFromDataLayer() }
        setContent {
            val themeId by c.today.map { it?.settings?.themeId }.collectAsState(initial = null)
            WearTheme(MyozaThemes.byId(themeId)) {
                WearRoot(onStartService = { ContextCompat.startForegroundService(this, Intent(this, WatchWorkoutService::class.java)) })
            }
        }
    }
}
