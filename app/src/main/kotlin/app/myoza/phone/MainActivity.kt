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
    private val pendingChat = MutableStateFlow<String?>(null)
    private val pendingRoute = MutableStateFlow<String?>(null)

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
                    val account = container.accounts.active
                    var restoring by remember { mutableStateOf(account?.cloud == true && container.accounts.needsRestore) }
                    when {
                        // Nobody signed in on this phone: sign up / sign in first.
                        account == null -> app.myoza.phone.ui.account.AuthFlow()
                        // Signed in to an existing account on a new phone: bring its data down once.
                        restoring -> app.myoza.phone.ui.account.RestoreScreen(onDone = { restoring = false })
                        else -> {
                            val report by pendingReport.collectAsState()
                            val chat by pendingChat.collectAsState()
                            val route by pendingRoute.collectAsState()
                            MyozaRoot(settings = s, openReportId = report, onReportOpened = { pendingReport.value = null }, openChat = chat, onChatOpened = { pendingChat.value = null }, openRoute = route, onRouteOpened = { pendingRoute.value = null })
                        }
                    }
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
        intent?.getStringExtra(EXTRA_REPORT_ID)?.let { pendingReport.value = it }
        intent?.getStringExtra(EXTRA_CHAT_THREAD)?.let { pendingChat.value = it }
        intent?.getStringExtra(EXTRA_ROUTE)?.let { pendingRoute.value = it }
        // Share links: only the token is taken from the URL, and only if it has the exact expected shape.
        intent?.data?.takeIf { it.scheme == "https" && it.host == "myoza.app" }?.path?.removePrefix("/s/")?.trim('/')
            ?.takeIf { app.myoza.phone.content.Sharing.TOKEN.matches(it) }?.let { pendingRoute.value = app.myoza.phone.ui.Routes.shared(it) }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app is a natural moment to back up; WorkManager waits for a connection.
        val c = (application as MyozaApp).container
        if (c.accounts.active?.cloud == true) app.myoza.phone.account.CloudSyncWorker.request(this, 10)
    }

    private fun applyLocale(s: AppSettings) {
        if (Build.VERSION.SDK_INT >= 33) {
            val lm = getSystemService(LocaleManager::class.java)
            val target = if (s.uiLanguage == "system") LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(s.uiLanguage)
            if (lm.applicationLocales != target) lm.applicationLocales = target
        }
    }

    companion object {
        const val EXTRA_REPORT_ID = "report_id"
        const val EXTRA_CHAT_THREAD = "chat_thread"
        /** Only internal, fixed routes (notifications built by the app itself). */
        const val EXTRA_ROUTE = "route"
    }
}
