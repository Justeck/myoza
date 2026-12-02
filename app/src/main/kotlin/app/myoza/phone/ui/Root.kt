package app.myoza.phone.ui

import kotlinx.coroutines.flow.first
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.myoza.data.settings.AppSettings
import app.myoza.phone.AppContainer
import app.myoza.phone.R
import app.myoza.phone.ui.body.BodyScreen
import app.myoza.phone.ui.body.WeighInScreen
import app.myoza.phone.ui.coach.*
import app.myoza.phone.ui.library.ExerciseDetailScreen
import app.myoza.phone.ui.library.LibraryScreen
import app.myoza.phone.ui.library.MachineEditScreen
import app.myoza.phone.ui.onboarding.OnboardingScreen
import app.myoza.phone.ui.progress.ExerciseHistoryScreen
import app.myoza.phone.ui.progress.ProgressScreen
import app.myoza.phone.ui.progress.SessionDetailScreen
import app.myoza.phone.ui.settings.*
import app.myoza.phone.ui.theme.rm
import app.myoza.phone.ui.today.TodayScreen
import app.myoza.phone.ui.workout.PreWorkoutScreen
import app.myoza.phone.ui.workout.WorkoutScreen

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("No container") }

object Routes {
    const val TODAY = "today"; const val PROGRESS = "progress"; const val LIBRARY = "library"; const val COACH = "coach"
    const val SETTINGS = "settings"; const val WORKOUT = "workout"; const val ONBOARDING = "onboarding"
    const val BODY = "body"; const val WEIGH_IN = "weighin?session={session}"; const val PROGRAMME = "programme"
    const val AI = "settings/ai"; const val APPEARANCE = "settings/appearance"; const val DATA = "settings/data"; const val HEALTH = "settings/health"
    const val REMINDERS = "settings/reminders"; const val ABOUT = "settings/about"; const val DEV = "settings/dev"; const val GYM = "gym"
    const val ACCOUNT = "settings/account"; const val FEEDBACK = "feedback"; const val PLAN_IMPORT = "plan/import"
    fun preWorkout(date: String, workoutId: String) = "prework/$date/$workoutId"
    fun report(id: String) = "report/$id"
    fun exercise(id: String) = "exercise/$id"
    fun customExercise(name: String = "", edit: String = "") = "exercise-new?name=${android.net.Uri.encode(name)}&edit=$edit"
    const val CREDITS = "settings/credits"
    const val FOOD = "food"; const val NUTRITION_SETTINGS = "food/settings"; const val MY_LIBRARY = "mine"
    fun logFood(meal: String = "", day: String = "") = "food/log?meal=$meal&day=$day"
    const val RECIPES = "recipes"; const val SUPPLEMENTS = "supplements"
    /** Routes a notification may open (never taken from outside input). */
    val DEEP_LINKABLE = setOf(NUTRITION_SETTINGS, FOOD, SUPPLEMENTS, RECIPES, MEAL_PLAN, CONNECT, CYCLE)
    const val SHARED = "shared/{token}"
    const val LIBRARY_ITEM = "mine/{id}"
    const val MEAL_PLAN = "plan"
    const val CYCLE = "cycle"
    const val CONNECT = "settings/connect"
    fun libraryItem(id: String) = "mine/$id"
    fun shared(token: String) = "shared/$token"
    fun isDeepLinkable(route: String) = route in DEEP_LINKABLE || Regex("shared/[A-Za-z0-9_-]{22}").matches(route)
    fun recipe(id: String, servings: Double? = null) = "recipe/$id?servings=${servings ?: ""}"
    fun editRecipe(id: String = "") = "recipe-edit?id=$id"
    fun machine(id: String?, exerciseId: String) = "machine?id=${id ?: ""}&exercise=$exerciseId"
    fun session(id: String) = "session/$id"
    fun history(exerciseId: String) = "history/$exerciseId"
    fun chat(thread: String) = "chat/$thread"
    fun weighIn(sessionId: String? = null) = "weighin?session=${sessionId ?: ""}"
}

private data class Tab(val route: String, val label: Int, val icon: ImageVector)
private val tabs = listOf(
    Tab(Routes.TODAY, R.string.tab_today, Icons.Rounded.Today),
    Tab(Routes.FOOD, R.string.tab_food, Icons.Rounded.Restaurant),
    Tab(Routes.PROGRESS, R.string.tab_progress, Icons.Rounded.Insights),
    Tab(Routes.LIBRARY, R.string.tab_library, Icons.Rounded.FitnessCenter),
    Tab(Routes.COACH, R.string.tab_coach, Icons.Rounded.AutoAwesome),
)

