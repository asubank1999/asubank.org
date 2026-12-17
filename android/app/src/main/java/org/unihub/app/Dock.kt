package org.unihub.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class DockItem(val label: String, val icon: ImageVector, val on: Boolean = false, val badge: Int = 0, val onClick: () -> Unit)

/** A floating rounded bar of icons with small names: the app's tab bar, and the shortcuts in Chat and Upload */
@Composable
fun Dock(items: List<DockItem>, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Surface(
            Modifier.widthIn(max = 460.dp), shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)), shadowElevation = 8.dp,
        ) {
            Row(Modifier.padding(5.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                items.forEach { DockButton(it, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DockButton(i: DockItem, modifier: Modifier) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val size by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "press")
    val lift by animateFloatAsState(if (i.on) 1.1f else 1f, spring(dampingRatio = 0.45f, stiffness = 400f), label = "lift")
    val back by animateColorAsState(if (i.on) accent.copy(alpha = 0.14f) else Color.Transparent, label = "back")
    val tint = if (i.on) accent else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.graphicsLayer { scaleX = size; scaleY = size }.clip(RoundedCornerShape(21.dp)).background(back)
            .selectable(selected = i.on, interactionSource = touch, indication = ripple(), role = Role.Tab, onClick = i.onClick)
            .height(52.dp).padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        BadgedBox(badge = { if (i.badge > 0) androidx.compose.material3.Badge { androidx.compose.material3.Text(if (i.badge > 99) "99+" else "${i.badge}") } }) {
            Icon(i.icon, null, Modifier.size(23.dp).graphicsLayer { scaleX = lift; scaleY = lift }, tint = tint)
        }
        androidx.compose.material3.Text(
            tr(i.label), color = tint, fontSize = 10.5.sp, lineHeight = 14.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            fontWeight = if (i.on) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}
