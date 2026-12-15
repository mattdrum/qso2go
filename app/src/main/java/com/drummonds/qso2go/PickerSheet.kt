// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ScrollHintList(
    itemCount: Int,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    moreLabel: @Composable (Int) -> String = { stringResource(R.string.picker_more, it) },
    content: LazyListScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val remaining by remember(state, itemCount) {
        derivedStateOf {
            if (!state.canScrollForward) return@derivedStateOf null
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull {
                it.offset + it.size <= info.viewportEndOffset
            }?.index ?: (state.firstVisibleItemIndex - 1)
            moreBelow(itemCount, last)
        }
    }
    val thumb = remember(state, itemCount) {
        derivedStateOf {
            if (!state.canScrollForward && !state.canScrollBackward) return@derivedStateOf null
            val info = state.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull() ?: return@derivedStateOf null
            // Count whole rows of space, even when both edge rows are clipped.
            val rowSize = first.size.coerceAtLeast(1)
            val rows = (info.viewportEndOffset - info.viewportStartOffset) / rowSize
            scrollThumb(
                itemCount, first.index, -first.offset.toFloat() / rowSize,
                rows.coerceAtMost(itemCount - 1),
            )
        }
    }

    Box(modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().testTag("scroll-hint-list"),
            state = state,
            content = content,
        )
        remaining?.let { count ->
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, colors.surface)))
                    .testTag("scroll-bottom-fade")
            )
            val description = stringResource(R.string.picker_scroll_hint_description, count)
            Text(
                moreLabel(count),
                modifier = Modifier.align(Alignment.BottomCenter)
                    .background(colors.surface.copy(alpha = 0.9f))
                    .padding(horizontal = 8.dp)
                    .testTag("scroll-more-hint")
                    .semantics { contentDescription = description },
                color = colors.primary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        if (state.canScrollForward || state.canScrollBackward) {
            Box(
                Modifier.matchParentSize().testTag("scroll-thumb").drawWithContent {
                    drawContent()
                    val position = thumb.value ?: return@drawWithContent
                    val width = 4.dp.toPx()
                    drawRoundRect(
                        color = colors.primary,
                        topLeft = Offset(size.width - width, size.height * position.topFraction),
                        size = Size(width, size.height * position.heightFraction),
                        cornerRadius = CornerRadius(width / 2),
                    )
                }
            )
        }
    }
}

@Composable
internal fun pickerBounds(): Modifier {
    if (rememberLayoutMode() != LayoutMode.Wide) return Modifier
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val height = LocalConfiguration.current.screenHeightDp.dp -
        insets.calculateTopPadding() - insets.calculateBottomPadding()
    return Modifier.widthIn(max = 560.dp).heightIn(max = (height * 0.9f).coerceAtLeast(0.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickerSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        modifier = pickerBounds().testTag("picker-sheet"),
        sheetMaxWidth = if (rememberLayoutMode() == LayoutMode.Wide) 560.dp else 640.dp,
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Text(
                title,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    .semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            HorizontalDivider()
            content()
        }
    }
}

@Composable
fun <T> PickerList(
    title: String,
    items: List<T>,
    selected: T?,
    label: (T) -> String,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    rowHeight: Dp = 52.dp,
) {
    val height = rowHeight.coerceAtLeast(48.dp)
    val bounds = if (rememberLayoutMode() == LayoutMode.Wide) Modifier else {
        val available = LocalConfiguration.current.screenHeightDp * 0.6f - 52f
        val maxFit = (available / height.value).toInt().coerceAtLeast(1)
        Modifier.height(height * visibleRowsTarget(items.size, maxFit))
    }
    PickerSheet(title, onDismiss) {
        ScrollHintList(items.size, bounds) {
            items(items) { item ->
                val picked = item == selected
                val colors = MaterialTheme.colorScheme
                Row(
                    modifier = Modifier.fillMaxWidth().height(height)
                        .background(if (picked) colors.primary.copy(alpha = 0.14f) else Color.Transparent)
                        .semantics { this.selected = picked }
                        .clickable(role = Role.Button) { onPick(item) }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        label(item),
                        modifier = Modifier.weight(1f),
                        fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (picked) Text("✓", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
