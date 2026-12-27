package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Lightweight Markdown renderer for AI responses (**bold**, headings, bullet points). */
@Composable
fun FormattedAiText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val lines = remember(text) { text.lines() }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        lines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            when {
                trimmed.isEmpty() -> Unit
                trimmed.startsWith("### ") || trimmed.startsWith("## ") || trimmed.startsWith("# ") -> {
                    val clean = trimmed.trimStart('#').trim()
                    Text(
                        text = parseInlineBold(clean),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = color,
                    )
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                    val body = trimmed.drop(2).trim()
                    Row {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = parseInlineBold(body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = color,
                        )
                    }
                }
                else -> {
                    Text(
                        text = parseInlineBold(trimmed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = color,
                    )
                }
            }
        }
    }
}

private fun parseInlineBold(input: String): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    while (cursor < input.length) {
        val start = input.indexOf("**", cursor)
        if (start == -1) {
            append(input.substring(cursor))
            break
        }
        val end = input.indexOf("**", start + 2)
        if (end == -1) {
            append(input.substring(cursor))
            break
        }
        append(input.substring(cursor, start))
        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
        append(input.substring(start + 2, end))
        pop()
        cursor = end + 2
    }
}
