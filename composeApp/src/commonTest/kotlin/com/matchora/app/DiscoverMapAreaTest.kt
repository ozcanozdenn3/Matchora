package com.matchora.app

import com.matchora.app.state.DemoData
import com.matchora.app.state.EventGeoPoint
import com.matchora.app.ui.components.MapArea
import com.matchora.app.ui.components.MapRegion
import com.matchora.app.ui.components.area
import com.matchora.app.ui.screens.mapCarouselEvents
import kotlin.test.*

class DiscoverMapAreaTest {
    private val istanbulHome = EventGeoPoint(41.01, 28.98)
    private val mersinCentre = EventGeoPoint(36.81, 34.64)

    private fun listing(id: String, city: String, point: EventGeoPoint?) =
        DemoData.events.first().copy(id = id, city = city, approximateLocation = point, meetingLocation = null)

    private fun lookingAt(point: EventGeoPoint, span: Double = 0.03) = MapRegion(point.latitude, point.longitude, span, span).area()!!

    @Test fun aPlaceIsWhatIsOnScreenButNeverLessThanItsSurroundings() {
        val close = lookingAt(istanbulHome)
        assertTrue(close.contains(41.10, 29.10))
        assertFalse(close.contains(41.30, 28.98))
        assertFalse(close.contains(41.01, 29.40))
        val wide = lookingAt(EventGeoPoint(39.0, 35.0), span = 16.0)
        assertTrue(wide.contains(istanbulHome.latitude, istanbulHome.longitude))
        assertTrue(wide.contains(mersinCentre.latitude, mersinCentre.longitude))
        assertNull(MapRegion(Double.NaN, 29.0, 1.0, 1.0).area())
        assertNull(MapRegion(41.0, 29.0, Double.POSITIVE_INFINITY, 1.0).area())
    }

    @Test fun aSmallMoveStaysInsideWhatWasLoaded() {
        val loaded = lookingAt(istanbulHome).grown()
        assertTrue(loaded.contains(lookingAt(istanbulHome)))
        assertTrue(loaded.contains(lookingAt(EventGeoPoint(41.05, 29.03))))
        assertFalse(loaded.contains(lookingAt(mersinCentre)))
        assertEquals(MapArea(-90.0, -180.0, 90.0, 180.0), MapArea(-80.0, -170.0, 80.0, 170.0).grown())
    }

    @Test fun cardsFollowTheMapToAnotherCity() {
        val kadikoy = listing("kadikoy", "İstanbul", EventGeoPoint(40.99, 29.03))
        val silivri = listing("silivri", "İstanbul", EventGeoPoint(41.07, 28.25))
        val online = listing("online", "İstanbul", null)
        val mezitli = listing("mezitli", "Mersin", EventGeoPoint(36.75, 34.53))
        val city = listOf(kadikoy, silivri, online)
        val all = listOf(kadikoy, mezitli, silivri, online)
        fun cards(area: MapArea?) = mapCarouselEvents(city, all, "İstanbul", area, istanbulHome).map { it.id }

        // Before the map reports anything, and while it rests at the chosen place: the city's own listings.
        assertEquals(listOf("kadikoy", "silivri", "online"), cards(null))
        assertEquals(listOf("kadikoy", "silivri", "online"), cards(lookingAt(istanbulHome)))
        // Moved inside the city: the list is still the city's.
        assertEquals(listOf("kadikoy", "silivri", "online"), cards(lookingAt(EventGeoPoint(41.07, 28.25))))
        // Dragged to Mersin: only what is there.
        assertEquals(listOf("mezitli"), cards(lookingAt(mersinCentre)))
        // Dragged somewhere with nothing around.
        assertEquals(emptyList(), cards(lookingAt(EventGeoPoint(39.92, 32.85))))
        // Zoomed out over the whole country: everything, in the usual order.
        assertEquals(listOf("kadikoy", "mezitli", "silivri", "online"), cards(lookingAt(EventGeoPoint(39.0, 35.0), span = 16.0)))
    }
}
