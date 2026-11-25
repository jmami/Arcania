package org.arcania.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LowPriority
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.dp

/**
 * "Play next": Material's low_priority (an arrow curving into a list) flipped
 * upside down, so the arrow goes into the top of the list instead of the bottom.
 */
val PlayNextIcon: ImageVector by lazy {
    val base = Icons.Rounded.LowPriority
    ImageVector.Builder("PlayNext", 24.dp, 24.dp, base.viewportWidth, base.viewportHeight, autoMirror = true)
        .addGroup(scaleY = -1f, pivotY = base.viewportHeight / 2f)
        .apply {
            base.root.forEach { node ->
                if (node is VectorPath) addPath(node.pathData, node.pathFillType, node.name, node.fill, node.fillAlpha)
            }
        }
        .clearGroup()
        .build()
}
