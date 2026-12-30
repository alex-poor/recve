package com.recve.app.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.recve.app.domain.model.Tier
import com.recve.app.domain.model.Vulnerability
import com.recve.app.domain.ranking.RankingEngine

private fun tierColor(tier: Tier): Color = when (tier) {
    Tier.CRITICAL -> Color(0xFFF87171)
    Tier.HIGH -> Color(0xFFFB923C)
    Tier.MEDIUM -> Color(0xFFFBBF24)
    Tier.LOW -> Color(0xFF9CA3AF)
    Tier.UNKNOWN -> Color(0xFF6B7280)
}

@Composable
fun VulnCard(
    vuln: Vulnerability,
    modifier: Modifier = Modifier,
    onRepoClick: (String) -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Badge(text = vuln.tier.name, color = tierColor(vuln.tier))
                Spacer(Modifier.width(8.dp))
                if (vuln.inKev) {
                    Badge(text = "KEV", color = Color(0xFFF87171))
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = vuln.cveId ?: vuln.id,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "PRIORITY",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "%.0f".format(vuln.importance),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = tierColor(vuln.tier),
                        )
                        Text(
                            text = "/100",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                            modifier = Modifier.padding(start = 1.dp, bottom = 2.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.padding(top = 4.dp))
            Text(
                text = RankingEngine.reason(vuln.cvssScore, vuln.epss, vuln.inKev),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = if (vuln.inKev) tierColor(Tier.CRITICAL)
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )

            Spacer(Modifier.padding(top = 6.dp))
            Text(
                text = vuln.summary,
                style = MaterialTheme.typography.bodyMedium,
            )

            Spacer(Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Metric("CVSS", vuln.cvssScore?.let { "%.1f".format(it) } ?: "—")
                Metric("EPSS", vuln.epss?.let { "%.1f%%".format(it * 100) } ?: "—")
                Metric("CVSS severity", vuln.severityLabel ?: "—")
            }

            ProvenanceRow(vuln, onRepoClick)

            AnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(Modifier.padding(top = 10.dp))
                    if (vuln.details.isNotBlank()) {
                        Text(
                            text = vuln.details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        )
                    }
                    if (vuln.affectedRanges.isNotEmpty()) {
                        Spacer(Modifier.padding(top = 8.dp))
                        Text(
                            text = "Affected: " + vuln.affectedRanges.joinToString("  ·  "),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    vuln.cvssVector?.let {
                        Spacer(Modifier.padding(top = 6.dp))
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                    if (vuln.references.isNotEmpty()) {
                        val url = vuln.references.first()
                        TextButton(onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                            }
                        }) {
                            Text("Open advisory")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shows where this vulnerability comes from: a clickable pill per distinct GitHub repo
 * (tap to filter the feed to that repo). Falls back to the package/product name when the
 * item wasn't imported from a repo, so every card still carries its provenance.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProvenanceRow(vuln: Vulnerability, onRepoClick: (String) -> Unit) {
    val repos = vuln.sources.mapNotNull { it.repo }.distinct()
    val fallback = if (repos.isEmpty()) {
        vuln.sources.map { it.name }.distinct().take(3)
    } else {
        emptyList()
    }
    if (repos.isEmpty() && fallback.isEmpty()) return

    Spacer(Modifier.padding(top = 8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repos.forEach { repo ->
            ProvenancePill(
                text = repo.substringAfterLast('/'),
                icon = "⌥",
                onClick = { onRepoClick(repo) },
            )
        }
        fallback.forEach { name ->
            ProvenancePill(text = name, icon = "•", onClick = null)
        }
    }
}

@Composable
private fun ProvenancePill(text: String, icon: String, onClick: (() -> Unit)?) {
    val shape = RoundedCornerShape(6.dp)
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = shape,
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    ) {
        Text(
            text = "$icon $text",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun Badge(text: String, color: Color) {
    Surface(color = color, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0B1221),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
