// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

enum class Js8Kind { Heartbeat, AutoReply, Fragment, BareCq, Message }

private val js8Sender = Regex("""^([A-Z0-9/]{3,11}):\s*(.*)$""")
private val js8Call = Regex("""[A-Z0-9/]{3,11}""")
private val baseCall = Regex("""[A-Z0-9]{1,4}\d[A-Z]{1,4}""")
private val js8Grid = Regex("""[A-R]{2}\d{2}(?:[A-X]{2})?""")
private val garbledJs8 = Regex("""\?{2,}|�|\b(?:UNVERIFIED|INCOMPLETE)\b""")
private val bareCq = Regex("""CQ(?:\s+CQ)*(?:\s+[A-R]{2}\d{2}(?:[A-X]{2})?)?""")
private val js8Reply = Regex("""(?:ACK|SNR\s+[+-]\d{1,2}|HEARING(?:\s+.*)?)""")

private fun isJs8Call(word: String): Boolean =
    js8Call.matches(word) && !js8Grid.matches(word) && word.split('/').any(baseCall::matches)

fun classifyJs8(text: String): Js8Kind {
    if (text.any(Char::isISOControl) || garbledJs8.containsMatchIn(text.uppercase())) return Js8Kind.Fragment
    val frame = js8Sender.matchEntire(text.trim().uppercase()) ?: return Js8Kind.Fragment
    if (!isJs8Call(frame.groupValues[1])) return Js8Kind.Fragment
    val rest = frame.groupValues[2]
    if (rest.length < 2) return Js8Kind.Fragment
    val first = rest.takeWhile { !it.isWhitespace() }
    if (first == "HB" || first == "@HB" || " HEARTBEAT" in rest) return Js8Kind.Heartbeat
    if (js8Reply.matches(rest) ||
        (isJs8Call(first.removePrefix("@")) && js8Reply.matches(rest.drop(first.length).trimStart()))
    ) return Js8Kind.AutoReply
    if (bareCq.matches(rest)) return Js8Kind.BareCq
    return Js8Kind.Message
}

data class HistoryFilter(val hideHeartbeats: Boolean, val hideAutoReplies: Boolean, val hideFragments: Boolean)

fun applyJs8Filter(rows: List<HeardDecode>, f: HistoryFilter): Pair<List<HeardDecode>, Int> {
    val kept = rows.filterNot { row ->
        row.mode == "JS8" && when (classifyJs8(row.text)) {
            Js8Kind.Heartbeat -> f.hideHeartbeats
            Js8Kind.AutoReply -> f.hideAutoReplies
            Js8Kind.Fragment, Js8Kind.BareCq -> f.hideFragments
            Js8Kind.Message -> false
        }
    }
    return kept to rows.size - kept.size
}

data class DecodeGroup(
    val key: String,
    val title: String,
    val latest: HeardDecode,
    val count: Int,
    val lastHeard: String,
    val thread: List<HeardDecode>,
)

private val receivedOrder = compareBy<HeardDecode> { it.utcDate.orEmpty() }.thenBy { it.utc }

fun groupDecodes(rows: List<HeardDecode>): List<DecodeGroup> {
    val unknownOccurrences = mutableMapOf<String, Int>()
    val byKey = rows.groupBy { row ->
        val sender = row.callsign?.uppercase() ?: run {
            val identity = "#${row.utcDate}:${row.utc}:${row.dialMhz}:${row.js8Speed}:${row.text}"
            val occurrence = unknownOccurrences.getOrDefault(identity, 0)
            unknownOccurrences[identity] = occurrence + 1
            return@groupBy "$identity:$occurrence"
        }
        val recipient = if (row.mode == "JS8") {
            js8Sender.matchEntire(row.text.trim().uppercase())?.groupValues?.get(2)
                ?.takeWhile { !it.isWhitespace() }?.removePrefix("@")?.takeIf(::isJs8Call)
        } else null
        if (recipient == null) sender else listOf(sender, recipient).sorted().joinToString(" ↔ ")
    }
    return byKey.map { (key, members) ->
        val thread = members.sortedWith(receivedOrder)
        val latest = thread.last()
        DecodeGroup(key, if (latest.callsign == null) latest.text else key, latest, thread.size, latest.utc, thread)
    }.sortedWith(compareByDescending<DecodeGroup> { it.latest.utcDate.orEmpty() }.thenByDescending { it.lastHeard })
}

fun parseWorkedCalls(adif: String): Set<String> = buildSet {
    var at = adif.indexOf('<')
    while (at in adif.indices) {
        while (at < adif.length && adif[at].isWhitespace()) at++
        if (at == adif.length || adif[at] != '<') break
        val end = adif.indexOf('>', at + 1)
        if (end < 0) break
        val field = adif.substring(at + 1, end).split(':')
        val name = field[0].uppercase()
        at = end + 1
        if (name == "EOR" || name == "EOH") continue
        val length = field.getOrNull(1)?.toIntOrNull() ?: break
        if (length !in 0..(adif.length - at)) break
        if (name == "CALL") {
            val call = adif.substring(at, at + length).trim().uppercase()
            if (call.isNotEmpty()) add(call)
        }
        at += length
    }
}
