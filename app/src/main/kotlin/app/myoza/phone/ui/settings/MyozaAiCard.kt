package app.myoza.phone.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.myoza.phone.BuildConfig
import app.myoza.phone.R
import app.myoza.phone.account.MyozaApi
import app.myoza.phone.ui.LocalContainer
import app.myoza.phone.ui.components.*
import app.myoza.phone.ui.theme.rm
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/** Typical provider cost of one meal-photo analysis on the balanced model (EUR), used to show "about N photos left". */
private const val TYPICAL_PHOTO_EUR = 0.010

/**
 * Managed AI ("Myoza AI"): plan, allowance left this month (plain bar + "about N meal photos"), top-ups at cost,
 * and the honest alternatives when it runs out (switch to your own key, wait for renewal, keep using free features).
 * Store billing is not live yet: debug builds offer sandbox purchases against the development server.
 */
@Composable
fun MyozaAiCard() {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var me by remember { mutableStateOf<MyozaApi.Me?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val cloud = c.accounts.active?.cloud == true
    LaunchedEffect(cloud) { if (cloud) runCatching { me = MyozaApi.me() }.onFailure { error = it.message } }
    RmCard(highlight = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = rm.accent)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.myoza_ai), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.weight(1f))
            me?.let { Pill(if (it.plan == "MANAGED") stringResource(R.string.plan_active) else stringResource(R.string.plan_free)) }
        }
        if (!cloud) {
            Text(stringResource(R.string.myoza_ai_needs_account), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, modifier = Modifier.padding(top = 6.dp))
            return@RmCard
        }
        val m = me
        val offer = m?.offer
        Text(
            offer?.let { stringResource(R.string.myoza_ai_offer_x, fmtEur(it.subscriptionPriceEur)) } ?: stringResource(R.string.myoza_ai_desc),
            style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary, modifier = Modifier.padding(top = 6.dp),
        )
        if (m != null && m.buckets.isNotEmpty()) {
            val total = m.buckets.sumOf { it.totalEur }.coerceAtLeast(0.0001)
            val left = m.remainingEur
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress = { (left / total).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = rm.accent, trackColor = rm.surfaceHigh)
            Text(stringResource(R.string.allowance_left_x, (left / total * 100).roundToInt(), (left / TYPICAL_PHOTO_EUR).roundToInt()), style = MaterialTheme.typography.bodySmall, color = rm.textSecondary, modifier = Modifier.padding(top = 6.dp))
            m.buckets.firstOrNull { it.kind == "SUBSCRIPTION" }?.periodEnd?.let { end ->
                Text(stringResource(R.string.renews_x, java.time.Instant.ofEpochMilli(end).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary)
            }
            if (left < total * 0.1) Text(stringResource(R.string.allowance_low_options), style = MaterialTheme.typography.bodySmall, color = rm.warning, modifier = Modifier.padding(top = 6.dp))
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = rm.warning, modifier = Modifier.padding(top = 6.dp)) }
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.store_billing_soon), style = MaterialTheme.typography.labelSmall, color = rm.textTertiary)
        if (BuildConfig.DEBUG) {
            // Development only: simulated store purchases verified by the dev server (refused in production).
            Spacer(Modifier.height(8.dp))
            Overline(stringResource(R.string.sandbox_purchases))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("myoza_ai_monthly" to "€3.99 / month", "credits_199" to "+ €1.99", "credits_499" to "+ €4.99").forEach { (product, label) ->
                    AssistChip(enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            runCatching { me = MyozaApi.verifyPurchase("SANDBOX", product, "sandbox-" + java.util.UUID.randomUUID(), Locale.getDefault().country) }
                                .onFailure { error = it.message }
                            busy = false
                        }
                    }, label = { Text(label) })
                }
            }
        }
    }
}

private fun fmtEur(v: Double) = "€" + String.format(Locale.US, "%.2f", v)
