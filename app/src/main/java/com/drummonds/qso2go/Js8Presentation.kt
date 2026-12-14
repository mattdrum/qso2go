package com.drummonds.qso2go

// A raw JS8 frame is the 12-character payload before text unpacking.
private val rawJs8Frame = Regex("[0-9A-Za-z+\\-]{12}")

fun displayHeardText(text: String, mode: String?): String =
    if (mode == "JS8" && rawJs8Frame.matches(text)) "Raw JS8 frame: $text" else text

@Suppress("UNUSED_PARAMETER")
fun displayHeardCall(call: String?, mode: String?): String = call ?: "unknown call"

fun displayJs8DecodeResult(result: String): String =
    if (result == "no decode") result else result.lineSequence().joinToString("\n") { displayHeardText(it, "JS8") }
