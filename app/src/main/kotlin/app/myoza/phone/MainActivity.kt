package app.myoza.phone

import android.app.LocaleManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.lifecycleScope
import app.myoza.data.settings.AppSettings
import app.myoza.designsystem.MyozaThemes
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.MyozaRoot
import app.myoza.phone.ui.theme.MyozaTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pendingReport = MutableStateFlow<String?>(null)
    private val pendingImport = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val container = (application as MyozaApp).container
        var ready = false
        splash.setKeepOnScreenCondition { !ready }
        handleIntent(intent)
        setContent {
            val settings by container.settings.settings.collectAsState(initial = null)
            val s = settings
            if (s == null) {
                // Always draw a frame (black) so no system starting window can linger over the activity.
                Box(Modifier.fillMaxSize().background(Color.Black))
                return@setContent
            }
            SideEffect { ready = true }
            val palette = MyozaThemes.byId(s.themeId)
            LaunchedEffect(s.themeId) {
                val bar = if (palette.isDark) SystemBarStyle.dark(palette.background.toArgb()) else SystemBarStyle.light(palette.background.toArgb(), palette.textPrimary.toArgb())
                enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
            }
            LaunchedEffect(s.uiLanguage) { applyLocale(s) }
            CompositionLocalProvider(LocalContainer provides container) {
                MyozaTheme(palette) {
                    val report by pendingReport.collectAsState()
                    val import by pendingImport.collectAsState()
                    MyozaRoot(
                        settings = s,
                        openReportId = report, onReportOpened = { pendingReport.value = null },
                        importText = import, onImportHandled = { pendingImport.value = null },
                    )
                }
            }
        }
        lifecycleScope.launch { runCatching { container.healthManager.sync(7) }; container.reportService.retryPending() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        intent.getStringExtra(EXTRA_REPORT_ID)?.let { pendingReport.value = it }
        // Myoza Connect: shared text or opened .myoza/.json file
        when (intent.action) {
            Intent.ACTION_SEND -> {
                intent.getStringExtra(Intent.EXTRA_TEXT)?.let { pendingImport.value = it }
                (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java) else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM))
                    ?.let { uri -> readUri(uri)?.let { pendingImport.value = it } }
            }
            Intent.ACTION_VIEW -> intent.data?.let { uri -> readUri(uri)?.let { pendingImport.value = it } }
            ACTION_IMPORT -> intent.getStringExtra("file")?.let { name ->
                // Files dropped by the local MCP bridge / adb into the app's own inbox folder.
                val f = java.io.File(getExternalFilesDir("inbox"), java.io.File(name).name)
                if (f.exists() && f.length() < 2_000_000) pendingImport.value = f.readText()
            }
        }
    }

    private fun readUri(uri: android.net.Uri): String? = runCatching {
        contentResolver.openInputStream(uri)?.use { it.readBytes().take(2_000_000).toByteArray().toString(Charsets.UTF_8) }
    }.getOrNull()

    private fun applyLocale(s: AppSettings) {
        if (Build.VERSION.SDK_INT >= 33) {
            val lm = getSystemService(LocaleManager::class.java)
            val target = if (s.uiLanguage == "system") LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(s.uiLanguage)
            if (lm.applicationLocales != target) lm.applicationLocales = target
        }
    }

    companion object {
        const val EXTRA_REPORT_ID = "report_id"
        const val ACTION_IMPORT = "app.myoza.IMPORT"
    }
}
