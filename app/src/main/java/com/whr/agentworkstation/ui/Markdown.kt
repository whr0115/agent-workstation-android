package com.whr.agentworkstation.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

private fun inlineMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > 0) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                    append(text.substring(i + 2, end))
                    pop()
                    i = end + 2
                } else {
                    append(text[i]); i++
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > 0) {
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = Color(0x142563EB)
                        )
                    )
                    append(text.substring(i + 1, end))
                    pop()
                    i = end + 1
                } else {
                    append(text[i]); i++
                }
            }
            text.startsWith("~~", i) -> {
                val end = text.indexOf("~~", i + 2)
                if (end > 0) {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(text.substring(i + 2, end))
                    pop()
                    i = end + 2
                } else {
                    append(text[i]); i++
                }
            }
            else -> {
                append(text[i]); i++
            }
        }
    }
}

@Composable
fun MarkdownText(text: String, modifier: Modifier = Modifier) {
    val blocks = remember(text) { text.split("```") }
    Column(modifier = modifier) {
        blocks.forEachIndexed { idx, block ->
            if (idx % 2 == 1) {
                // code block
                val code = block.trim('\n').substringAfter('\n', block.trim('\n'))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(10.dp)
                ) {
                    Text(
                        text = code,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else {
                val lines = block.split("\n")
                var i = 0
                while (i < lines.size) {
                    val line = lines[i]
                    when {
                        line.startsWith("### ") -> {
                            Text(
                                text = inlineMarkdown(line.removePrefix("### ")),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                            )
                        }
                        line.startsWith("## ") -> {
                            Text(
                                text = inlineMarkdown(line.removePrefix("## ")),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 10.dp, bottom = 3.dp)
                            )
                        }
                        line.startsWith("# ") -> {
                            Text(
                                text = inlineMarkdown(line.removePrefix("# ")),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                            )
                        }
                        line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") -> {
                            Text(
                                text = buildAnnotatedString {
                                    append("• ")
                                    append(inlineMarkdown(line.trimStart().substring(2)))
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(vertical = 1.dp, horizontal = 2.dp)
                            )
                        }
                        line.startsWith("|") && line.trim().startsWith("|") && line.contains("|") -> {
                            // simple table row: drop separator rows
                            if (!line.replace("|", "").replace("-", "").replace(":", "").trim().isEmpty()) {
                                Text(
                                    text = line.split("|").map { it.trim() }.filter { it.isNotEmpty() }.joinToString("  ·  "),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(vertical = 1.dp)
                                )
                            }
                        }
                        line.isBlank() -> {
                            if (i < lines.size - 1) {
                                Box(Modifier.padding(vertical = 3.dp))
                            }
                        }
                        else -> {
                            Text(
                                text = inlineMarkdown(line),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                    i++
                }
            }
        }
    }
}