@Composable
fun MyozaRoot(settings: AppSettings, openReportId: String?, onReportOpened: () -> Unit, openChat: String? = null, onChatOpened: () -> Unit = {}, openRoute: String? = null, onRouteOpened: () -> Unit = {}) {
    val nav = rememberNavController()
    val c = LocalContainer.current
    val active by c.workout.active.collectAsState(initial = null)
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val start = if (settings.onboardingComplete) Routes.TODAY else Routes.ONBOARDING

    // Deep links can arrive before the NavHost has its graph (cold start from a notification or share link): wait for it.
    suspend fun graphReady() { snapshotFlow { entry }.first { it != null } }
    LaunchedEffect(openReportId) { openReportId?.let { graphReady(); nav.navigate(Routes.report(it)); onReportOpened() } }
    LaunchedEffect(openChat) { openChat?.let { graphReady(); nav.navigate(Routes.chat(it)); onChatOpened() } }
    LaunchedEffect(openRoute) { openRoute?.let { r -> graphReady(); if (Routes.isDeepLinkable(r)) nav.navigate(r); onRouteOpened() } }

    Scaffold(
        containerColor = rm.background,
        bottomBar = {
            if (route in tabs.map { it.route }) {
                NavigationBar(containerColor = rm.surface, tonalElevation = 0.dp) {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = { nav.navigate(t.route) { popUpTo(Routes.TODAY) { saveState = true }; launchSingleTop = true; restoreState = true } },
                            icon = { Icon(t.icon, null) }, label = { Text(stringResource(t.label)) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = rm.accent, selectedTextColor = rm.textPrimary, indicatorColor = rm.accentDim, unselectedIconColor = rm.textTertiary, unselectedTextColor = rm.textTertiary),
                        )
                    }
                }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().background(rm.background).padding(bottom = pad.calculateBottomPadding())) {
            AppNav(nav, start)
            // A live workout always takes priority: one tap brings you back.
            if (active != null && route in tabs.map { it.route } && route != Routes.TODAY) {
                ResumeWorkoutBar(onClick = { nav.navigate(Routes.WORKOUT) { launchSingleTop = true } }, modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(12.dp))
            }
        }
    }
}

/** Full length of the predictive-back timeline (the release finishes whatever is left of it). */
private const val BACK_MS = 260

