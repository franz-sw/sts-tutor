package de.franzsw.ststutor.core.presentation.design_system.icons

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder

val GraphicEqOutlined: ImageVector
    get() {
        if (_graphicEqOutlined != null) {
            return _graphicEqOutlined!!
        }
        _graphicEqOutlined = materialIcon(name = "Outlined.GraphicEq") {
            materialPath {
                val stroke = 0.8f
                outlinedBar(left = 2.7f, top = 10f, right = 5.3f, bottom = 14f, stroke = stroke)
                outlinedBar(left = 6.7f, top = 6f, right = 9.3f, bottom = 18f, stroke = stroke)
                outlinedBar(left = 10.7f, top = 2f, right = 13.3f, bottom = 22f, stroke = stroke)
                outlinedBar(left = 14.7f, top = 6f, right = 17.3f, bottom = 18f, stroke = stroke)
                outlinedBar(left = 18.7f, top = 10f, right = 21.3f, bottom = 14f, stroke = stroke)
            }
        }
        return _graphicEqOutlined!!
    }

private fun PathBuilder.outlinedBar(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    stroke: Float,
) {
    // Outer rectangle (clockwise)
    moveTo(left, top)
    lineTo(right, top)
    lineTo(right, bottom)
    lineTo(left, bottom)
    close()

    // Inner cutout (counter-clockwise)
    val innerLeft = left + stroke
    val innerTop = top + stroke
    val innerRight = right - stroke
    val innerBottom = bottom - stroke
    moveTo(innerLeft, innerTop)
    lineTo(innerLeft, innerBottom)
    lineTo(innerRight, innerBottom)
    lineTo(innerRight, innerTop)
    close()
}

private var _graphicEqOutlined: ImageVector? = null
