package com.qy70sim.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Bg = Color(0xFF0E1013)
val Panel = Color(0xFF181B21)
val PanelHi = Color(0xFF242932)
val LcdBg = Color(0xFF06201F)
val LcdFg = Color(0xFF5CF2D6)
val LcdDim = Color(0xFF1F5E57)
val Accent = Color(0xFF3DDCFF)
val Green = Color(0xFF3DDC84)
val Red = Color(0xFFFF4D5E)
val Amber = Color(0xFFFFB454)
val TextDim = Color(0xFF8A93A3)

val Mono = FontFamily.Monospace

@Composable
fun QyButton(
    text: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    outlined: Boolean = false,
    color: Color = Accent,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .defaultMinSize(minHeight = 30.dp)
            .clip(shape)
            .background(if (active) color else PanelHi)
            .border(1.dp, if (outlined) color else Color.Transparent, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (active) Bg else Color(0xFFE6E9EF),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