@Composable
private fun AppNav(nav: NavHostController, start: String) {
    val enter = fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 12 }
    val exit = fadeOut(tween(160))
    NavHost(
        nav, startDestination = start, enterTransition = { enter }, exitTransition = { exit },
        popEnterTransition = { fadeIn(tween(200)) }, popExitTransition = { fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { it / 12 } },
        // Predictive back: while dragging, the page eases down a little; on release the same curve continues,
        // shrinking and fading it all the way out (no pause at 90%). The gesture scrubs this timeline.
        predictivePopEnterTransition = { _ -> fadeIn(keyframes { durationMillis = BACK_MS; 0.75f at BACK_MS / 2 }, initialAlpha = 0.45f) + scaleIn(keyframes { durationMillis = BACK_MS; 0.97f at BACK_MS / 2 }, initialScale = 0.94f) },
        predictivePopExitTransition = { _ -> scaleOut(keyframes { durationMillis = BACK_MS; 0.86f at BACK_MS / 2 using FastOutLinearInEasing }, targetScale = 0f) + fadeOut(keyframes { durationMillis = BACK_MS; 0.92f at BACK_MS / 2 }) },
    ) {
        composable(Routes.ONBOARDING) { OnboardingScreen(onDone = { nav.navigate(Routes.TODAY) { popUpTo(0) } }) }
        composable(Routes.TODAY) { TodayScreen(nav) }
        composable(Routes.PROGRESS) { ProgressScreen(nav) }
        composable(Routes.LIBRARY) { LibraryScreen(nav) }
        composable(Routes.COACH) { CoachScreen(nav) }
        composable(Routes.SETTINGS) { SettingsScreen(nav) }
        composable(Routes.WORKOUT) { WorkoutScreen(nav) }
        composable("prework/{date}/{workoutId}") { e -> PreWorkoutScreen(nav, e.arguments?.getString("date")!!, e.arguments?.getString("workoutId")!!) }
        composable("report/{id}") { e -> ReportScreen(nav, e.arguments?.getString("id")!!) }
        composable("exercise/{id}") { e -> ExerciseDetailScreen(nav, e.arguments?.getString("id")!!) }
        composable("exercise-new?name={name}&edit={edit}", arguments = listOf(navArgument("name") { type = NavType.StringType; defaultValue = "" }, navArgument("edit") { type = NavType.StringType; defaultValue = "" })) { e ->
            app.myoza.phone.ui.library.CustomExerciseScreen(nav, e.arguments?.getString("name") ?: "", e.arguments?.getString("edit")?.ifBlank { null })
        }
        composable(Routes.CREDITS) { app.myoza.phone.ui.settings.CreditsScreen(nav) }
        composable(Routes.FOOD) { app.myoza.phone.ui.food.FoodScreen(nav) }
        composable(Routes.RECIPES) { app.myoza.phone.ui.food.RecipesScreen(nav) }
        composable(Routes.SUPPLEMENTS) { app.myoza.phone.ui.food.SupplementsScreen(nav) }
        composable("recipe/{id}?servings={servings}", arguments = listOf(navArgument("servings") { type = NavType.StringType; defaultValue = "" })) { e ->
            app.myoza.phone.ui.food.RecipeDetailScreen(nav, e.arguments?.getString("id")!!, e.arguments?.getString("servings")?.toDoubleOrNull())
        }
        composable("recipe-edit?id={id}", arguments = listOf(navArgument("id") { type = NavType.StringType; defaultValue = "" })) { e ->
            app.myoza.phone.ui.food.RecipeEditScreen(nav, e.arguments?.getString("id")?.ifBlank { null })
        }
        composable(Routes.NUTRITION_SETTINGS) { app.myoza.phone.ui.food.NutritionSettingsScreen(nav) }
        composable(Routes.MY_LIBRARY) { app.myoza.phone.ui.library.MyLibraryScreen(nav) }
        composable(Routes.CONNECT) { app.myoza.phone.ui.settings.ConnectScreen(nav) }
        composable(Routes.MEAL_PLAN) { app.myoza.phone.ui.food.MealPlanScreen(nav) }
        composable(Routes.CYCLE) { app.myoza.phone.ui.food.CycleScreen(nav) }
        composable(Routes.LIBRARY_ITEM) { b -> app.myoza.phone.ui.library.LibraryItemScreen(nav, b.arguments?.getString("id").orEmpty()) }
        composable(Routes.SHARED) { b -> app.myoza.phone.ui.library.SharedItemScreen(nav, b.arguments?.getString("token").orEmpty()) }
        composable("food/log?meal={meal}&day={day}", arguments = listOf(navArgument("meal") { type = NavType.StringType; defaultValue = "" }, navArgument("day") { type = NavType.StringType; defaultValue = "" })) { e ->
            app.myoza.phone.ui.food.LogFoodScreen(nav, e.arguments?.getString("meal")?.ifBlank { null }, e.arguments?.getString("day"))
        }
        composable("machine?id={id}&exercise={exercise}", arguments = listOf(navArgument("id") { type = NavType.StringType; defaultValue = "" }, navArgument("exercise") { type = NavType.StringType; defaultValue = "" })) { e ->
            MachineEditScreen(nav, e.arguments?.getString("id")?.ifBlank { null }, e.arguments?.getString("exercise") ?: "")
        }
        composable("session/{id}") { e -> SessionDetailScreen(nav, e.arguments?.getString("id")!!) }
        composable("history/{id}") { e -> ExerciseHistoryScreen(nav, e.arguments?.getString("id")!!) }
        composable("chat/{thread}") { e -> ChatScreen(nav, e.arguments?.getString("thread")!!) }
        composable(Routes.BODY) { BodyScreen(nav) }
        composable(Routes.WEIGH_IN, arguments = listOf(navArgument("session") { type = NavType.StringType; defaultValue = "" })) { e -> WeighInScreen(nav, e.arguments?.getString("session")?.ifBlank { null }) }
        composable(Routes.PROGRAMME) { ProgrammeScreen(nav) }
        composable(Routes.AI) { AiSettingsScreen(nav) }
        composable(Routes.ACCOUNT) { app.myoza.phone.ui.account.AccountScreen(nav) }
        composable(Routes.FEEDBACK) { app.myoza.phone.ui.feedback.FeedbackScreen(nav) }
        composable(Routes.PLAN_IMPORT) { app.myoza.phone.ui.plan.PlanImportScreen(onDone = { nav.popBackStack() }) }
        composable(Routes.APPEARANCE) { AppearanceScreen(nav) }
        composable(Routes.DATA) { DataScreen(nav) }
        composable(Routes.HEALTH) { HealthScreen(nav) }
        composable(Routes.REMINDERS) { RemindersScreen(nav) }
        composable(Routes.ABOUT) { AboutScreen(nav) }
        composable(Routes.DEV) { DeveloperScreen(nav) }
        composable("dev/demos") { DemoGalleryScreen(nav) }
        composable(Routes.GYM) { app.myoza.phone.ui.library.GymScreen(nav) }
    }
}

@Composable
private fun ResumeWorkoutBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalContainer.current
    val s by c.workout.active.collectAsState(initial = null)
    val st = s ?: return
    Surface(onClick = onClick, color = rm.accent, contentColor = rm.onAccent, shape = MaterialTheme.shapes.extraLarge, modifier = modifier.fillMaxWidth().height(56.dp)) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Icon(Icons.Rounded.PlayArrow, null)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.resume_workout, st.plan.workoutName), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("${st.totalCompletedWorkingSets}/${st.totalPlannedWorkingSets}", style = MaterialTheme.typography.titleMedium)
        }
    }
}
