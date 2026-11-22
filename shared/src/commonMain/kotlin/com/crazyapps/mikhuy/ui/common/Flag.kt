package com.crazyapps.mikhuy.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.ui.theme.MikhuyColors

/**
 * Simplified flags for the sample countries, 48 × 32 like the mockup (which draws Mexico's emblem as a
 * plain circle). Countries without a drawing get a neutral placeholder; real flag assets can replace
 * this once the backend delivers country content.
 */
@Composable
fun Flag(code: CountryCode, countryName: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Canvas(
        modifier
            .size(48.dp, 32.dp)
            .clip(shape)
            .border(1.dp, MikhuyColors.borderStrong, shape)
            .semantics { contentDescription = "Flag of $countryName" },
    ) {
        when (code) {
            "MEX" -> {
                verticalTricolor(Color(0xFF006847), Color.White, Color(0xFFCE1126))
                drawCircle(Color(0xFF8C6A3E), radius = size.height * 4.5f / 32f)
            }
            "PER" -> verticalTricolor(Color(0xFFD91023), Color.White, Color(0xFFD91023))
            "ITA" -> verticalTricolor(Color(0xFF009246), Color.White, Color(0xFFCE2B37))
            "CZE" -> {
                drawRect(Color.White, size = Size(size.width, size.height / 2))
                drawRect(Color(0xFFD7141A), topLeft = Offset(0f, size.height / 2), size = Size(size.width, size.height / 2))
                drawPath(
                    Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width / 2, size.height / 2)
                        lineTo(0f, size.height)
                        close()
                    },
                    Color(0xFF11457E),
                )
            }
            "JPN" -> {
                drawRect(Color.White)
                drawCircle(Color(0xFFBC002D), radius = size.height * 0.3f)
            }
            else -> drawRect(MikhuyColors.surfaceItem)
        }
    }
}

private fun DrawScope.verticalTricolor(left: Color, middle: Color, right: Color) {
    val third = size.width / 3
    drawRect(left, size = Size(third, size.height))
    drawRect(middle, topLeft = Offset(third, 0f), size = Size(third, size.height))
    drawRect(right, topLeft = Offset(2 * third, 0f), size = Size(size.width - 2 * third, size.height))
}
