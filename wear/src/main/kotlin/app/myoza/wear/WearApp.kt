package app.myoza.wear

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import app.myoza.data.db.MyozaDatabase
import app.myoza.data.repo.KvStore
import app.myoza.data.repo.SessionRepository
import app.myoza.domain.MyozaWireJson
import app.myoza.domain.session.Origin
import app.myoza.sync.TodayPayload
import app.myoza.sync.WearPaths
import app.myoza.sync.WearSync
import app.myoza.sync.WorkoutController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Watch-side container: its own local database, so workouts continue when the phone is unreachable. */
class WearContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = MyozaDatabase.build(app, "myoza-wear.db")
    val kv = KvStore(db.kv())
    val sessions = SessionRepository(db.sessions())
    val sync = WearSync(app)
    val workout = WorkoutController(sessions, sync, Origin.WATCH, scope)
    val sensors = SensorHub(app, this)

    val today: Flow<TodayPayload?> = kv.observe(KEY_TODAY, TodayPayload.serializer())
    suspend fun saveToday(p: TodayPayload) = kv.put(KEY_TODAY, TodayPayload.serializer(), p)
    suspend fun todayNow(): TodayPayload? = kv.get(KEY_TODAY, TodayPayload.serializer())

    suspend fun refreshFromDataLayer() {
        sync.readToday()?.let { saveToday(it) }
        runCatching { workout.reconcile() }
    }

    /** Pings the phone with this watch app's version so each side can tell when the other needs an update. */
    suspend fun pingPhone() = sync.sendMessage(WearPaths.PING, app.myoza.domain.MyozaWireJson.encodeToString(app.myoza.sync.PeerInfo.serializer(),
        app.myoza.sync.PeerInfo(WearPaths.PROTOCOL_VERSION, WearPaths.MIN_PEER_PROTOCOL, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME,
            app.myoza.domain.compat.Compat.DATA_VERSION)).toByteArray(), WearPaths.CAP_PHONE)

    companion object { const val KEY_TODAY = "today" }
}

class WearApp : Application() {
    lateinit var container: WearContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Parsed off the main thread (a few hundred ms on slow devices); screens observe ExerciseCatalog.revision.
        Thread { runCatching { assets.open("repdb/catalog.json").bufferedReader().use { app.myoza.domain.model.CatalogLoader.install(it.readText()) } } }.apply { name = "catalog"; start() }
        container = WearContainer(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_workout), NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null) },
        )
        container.scope.launch {
            container.refreshFromDataLayer()
            container.pingPhone()
        }
    }

    companion object { const val CHANNEL = "workout" }
}

@Suppress("unused") private val json = MyozaWireJson
