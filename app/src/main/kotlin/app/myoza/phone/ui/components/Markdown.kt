package app.myoza.phone.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.myoza.phone.ui.theme.rm

/** Minimal, safe Markdown renderer for AI reports: headings, bullets, numbered lists, **bold**. */
@Composable
fun MarkdownText(md: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        md.lines().forEach { raw ->
            val line = raw.trimEnd()
            when {
                line.isBlank() -> Spacer(Modifier.height(2.dp))
                line.startsWith("### ") -> Text(inline(line.drop(4)), style = MaterialTheme.typography.titleSmall, color = rm.textPrimary)
                line.startsWith("## ") -> Text(inline(line.drop(3)), style = MaterialTheme.typography.titleMedium, color = rm.textPrimary, modifier = Modifier.padding(top = 6.dp))
                line.startsWith("# ") -> Text(inline(line.drop(2)), style = MaterialTheme.typography.titleLarge, color = rm.textPrimary, modifier = Modifier.padding(top = 6.dp))
                line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") -> Row {
                    Text("•", color = rm.accent, modifier = Modifier.width(16.dp))
                    Text(inline(line.trimStart().drop(2)), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
                }
                Regex("^\\s*\\d+[.)] ").containsMatchIn(line) -> Row {
                    val n = line.trimStart().substringBefore(' ')
                    Text(n, color = rm.accent, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(24.dp))
                    Text(inline(line.trimStart().substringAfter(' ')), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
                }
                else -> Text(inline(line), style = MaterialTheme.typography.bodyMedium, color = rm.textSecondary)
            }
        }
    }
}

private fun inline(s: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < s.length) {
        val start = s.indexOf("**", i)
        if (start < 0) { append(s.substring(i)); break }
        val end = s.indexOf("**", start + 2)
        if (end < 0) { append(s.substring(i)); break }
        append(s.substring(i, start))
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(s.substring(start + 2, end)) }
        i = end + 2
    }
}
