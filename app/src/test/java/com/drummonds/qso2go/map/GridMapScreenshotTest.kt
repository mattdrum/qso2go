// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go.map

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.drummonds.qso2go.HeardDecode
import com.drummonds.qso2go.parseHeardDecode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class GridMapScreenshotTest {
    init { System.setProperty("roborazzi.test.record", "true") }

    @get:Rule val rule = createComposeRule()

    private fun render(
        camera: MapCamera? = null,
        filter: MapFilter = MapFilter(),
        selected: String? = null,
        selectedGrid: String? = null,
        heard: List<HeardDecode> = GridMapSamples.heard,
        adif: String = GridMapSamples.adif,
    ) {
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Color(0xFF0E1114), surface = Color(0xFF1A1F24),
                primary = Color(0xFFE0A100), onBackground = Color(0xFFE8EEF2),
                onSurface = Color(0xFFE8EEF2), onPrimary = Color(0xFF0E1114),
                onSurfaceVariant = Color(0xFFB4C0C8), outline = Color(0xFF7D8A93),
                surfaceVariant = Color(0xFF232A31),
            )) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    GridMapScreen(
                        heard = heard,
                        adif = adif,
                        myGrid = GridMapSamples.myGrid,
                        myCall = GridMapSamples.myCall,
                        nowMillis = { GridMapSamples.now },
                        initialCamera = camera,
                        initialFilter = filter,
                        initialSelectedCall = selected,
                        initialSelectedGrid = selectedGrid,
                    )
                }
            }
        }
    }

    private fun shot(name: String) = rule.onRoot().captureRoboImage("build/outputs/ui-shots/$name.png")

    @Test fun gridLabelsToggle() {
        render(MapCamera.centeredOn(gridCenter("EM86")!!, 15_000.0))
        val labels = rule.onNodeWithContentDescription("Grid labels")
        val grid = rule.onNodeWithContentDescription("Grid")

        labels.assertExists().performScrollTo()
            .assertIsNotSelected().assertHasClickAction().assertHeightIsAtLeast(48.dp)
        rule.onNode(SemanticsMatcher.expectValue(GridLabelsShown, false)).assertExists()

        labels.performClick().assertIsSelected()
        rule.onNode(SemanticsMatcher.expectValue(GridLabelsShown, true)).assertExists()

        labels.performClick().assertIsNotSelected()
        rule.onNode(SemanticsMatcher.expectValue(GridLabelsShown, false)).assertExists()

        labels.performClick()
        grid.performScrollTo().performClick().assertIsNotSelected()
        labels.assertIsSelected()
        rule.onNode(SemanticsMatcher.expectValue(GridLabelsShown, false)).assertExists()
    }

    @Test fun world() {
        val home = gridCenter(GridMapSamples.myGrid)!!
        render(MapCamera.centeredOn(LatLon(25.0, home.lon), 1.0))
        shot("map-01-world")
    }

    @Test fun northAmerica() {
        render(MapCamera.centeredOn(gridCenter("EM86")!!, 15_000.0))
        shot("map-02-north-america")
    }

    @Test fun europe() {
        render(MapCamera.centeredOn(LatLon(50.0, 9.0), 14_000.0))
        shot("map-03-europe")
    }

    @Test fun selected() {
        val home = gridCenter(GridMapSamples.myGrid)!!
        val station = gridCenter(GridMapSamples.selectedGrid)!!
        val route = greatCirclePoints(home, station)
        val centerX = (Mercator.x(home.lon) + Mercator.x(station.lon)) / 2
        val centerY = (route.minOf { Mercator.y(it.lat) } + route.maxOf { Mercator.y(it.lat) }) / 2
        render(MapCamera(centerX, centerY, 3_000.0), selected = GridMapSamples.selectedCall)
        rule.onNodeWithText(GridMapSamples.selectedCall).assertIsDisplayed()
        shot("map-04-selected")
    }

    private fun routeHeard(): List<HeardDecode> {
        fun decode(text: String, utc: String = "17:03:00") =
            parseHeardDecode(text, utc, "20m", "FT8", "14.074")!!.copy(utcDate = "20261214")

        return listOf(
            decode("CQ G4QXV IO91"),
            decode("CQ DL9QXV JO51"),
            decode("CQ JA1QXV PM95"),
            decode("CQ VK2QXV QF56"),
            decode("CQ K1QXZ FN31"),
            decode("G4QXV JA1QXV -10", "17:03:30"),
            decode("K1QXZ W9XYZ RR73", "17:03:45"),
            decode("CQ ZS6QXV"),
        )
    }

    @Test fun routes() {
        val home = gridCenter(GridMapSamples.myGrid)!!
        render(MapCamera.centeredOn(LatLon(25.0, home.lon), 900.0), heard = routeHeard(), adif = "")
        shot("map-05-routes")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w891dp-h411dp-xxhdpi")
    fun routesWorld() {
        val home = gridCenter(GridMapSamples.myGrid)!!
        render(MapCamera.centeredOn(LatLon(30.0, home.lon), 891.0), heard = routeHeard(), adif = "")
        shot("map-05-routes-world")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w891dp-h411dp-xxhdpi")
    fun routesPacific() {
        render(MapCamera.centeredOn(LatLon(30.0, 180.0), 891.0), heard = routeHeard(), adif = "")
        shot("map-05-routes-pacific")
    }

    @Test fun liveOnly() {
        render(filter = MapFilter(view = MapView.LIVE))
        shot("map-05-live-only")
    }

    @Test fun logbook40m() {
        render(filter = MapFilter(band = "40m", view = MapView.LOGBOOK))
        shot("map-06-logbook-40m")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w891dp-h411dp-xxhdpi")
    fun landscape() {
        render(MapCamera.centeredOn(LatLon(38.0, -43.0), 5600.0))
        shot("map-07-landscape")
    }

    @Test fun gridSheet() {
        val grid = GridMapSamples.sheetGrid
        val camera = MapCamera.centeredOn(gridCenter(grid)!!, 6000.0)
        render(camera, selectedGrid = grid)
        rule.onNodeWithText("$grid · 3 stations").assertIsDisplayed()
        shot("map-08-grid-sheet")
        rule.onNodeWithText("K1QXZ").performClick()
        rule.onNodeWithContentDescription("Back to grid details").performClick()
        rule.onNodeWithText("$grid · 3 stations").assertIsDisplayed()
    }

    @Test fun zoomAndStationDetailsStayReceiveOnly() {
        render(selected = GridMapSamples.selectedCall)
        val prohibited = Regex("transmit|reply|call him|enable tx", RegexOption.IGNORE_CASE)
        rule.onAllNodes(SemanticsMatcher("transmit-related text") { node ->
            node.config.contains(SemanticsProperties.Text) &&
                node.config[SemanticsProperties.Text].any { prohibited.containsMatchIn(it.text) }
        }, useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithContentDescription("Zoom in").performClick()
        rule.onNodeWithText("Heard ", substring = true).assertIsDisplayed()
    }
}
