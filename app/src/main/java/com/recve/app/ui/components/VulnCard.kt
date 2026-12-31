package com.recve.app.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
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
import com.recve.app.domain.format.VulnFormat
import com.recve.app.domain.model.Tier
import com.recve.app.domain.model.Vulnerability
import com.recve.app.domain.ranking.RankingEngine

private fun tierColor(tier: Tier): Color = when (tier) {
    Tier.CRITICAL -> Color(0xFFFB7185)
    Tier.HIGH -> Color(0xFFFB923C)
    Tier.MEDIUM -> Color(0xFFFBBF24)
    Tier.LOW -> Color(0xFF9CA3AF)
    Tier.UNKNOWN -> Color(0xFF6B7280)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VulnCard(
    vuln: Vulnerability,
    modifier: Modifier = Modifier,
    onRepoClick: (String) -> Unit = {},
    onDismiss: () -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val accent = tierColor(vuln.tier)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = if (vuln.tier == Tier.CRITICAL) BorderStroke(1.dp, accent.copy(alpha = 0.45f)) else null,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill(vuln.tier.name, accent)
                        if (vuln.inKev) Pill("KEV", MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = vuln.cveId ?: vuln.id,
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.width(12.dp))
                PriorityBadge(score = vuln.importance, color = accent)
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = RankingEngine.reason(vuln.cvssScore, vuln.epss, vuln.inKev),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (vuln.inKev) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(8.dp))
            Text(
                text = vuln.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(Modifier.height(14.dp))
            StatRow(vuln)

            ProvenanceRow(vuln, onRepoClick)

            AnimatedVisibility(visible = expanded) {
                ExpandedDetails(
                    vuln = vuln,
                    onOpen = { url ->
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                    },
                    onDismiss = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun PriorityBadge(score: Double, color: Color) {
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = "PRIORITY",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "%.0f".format(score),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = color,
            )
            Text(
                text = "/100",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 1.dp, bottom = 3.dp),
            )
        }
    }
}

@Composable
private fun StatRow(vuln: Vulnerability) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Stat("CVSS", vuln.cvssScore?.let { "%.1f".format(it) } ?: "—")
            StatDivider()
            Stat("EPSS", vuln.epss?.let { "%.0f%%".format(it * 100) } ?: "—")
            StatDivider()
            Stat("Severity", (vuln.severityLabel ?: "—").replaceFirstChar { it.uppercase() })
        }
    }
}

@Composable
private fun StatDivider() {
    Box(
        Modifier
            .height(26.dp)
            .width(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProvenanceRow(vuln: Vulnerability, onRepoClick: (String) -> Unit) {
    val repos = vuln.sources.mapNotNull { it.repo }.distinct()
    val fallback = if (repos.isEmpty()) vuln.sources.map { it.name }.distinct().take(3) else emptyList()
    if (repos.isEmpty() && fallback.isEmpty()) return

    Spacer(Modifier.height(12.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repos.forEach { repo -> OutlinePill(repo.substringAfterLast('/')) { onRepoClick(repo) } }
        fallback.forEach { name -> OutlinePill(name, null) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpandedDetails(vuln: Vulnerability, onOpen: (String) -> Unit, onDismiss: () -> Unit) {
    Column {
        Spacer(Modifier.height(14.dp))
        if (vuln.details.isNotBlank()) {
            Text(
                text = vuln.details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val patched = VulnFormat.patchedVersions(vuln.affectedRanges)
        if (patched.isNotEmpty()) {
            DetailLabel("Patched in")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                patched.forEach { v ->
                    Pill(v, MaterialTheme.colorScheme.primary, mono = true)
                }
            }
        }

        VulnFormat.humanizeVector(vuln.cvssVector)?.let { reached ->
            DetailLabel("How it's reached")
            Text(
                text = reached,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            vuln.references.firstOrNull()?.let { url ->
                FilledTonalButton(onClick = { onOpen(url) }) { Text("Open advisory") }
            } ?: Spacer(Modifier.width(1.dp))
            // Let the user confirm this CVE doesn't apply to them and remove it from the feed.
            TextButton(onClick = onDismiss) { Text("Not affected") }
        }
    }
}

@Composable
private fun DetailLabel(text: String) {
    Spacer(Modifier.height(12.dp))
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(6.dp))
}

/** A small filled status pill (tier, KEV, patched version). */
@Composable
private fun Pill(text: String, color: Color, mono: Boolean = false) {
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** An outlined, optionally-tappable pill (repo provenance). */
@Composable
private fun OutlinePill(text: String, onClick: (() -> Unit)?) {
    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
