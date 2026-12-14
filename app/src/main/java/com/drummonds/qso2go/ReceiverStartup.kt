// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

data class ReceiverSelectionPlan(
    val stopCurrent: Boolean,
    val startSelected: Boolean,
)

/** Selecting a usable receiver is an action, not only a preference change. */
fun receiverSelectionPlan(state: EarState, hasSdr: Boolean): ReceiverSelectionPlan =
    ReceiverSelectionPlan(stopCurrent = state != EarState.Idle || hasSdr, startSelected = true)

fun requestStartupFix(permissionGranted: Boolean): Boolean = permissionGranted
