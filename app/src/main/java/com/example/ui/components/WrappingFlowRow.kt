package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max

/**
 * Custom wrapping row layout built directly on [Layout] to avoid Compose Foundation
 * experimental FlowRow ABI mismatches across transitive dependencies.
 */
@Composable
fun WrappingFlowRow(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 0.dp,
    verticalSpacing: Dp = 0.dp,
    centerRows: Boolean = false,
    content: @Composable () -> Unit
) {
    Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        val hGapPx = horizontalSpacing.roundToPx()
        val vGapPx = verticalSpacing.roundToPx()
        val maxWidth = constraints.maxWidth
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)

        val rows = mutableListOf<MutableList<Placeable>>()
        val rowWidths = mutableListOf<Int>()
        val rowHeights = mutableListOf<Int>()

        var currentRow = mutableListOf<Placeable>()
        var currentRowWidth = 0
        var currentRowHeight = 0

        for (measurable in measurables) {
            val placeable = measurable.measure(childConstraints)
            val neededWidth = if (currentRow.isEmpty()) {
                placeable.width
            } else {
                currentRowWidth + hGapPx + placeable.width
            }
            if (currentRow.isNotEmpty() && maxWidth != Int.MAX_VALUE && neededWidth > maxWidth) {
                rows.add(currentRow)
                rowWidths.add(currentRowWidth)
                rowHeights.add(currentRowHeight)
                currentRow = mutableListOf(placeable)
                currentRowWidth = placeable.width
                currentRowHeight = placeable.height
            } else {
                currentRow.add(placeable)
                currentRowWidth = neededWidth
                currentRowHeight = max(currentRowHeight, placeable.height)
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
            rowWidths.add(currentRowWidth)
            rowHeights.add(currentRowHeight)
        }

        val totalWidth = if (constraints.hasFixedWidth) {
            constraints.maxWidth
        } else {
            (rowWidths.maxOrNull() ?: 0).coerceIn(constraints.minWidth, constraints.maxWidth)
        }
        val totalHeight = (rowHeights.sum() + max(0, rows.size - 1) * vGapPx)
            .coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(totalWidth, totalHeight) {
            var y = 0
            rows.forEachIndexed { rowIndex, row ->
                val rowHeight = rowHeights[rowIndex]
                val rowWidth = rowWidths[rowIndex]
                var x = if (centerRows && totalWidth > rowWidth) {
                    (totalWidth - rowWidth) / 2
                } else {
                    0
                }
                row.forEach { placeable ->
                    val yOffset = (rowHeight - placeable.height) / 2
                    placeable.placeRelative(x, y + yOffset)
                    x += placeable.width + hGapPx
                }
                y += rowHeight + vGapPx
            }
        }
    }
}
