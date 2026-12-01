package app.myoza.phone.ui.feedback

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.myoza.phone.R
import app.myoza.phone.feedback.FeedbackService
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun FeedbackScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("IDEA") }
    var items by remember { mutableStateOf<List<FeedbackService.Item>>(emptyList()) }
    var sent by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { items = FeedbackService.items(c); delay(3000) } }
    Scaffold(containerColor = rm.background, topBar = { RmTopBar(stringResource(R.string.send_feedback), onBack = { nav.popBackStack() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(stringResource(R.string.feedback_intro), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("IDEA" to R.string.fb_idea, "PROBLEM" to R.string.fb_problem, "OTHER" to R.string.fb_other).forEach { (k, r) -> SelectPill(stringResource(r), category == k, { category = k }) }
                }
            }
            item {
                OutlinedTextField(text, { text = it.take(4000); sent = false }, placeholder = { Text(stringResource(R.string.feedback_hint)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp), shape = RoundedCornerShape(16.dp))
            }
            item {
                PrimaryButton(stringResource(R.string.send), {
                    val t = text.trim(); if (t.isEmpty()) return@PrimaryButton
                    scope.launch { c.scope.async { FeedbackService.submit(c, t, category) }.await(); text = ""; sent = true; items = FeedbackService.items(c) }
                }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Send, enabled = text.isNotBlank())
                if (sent) Text(stringResource(R.string.feedback_thanks), style = MaterialTheme.typography.bodyMedium, color = rm.success, modifier = Modifier.padding(top = 8.dp))
            }
            if (items.isNotEmpty()) item { SectionHeader(stringResource(R.string.your_feedback)) }
            items(items, key = { it.id }) { i ->
                RmCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(when (i.status) { "SENT" -> Icons.Rounded.CloudDone; "LOCAL_ONLY" -> Icons.Rounded.PhoneAndroid; else -> Icons.Rounded.Schedule }, null,
                            tint = if (i.status == "SENT") rm.success else rm.textTertiary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(when (i.status) { "SENT" -> R.string.fb_sent; "LOCAL_ONLY" -> R.string.fb_local; else -> R.string.fb_waiting }) + " · " +
                            Instant.ofEpochMilli(i.createdAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                            style = MaterialTheme.typography.labelSmall, color = rm.textTertiary, modifier = Modifier.weight(1f))
                        if (i.status == "LOCAL_ONLY") TextButton(onClick = {
                            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Myoza feedback").putExtra(Intent.EXTRA_TEXT, i.text + (i.prompt?.let { "\n\n---\n$it" } ?: "")), null))
                        }) { Text(stringResource(R.string.share), color = rm.accent) }
                    }
                    Text(i.text, style = MaterialTheme.typography.bodyMedium, color = rm.textPrimary, maxLines = 4)
                }
            }
        }
    }
}
