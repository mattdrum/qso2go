// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import android.content.Context

object MapAssets {
    private var base: Basemap? = null
    private var countries: CtyDat? = null
    private var triedCountries = false

    @Synchronized
    fun basemap(context: Context): Basemap =
        base ?: context.assets.open("map/basemap.bin").buffered().use(Basemap::read).also { base = it }

    @Synchronized
    fun cty(context: Context): CtyDat? {
        if (!triedCountries) {
            countries = try {
                context.assets.open("map/cty.dat").bufferedReader().use { CtyDat.parse(it.readText()) }
            } catch (_: Exception) {
                null
            }
            triedCountries = true
        }
        return countries
    }
}
