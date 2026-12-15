// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import org.junit.Assert.assertEquals
import org.junit.Test

class TxPreviewTest {
    @Test fun onlyUnsetFollowsBuildType() {
        for (debug in listOf(false, true)) {
            assertEquals(debug, effectiveShowTxPreview(null, debug))
            assertEquals(false, effectiveShowTxPreview(false, debug))
            assertEquals(true, effectiveShowTxPreview(true, debug))
        }
    }

    @Test fun phrasesByMode() {
        for (mode in listOf("FT8", "FT4")) {
            assertEquals(listOf("CQ", "Reply", "Report", "RR73", "73"), txPhrases(mode))
        }
        assertEquals(listOf("CQ", "HB", "SNR?", "GRID?", "INFO?", "73"), txPhrases("JS8"))
        for (mode in listOf("CW", "PSK31")) {
            assertEquals(listOf("CQ", "Call", "RST", "73", "SK"), txPhrases(mode))
        }
        assertEquals(emptyList<String>(), txPhrases("unknown"))
    }

    @Test fun actionsByDecodeMode() {
        for (mode in listOf("FT8", "FT4")) {
            assertEquals(listOf(R.string.decode_reply, R.string.decode_start_qso), replyActions(mode))
        }
        assertEquals(listOf(R.string.decode_reply_directed, R.string.decode_snr_query,
            R.string.decode_grid_query, R.string.decode_info_query, R.string.decode_conversation), replyActions("JS8"))
        for (mode in listOf("CW", "PSK31")) {
            assertEquals(listOf(R.string.decode_use_call), replyActions(mode))
        }
        assertEquals(emptyList<Int>(), replyActions(null))
    }
}
