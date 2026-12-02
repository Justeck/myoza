package app.myoza.phone.compat

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.myoza.domain.MyozaJson
import app.myoza.domain.compat.decodeLenient
import app.myoza.phone.AppContainer
import app.myoza.phone.BuildConfig
import app.myoza.phone.account.Cloud
import app.myoza.phone.account.MyozaApi
import app.myoza.sync.PeerInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable

/**
 * Keeps different Myoza versions working together and tells the user when one of their installs needs an update:
 * the server's minimum/latest build, cloud data written by a newer version, and a phone/watch version mismatch.
 * Nothing here ever blocks local use of the app.
 */
object AppUpdate {
    @Serializable data class ServerConfig(val minBuild: Int = 0, val latestBuild: Int = 0, val latestVersion: String? = null, val fetchedAt: Long = 0)

    enum class Kind { APP_REQUIRED, CLOUD_NEWER, WATCH_OUTDATED, PHONE_OUTDATED_FOR_WATCH, APP_AVAILABLE }
    data class Notice(val kind: Kind, val detail: String? = null)

    private const val K_CONFIG = "compat.serverConfig"
    private const val K_DISMISSED = "compat.dismissedBuild"
    const val K_WATCH = "compat.watchInfo"

    /** Set when the server answered 426 (this build is below the supported minimum). */
    val required = MutableStateFlow(false)

    suspend fun refresh(c: AppContainer, maxAgeMs: Long = 12 * 3_600_000L): ServerConfig? {
        val cached = c.kv.get(K_CONFIG, ServerConfig.serializer())
        if (cached != null && System.currentTimeMillis() - cached.fetchedAt < maxAgeMs) return cached
        return runCatching {
            val cfg = MyozaJson.decodeLenient(ServerConfig.serializer(), MyozaApi.call("GET", "/v1/config", auth = false).toString())
                .copy(fetchedAt = System.currentTimeMillis())
            c.kv.put(K_CONFIG, ServerConfig.serializer(), cfg)
            required.value = BuildConfig.VERSION_CODE < cfg.minBuild
            cfg
        }.getOrNull() ?: cached
    }

    /** The most important notice to show, or null. */
    suspend fun notice(c: AppContainer): Notice? {
        val cfg = c.kv.get(K_CONFIG, ServerConfig.serializer())
        val build = BuildConfig.VERSION_CODE
        if (required.value || (cfg != null && build < cfg.minBuild)) return Notice(Kind.APP_REQUIRED)
        c.kv.getString(Cloud.K_CLOUD_NEWER)?.takeIf { it.isNotBlank() }?.let { return Notice(Kind.CLOUD_NEWER, it) }
        c.kv.get(K_WATCH, PeerInfo.serializer())?.let { w ->
            if (w.requiresUpdateOfPeer()) return Notice(Kind.WATCH_OUTDATED)
            if (w.requiresUpdateOfMe() || (w.dataVersion > app.myoza.domain.compat.Compat.DATA_VERSION)) return Notice(Kind.PHONE_OUTDATED_FOR_WATCH)
        }
        if (cfg != null && build < cfg.latestBuild && (c.kv.getString(K_DISMISSED)?.toIntOrNull() ?: 0) < cfg.latestBuild)
            return Notice(Kind.APP_AVAILABLE, cfg.latestVersion)
        return null
    }

    suspend fun dismissAvailable(c: AppContainer) {
        c.kv.get(K_CONFIG, ServerConfig.serializer())?.let { c.kv.putString(K_DISMISSED, it.latestBuild.toString()) }
    }

    /** Versions for Settings › About. */
    suspend fun watchInfo(c: AppContainer): PeerInfo? = c.kv.get(K_WATCH, PeerInfo.serializer())

    fun openStore(ctx: Context) {
        val pkg = "app.myoza"
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
