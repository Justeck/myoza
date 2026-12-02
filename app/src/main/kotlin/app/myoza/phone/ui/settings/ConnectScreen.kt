package app.myoza.phone.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.domain.connect.MyozaBundle
import app.myoza.domain.connect.MyozaConnect
import app.myoza.domain.connect.ParsedImport
import app.myoza.phone.R
import app.myoza.phone.content.ConnectImport
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Myoza Connect: import a .myoza file or pasted assistant reply into My library; export the library. */
@Composable
fun ConnectScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var bundle by remember { mutableStateOf<MyozaBundle?>(null) }
    var issues by remember { mutableStateOf<List<String>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var useProgramme by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<String?>(null) }

    fun parse(raw: String) {
        done = null
        when (val r = MyozaConnect.parse(raw)) {
            is ParsedImport.Bundle -> { bundle = r.bundle; error = null; issues = r.validation?.issues?.map { it.message } ?: emptyList() }
            is ParsedImport.Failure -> { bundle = null; error = ctx.getString(R.string.connect_not_myoza) }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val raw = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().take(2_000_000).toByteArray().decodeToString() } }.getOrNull() }
            if (raw == null) error = ctx.getString(R.string.connect_not_myoza) else parse(raw)
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(MyozaBundle.MIME)) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val json = ConnectImport.exportLibrary(c)
            withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } }
            done = ctx.getString(R.string.connect_exported)
        }
    }

    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.connect_title), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(stringResource(R.string.connect_body), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            item { SettingRow(stringResource(R.string.connect_open_file), null, icon = Icons.Rounded.FileOpen, onClick = { open.launch(arrayOf("*/*")) }) }
            item {
                OutlinedTextField(text, { text = it.take(200_000) }, label = { Text(stringResource(R.string.connect_paste)) }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 6)
                TextButton(onClick = { parse(text) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.connect_check), color = rm.accent) }
            }
            error?.let { item { Text(it, style = MaterialTheme.typography.bodySmall, color = rm.warning) } }
            bundle?.let { b ->
                item {
                    RmCard {
                        Overline(stringResource(R.string.connect_preview))
                        if (b.title.isNotBlank()) Text(b.title, style = MaterialTheme.typography.titleMedium, color = rm.textPrimary)
                        listOf(R.string.kind_workouts to b.workouts.size, R.string.kind_exercises to b.exercises.size, R.string.kind_recipes to b.recipes.size,
                            R.string.kind_foods to b.foods.size, R.string.kind_meals to b.meals.size, R.string.kind_meal_plans to b.mealPlans.size,
                            R.string.kind_supplements to b.supplements.size, R.string.kind_programmes to (if (b.programme != null) 1 else 0))
                            .filter { it.second > 0 }
                            .forEach { (label, count) -> Text("${stringResource(label)}: $count", style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
                        issues.take(5).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = rm.warning) }
                        if (b.programme != null) SettingRow(stringResource(R.string.connect_use_programme), null, trailing = { RmSwitch(useProgramme) { useProgramme = it } })
                        PrimaryButton(stringResource(R.string.connect_import), {
                            scope.launch {
                                val r = ConnectImport.apply(c, b, useProgramme)
                                done = ctx.getString(R.string.connect_imported, r.imported) + (if (r.programmeApplied == false) " " + ctx.getString(R.string.shared_programme_invalid) else "")
                                bundle = null; text = ""
                            }
                        }, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = b.contentCount > 0 || b.programme != null)
                    }
                }
            }
            done?.let { item { Text(it, style = MaterialTheme.typography.bodyMedium, color = rm.accent) } }
            item { SettingRow(stringResource(R.string.connect_export), stringResource(R.string.connect_export_sub), icon = Icons.Rounded.IosShare, onClick = { export.launch("myoza-library.myoza") }) }
        }
    }
}
