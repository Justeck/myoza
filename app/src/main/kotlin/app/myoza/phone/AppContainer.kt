package app.myoza.phone

import android.content.Context
import app.myoza.data.backup.BackupManager
import app.myoza.data.db.MyozaDatabase
import app.myoza.data.repo.*
import app.myoza.domain.session.Origin
import app.myoza.phone.ai.AiService
import app.myoza.phone.ai.KeyStore
import app.myoza.phone.ai.ReportService
import app.myoza.phone.health.HealthManager
import app.myoza.phone.i18n.ExerciseTexts
import app.myoza.phone.workout.TodayPlanner
import app.myoza.sync.WearSync
import app.myoza.sync.WorkoutController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency container. Kept deliberately simple (no DI framework) so that the wiring is
 * obvious to future maintainers and AI agents: every long-lived object is created here once.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Signed-in account; decides which database file this process uses (one per account). */
    val accounts = app.myoza.phone.account.Accounts(appContext)
    val db: MyozaDatabase = MyozaDatabase.build(appContext, accounts.databaseName())
    val kv = KvStore(db.kv())
    val settings = SettingsRepository(kv)
    val profiles = ProfileRepository(kv)
    val programmes = ProgrammeRepository(db.programmes(), profiles)
    val sessions = SessionRepository(db.sessions())
    val machines = MachineRepository(db.machines())
    val body = BodyRepository(db.body())
    val reports = ReportRepository(db.reports())
    val health = HealthRepository(db.health())
    val library = app.myoza.data.repo.LibraryRepository(db.library())
    val food = app.myoza.data.repo.FoodRepository(db.food())
    val backup = BackupManager(db, BuildConfig.VERSION_NAME)

    val wearSync = WearSync(appContext)
    val workout = WorkoutController(sessions, wearSync, Origin.PHONE, scope)
    val texts = ExerciseTexts(appContext)
    val keyStore = KeyStore(appContext, kv)
    val ai = AiService(this)
    val models = app.myoza.phone.ai.ModelCatalog(this)
    val reportService = ReportService(this)
    val healthManager = HealthManager(this)
    val today = TodayPlanner(this)
    val nutrition = app.myoza.phone.nutrition.NutritionService(this)
    val recipePacks = app.myoza.phone.nutrition.RecipePacks(appContext)
    val supplements = app.myoza.phone.nutrition.Supplements(this)
    val recipeImport = app.myoza.phone.nutrition.RecipeImport(this)
    val foodModules = app.myoza.phone.nutrition.FoodModules(this)
    val official = app.myoza.phone.content.OfficialContent(this)
    val meals = app.myoza.phone.nutrition.MealRecognition(this)
}
