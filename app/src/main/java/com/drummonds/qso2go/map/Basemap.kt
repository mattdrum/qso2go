// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream

class Basemap(val layers: Map<String, BasemapLayer>) {
    companion object {
        fun read(input: InputStream): Basemap {
            val data = DataInputStream(input)
            try {
                require(data.readInt() == 0x5132474D) { "Invalid basemap magic" } // Q2GM
                require(data.readInt() == 1) { "Unsupported basemap version" }
            } catch (e: EOFException) {
                throw IllegalArgumentException("Incomplete basemap header", e)
            }
            val layers = buildMap {
                repeat(data.readInt().also { require(it >= 0) }) {
                    val name = data.readUTF()
                    val kind = data.readUnsignedByte()
                    require(kind in 0..1) { "Invalid basemap layer kind" }
                    val rings = List(data.readInt()) {
                        val points = data.readInt()
                        require(points in 0..Int.MAX_VALUE / 2)
                        FloatArray(points * 2) { data.readShort() / 180f }
                    }
                    put(name, BasemapLayer(name, kind == 0, rings))
                }
            }
            return Basemap(layers)
        }
    }
}

class BasemapLayer(val name: String, val polygons: Boolean, val rings: List<FloatArray>)
