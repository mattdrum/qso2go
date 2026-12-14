package com.drummonds.qso2go

// A CRC-valid JS8 frame and a syntactically plausible Varicode unpack do not
// authenticate its sender or prove a complete, human-readable contact.
private val rawJs8Frame = Regex("[0-9A-Za-z+\\-]{12}")

fun displayHeardText(text: String, mode: String?): String = when {
    mode != "JS8" -> text
    rawJs8Frame.matches(text) -> "Raw JS8 frame: $text"
    else -> "JS8 frame (unverified): $text"
}

fun displayHeardCall(call: String?, mode: String?): String = when {
    call == null -> "unknown call"
    mode == "JS8" -> "unverified call: $call"
    else -> call
}

fun displayJs8DecodeResult(result: String): String =
    if (result == "no decode") result else result.lineSequence().joinToString("\n") { displayHeardText(it, "JS8") }
