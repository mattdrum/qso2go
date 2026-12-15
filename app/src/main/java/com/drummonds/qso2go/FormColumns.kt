// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Keep both groups at stable composition positions, including open pickers and dial edits. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FormColumns(
    modifier: Modifier,
    spacing: Dp,
    verticalPadding: Dp,
    first: @Composable ColumnScope.() -> Unit,
    second: @Composable ColumnScope.() -> Unit,
) {
    val wide = rememberLayoutMode() == LayoutMode.Wide
    val sharedScroll = rememberScrollState()
    FlowRow(
        modifier.fillMaxWidth().then(if (wide) Modifier else Modifier.verticalScroll(sharedScroll))
            .padding(vertical = verticalPadding),
        maxItemsInEachRow = if (wide) 2 else 1,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        for (section in listOf(first, second)) {
            val scroll = rememberScrollState()
            Column(
                Modifier.weight(1f).then(if (wide) Modifier.verticalScroll(scroll) else Modifier),
                verticalArrangement = Arrangement.spacedBy(spacing),
                content = section,
            )
        }
    }
}
