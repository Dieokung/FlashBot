package com.aismart.summarypro.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aismart.summarypro.data.SummaryEntity

fun importanceColor(i: Int) = when (i) { 2 -> Danger; 1 -> Warn; else -> Muted }
fun importanceLabel(i: Int) = when (i) { 2 -> "ด่วน"; 1 -> "สำคัญ"; else -> "ปกติ" }

@Composable
fun PopupContent(
    items: List<SummaryEntity>,
    widthDp: Int,
    vis: MutableTransitionState<Boolean>,
    onClose: () -> Unit,
    onOpen: () -> Unit,
    onPin: (Long) -> Unit,
    onRemoved: () -> Unit
) {
    LaunchedEffect(vis.currentState, vis.targetState) {
        if (!vis.targetState && !vis.currentState) onRemoved()
    }
    AnimatedVisibility(
        visibleState = vis,
        enter = fadeIn(tween(200)) + scaleIn(tween(220), initialScale = 0.92f) + slideInVertically(tween(220)) { -it / 8 },
        exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.95f)
    ) {
        var expanded by remember { mutableStateOf(true) }
        val shape = RoundedCornerShape(22.dp)
        Column(
            Modifier.width(widthDp.dp)
                .clip(shape)
                .background(Color(0xE6120E1E))
                .background(Brush.verticalGradient(listOf(Color(0x1AFFFFFF), Color(0x05FFFFFF))))
                .border(1.dp, Purple.copy(alpha = 0.45f), shape)
                .padding(14.dp)
        ) {
            Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Purple, Blue))),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("AI Smart Summary", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextMain)
                    Text(
                        if (items.isEmpty()) "ยังไม่มีสรุปใหม่" else "${items.sumOf { it.messageCount }} ข้อความ • ${items.size} สรุป",
                        fontSize = 11.sp, color = Muted
                    )
                }
                IconButton(onClick = { expanded = !expanded }, Modifier.size(36.dp)) {
                    Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, "ย่อ/ขยาย", tint = TextMain)
                }
                IconButton(onClick = onClose, Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.Close, "ปิด", tint = TextMain)
                }
            }
            AnimatedVisibility(expanded) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                        val sorted = items.sortedWith(compareByDescending<SummaryEntity> { it.pinned }.thenByDescending { it.importance })
                        sorted.groupBy { it.appLabel }.forEach { (app, list) ->
                            Row(Modifier.padding(top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(app, fontSize = 12.sp, color = Purple, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text("${list.sumOf { it.messageCount }} ข้อความ", fontSize = 11.sp, color = Muted)
                            }
                            list.forEach { it ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                                    Box(Modifier.padding(top = 6.dp).size(7.dp).clip(CircleShape).background(importanceColor(it.importance)))
                                    Spacer(Modifier.width(8.dp))
                                    Text(it.text, fontSize = 13.sp, color = TextMain, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { onPin(it.id) }, Modifier.size(30.dp)) {
                                        Icon(
                                            if (it.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, "ปักหมุด",
                                            tint = if (it.pinned) Purple else Muted, modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PButton("ดูรายละเอียด", onOpen, Modifier.weight(1f), icon = Icons.Outlined.OpenInNew)
                        PButton("ปิด", onClose, filled = false)
                    }
                }
            }
        }
    }
}
