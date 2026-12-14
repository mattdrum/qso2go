// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import com.drummonds.qso2go.parseHeardDecode
import java.time.Instant

internal object GridMapSamples {
    const val myCall = "K4MBD"
    const val myGrid = "EM86"
    const val selectedCall = "DL9QXV"
    const val selectedGrid = "JO51"
    const val sheetGrid = "FN42"
    val now = Instant.parse("2026-12-14T17:04:00Z").toEpochMilli()

    private fun decodes(rows: String, band: String, mode: String, dial: String) =
        rows.trimIndent().lineSequence().map { row ->
            parseHeardDecode(row.substring(9), row.take(8), band, mode, dial)!!.copy(utcDate = "20261214")
        }.toList()

    val heard = decodes(
        """
        16:32:00 CQ K7QXV CN85
        16:33:00 CQ N7QXZ DM43
        16:34:00 CQ W0QXZ EN34
        16:35:00 CQ N5QXV EM10
        16:36:00 CQ K9QXV EN61
        16:37:00 CQ W1QXZ FN31
        16:40:00 CQ ZL3QXV RE66
        16:41:15 CQ VK4QXZ
        16:42:30 CQ DX LU7QXV GF05
        16:43:45 CQ PY2QXZ GG66
        16:45:00 CQ EA8QXV
        16:46:15 CQ ZS6QXV
        16:47:30 CQ JA3QXZ
        16:48:45 CQ DX OH6QXV KP22
        16:50:00 CQ SM4QXZ JP70
        16:51:15 CQ F5QXV JN18
        16:52:30 CQ VE7QXZ CN89
        16:53:45 CQ W7QXV DN17
        16:55:00 CQ XE2QXZ DL95
        16:55:45 CQ K6QXV CM97
        16:56:30 CQ N0QXZ EN31
        16:57:00 CQ DX CT2QXV IM58
        16:57:30 CQ YO8QXZ KN37
        16:58:00 CQ G4QXV IO91
        16:58:30 CQ $selectedCall $selectedGrid
        16:59:00 CQ W8QXV EN82
        16:59:30 CQ K2QXZ FN30
        17:00:00 CQ W4QXV EM85
        17:00:30 K4MBD K1QXZ FN42
        17:01:00 N0QXZ W8QXV -10
        17:01:30 CQ DX JA1QXV PM95
        17:02:00 K4MBD VE3QXV -12
        17:02:30 G4QXV DL9QXV -08
        17:03:45 CQ DX K9QXZ EN50
        """, "20m", "FT8", "14.074",
    ) + decodes(
        """
        16:55:45 CQ N4QXZ EM75
        16:58:15 CQ W5QXV EM12
        17:02:45 CQ DX EI4QXZ IO63
        """, "40m", "FT8", "7.074",
    ) + decodes(
        """
        16:56:00 K8QXV: EM89
        17:01:15 OE3QXV: JN88
        17:03:15 K3QXZ: FM19
        """, "20m", "JS8", "14.078",
    )

    private val contacts = """
        W4QXV EM85
        VE3QXV FN03
        G4QXV IO91
        K1QXZ FN42
        K9QXZ EN50
        DL9QXV JO51
        JA1QXV PM95
        PY2QXZ GG66
        K6QXV CM97
        EI4QXZ IO63
        W0QXV DN70
        W5QXV EM12
        F5QXV JN18
        LU7QXV GF05
        OH6QXV KP22
        VK2QXV QF56
        N4QXZ EM75
        K7QXZ CN87
        W8QXV EN82
        XE2QXZ DL95
        CT2QXV IM58
        W2QXV FN20
        N0QXZ EN31
        ZL3QXV RE66
        W6QXZ DM13
        JA5QXV PM63
        VK6QXZ OF78
        K4QXV EM73
        CE3QXV FF46
        SM4QXZ JP70
        EA5QXV IM99
        ON4QXV JO20
        PA3QXZ JO22
        HB9QXV JN47
        OE3QXV JN88
        K3QXZ FM19
        K8QXV EM89
        YO8QXZ KN37
        I4QXV JN54
        VE7QXZ CN89
        W7QXV DN17
        W1QXV FN43
        CX2QXV GF15
        K2QXZ FN30
        KP4QXV FK68
        W1QYZ FN42
        N1QXV FN42
    """.trimIndent()

    val adif = contacts.lineSequence().mapIndexed { index, contact ->
        val (call, grid) = contact.split(' ')
        val band = listOf("20m", "40m", "15m", "10m")[index % 4]
        val mode = listOf("FT8", "FT8", "JS8", "CW", "FT8")[index % 5]
        val day = (index % 12 + 1).toString().padStart(2, '0')
        val lotw = if (index % 5 < 3) "Y" else "N"
        val qsl = if (index % 7 == 0) "Y" else "N"
        "<CALL:${call.length}>$call <GRIDSQUARE:4>$grid <BAND:3>$band <MODE:${mode.length}>$mode " +
            "<QSO_DATE:8>202612$day <TIME_ON:6>164500 <LOTW_QSL_RCVD:1>$lotw <QSL_RCVD:1>$qsl <EOR>"
    }.joinToString("\n")
}
