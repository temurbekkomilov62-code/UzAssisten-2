package uz.assistent.feature.chat

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uz.assistent.domain.model.AgentTaskRole
import uz.assistent.domain.model.AgentTaskStatus
import uz.assistent.domain.model.AgentTaskStep

@Composable
fun TaskProgressCard(steps: List<AgentTaskStep>, modifier: Modifier = Modifier) {
    if (steps.isEmpty()) return
    val doneCount = steps.count { it.status == AgentTaskStatus.DONE }
    val activeStep = steps.firstOrNull { it.status == AgentTaskStatus.IN_PROGRESS }
    val hasRunning = activeStep != null
    val label = activeStep?.let { activeText(it.role) } ?: "$doneCount bosqich · Tayyor"

    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                1.dp,
                if (hasRunning) Color(0xFF38D3D8).copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
                .clip(CircleShape)
                .clickable { if (!hasRunning) expanded = !expanded },
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = if (hasRunning) Color(0xFF38D3D8) else Color(0xFF8B7CFF),
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                if (!hasRunning) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        if (expanded && !hasRunning) {
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    steps.forEach { step ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                when (step.status) {
                                    AgentTaskStatus.DONE -> Icons.Default.CheckCircle
                                    AgentTaskStatus.IN_PROGRESS -> Icons.Default.AutoAwesome
                                    AgentTaskStatus.FAILED -> Icons.Default.Cancel
                                    AgentTaskStatus.PENDING -> Icons.Default.Circle
                                },
                                contentDescription = null,
                                tint = when (step.status) {
                                    AgentTaskStatus.DONE -> Color(0xFF2DD4BF)
                                    AgentTaskStatus.IN_PROGRESS -> Color(0xFF38D3D8)
                                    AgentTaskStatus.FAILED -> Color(0xFFFF5A67)
                                    AgentTaskStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                },
                                modifier = Modifier.size(14.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        roleLabel(step.role),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = roleColor(step.role),
                                    )
                                    Text(
                                        step.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (step.status == AgentTaskStatus.PENDING) FontWeight.Normal else FontWeight.Medium,
                                        color = if (step.status == AgentTaskStatus.PENDING) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                if (step.note.isNotBlank()) {
                                    Text(
                                        step.note,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun activeText(role: AgentTaskRole): String = when (role) {
    AgentTaskRole.PICKER -> "Fikrlamoqda…"
    AgentTaskRole.PLANNER -> "Reja tuzmoqda…"
    AgentTaskRole.BUILDER -> "Tayyorlamoqda…"
}

private fun roleLabel(role: AgentTaskRole): String = when (role) {
    AgentTaskRole.PICKER -> "Kontekst"
    AgentTaskRole.PLANNER -> "Reja"
    AgentTaskRole.BUILDER -> "Javob"
}

private fun roleColor(role: AgentTaskRole): Color = when (role) {
    AgentTaskRole.PICKER -> Color(0xFF38D3D8)
    AgentTaskRole.PLANNER -> Color(0xFFA79BFF)
    AgentTaskRole.BUILDER -> Color(0xFFF0AE78)
}
