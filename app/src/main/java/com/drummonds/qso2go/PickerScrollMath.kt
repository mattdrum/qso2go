// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

fun moreBelow(totalItems: Int, lastFullyVisibleIndex: Int): Int =
    (totalItems - 1 - lastFullyVisibleIndex).coerceAtLeast(0)

data class ScrollThumb(val topFraction: Float, val heightFraction: Float)

fun scrollThumb(
    totalItems: Int,
    firstVisibleIndex: Int,
    firstVisibleOffsetFraction: Float,
    visibleItems: Int,
): ScrollThumb? {
    if (totalItems <= 0 || visibleItems >= totalItems) return null
    val height = (visibleItems.toFloat() / totalItems).coerceIn(0.08f, 1f)
    val top = ((firstVisibleIndex + firstVisibleOffsetFraction) / totalItems)
        .coerceIn(0f, 1f - height)
    return ScrollThumb(top, height)
}

fun fitsWithoutScrolling(totalItems: Int, visibleItems: Int, lastItemFullyVisible: Boolean): Boolean =
    totalItems == 0 || (visibleItems >= totalItems && lastItemFullyVisible)

fun visibleRowsTarget(totalItems: Int, maxFit: Int): Float =
    if (totalItems <= maxFit) totalItems.toFloat() else maxFit - 0.5f
