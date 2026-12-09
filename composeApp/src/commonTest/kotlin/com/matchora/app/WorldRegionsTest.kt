package com.matchora.app

import com.matchora.app.state.GeocodedRegion
import com.matchora.app.state.canonicalProvinceName
import com.matchora.app.state.countryFlag
import com.matchora.app.state.countryOfProvince
import com.matchora.app.state.countryProvinces
import com.matchora.app.state.defaultProvinceOf
import com.matchora.app.state.provincesOf
import com.matchora.app.state.resolveGeocodedRegion
import com.matchora.app.state.turkeyCities
import com.matchora.app.state.worldCountryCodes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorldRegionsTest {
    @Test fun everyCountryListsItsOwnProvinces() {
        assertEquals(turkeyCities, provincesOf("TR"))
        assertEquals(16, provincesOf("de").size)
        assertTrue("Bayern" in provincesOf("DE"))
        assertTrue("California" in provincesOf("US"))
        assertTrue(provincesOf("DE").none { it in turkeyCities })
        assertTrue(provincesOf("ZZ").isEmpty())
        assertTrue(worldCountryCodes.size > 200)
        worldCountryCodes.forEach { code ->
            val names = provincesOf(code)
            assertTrue(names.isNotEmpty(), code)
            assertEquals(names.size, names.distinct().size, code)
            assertTrue(names.none { it.isBlank() }, code)
            assertTrue(defaultProvinceOf(code) in names, code)
        }
    }

    @Test fun everyCountryHasAFlag() {
        assertEquals("🇹🇷", countryFlag("TR"))
        assertEquals("🇩🇪", countryFlag("de"))
        assertEquals("🇺🇸", countryFlag(" us "))
        assertEquals("", countryFlag("Türkiye"))
        assertEquals("", countryFlag(null))
        assertEquals(worldCountryCodes.size, worldCountryCodes.map(::countryFlag).filter { it.length == 4 }.distinct().size)
    }

    @Test fun pickersStartOnTheCapitalsProvince() {
        assertEquals("İstanbul", defaultProvinceOf("TR"))
        assertEquals("Berlin", defaultProvinceOf("DE"))
        assertEquals("Paris", defaultProvinceOf("FR"))
        assertEquals("Tokyo", defaultProvinceOf("JP"))
        assertNull(defaultProvinceOf("ZZ"))
    }

    @Test fun otherSpellingsResolveToTheListedName() {
        assertEquals("Bayern", canonicalProvinceName("Bavaria", "DE"))
        assertEquals("Bayern", canonicalProvinceName("bavyera", "de"))
        assertEquals("California", canonicalProvinceName("CA", "US"))
        assertEquals("Tokyo", canonicalProvinceName("東京都", "JP"))
        assertEquals("São Paulo", canonicalProvinceName("Sao Paulo", "BR"))
        assertEquals("İstanbul", canonicalProvinceName("Istanbul", "TR"))
        assertEquals("İstanbul", canonicalProvinceName("istanbul", null))
        // A place the country does not list is kept as typed.
        assertEquals("Atlantis", canonicalProvinceName(" Atlantis ", "DE"))
        assertEquals("", canonicalProvinceName("  ", "DE"))
    }

    @Test fun searchIgnoresAccentsAndFindsOtherSpellings() {
        assertEquals(listOf("São Paulo"), countryProvinces("BR")!!.search("sao pau"))
        val germany = countryProvinces("DE")!!
        assertTrue("Bayern" in germany.search("bava"))
        assertEquals("Berlin", germany.search("ber").first())
        assertEquals(germany.names, germany.search(" "))
        assertTrue(germany.search("zzz").isEmpty())
    }

    @Test fun aProvinceNameTellsItsCountry() {
        assertEquals("DE", countryOfProvince("Bayern"))
        assertEquals("TR", countryOfProvince("İstanbul", preferred = "DE"))
        // Limburg is a province of both; the country the user is in decides.
        assertEquals("NL", countryOfProvince("Limburg", preferred = "NL"))
        assertEquals("BE", countryOfProvince("Limburg", preferred = "BE"))
        assertNull(countryOfProvince("Limburg", preferred = "TR"))
        assertNull(countryOfProvince("Atlantis"))
    }

    @Test fun geocodedAddressesUseTheLevelTheCountryLists() {
        // Germany lists states: the first address part is the province.
        assertEquals(GeocodedRegion("Bayern", "Munich"), resolveGeocodedRegion("DE", "Bavaria", null, "Munich", "Altstadt"))
        // France lists departments, the geocoder's second part; the city of Paris is not its own district.
        assertEquals(GeocodedRegion("Paris", "Louvre"), resolveGeocodedRegion("FR", "Île-de-France", "Paris", "Paris", "Louvre"))
        // United States: the geocoder reports the state by its postal code.
        assertEquals(GeocodedRegion("California", "San Francisco"), resolveGeocodedRegion("US", "CA", null, "San Francisco", "SoMa"))
        // Türkiye keeps its own rule and spelling.
        assertEquals(GeocodedRegion("İstanbul", "Kadıköy"), resolveGeocodedRegion("TR", "Istanbul", "Kadıköy", "Istanbul", "Moda"))
        assertEquals(GeocodedRegion("İstanbul", "Kadıköy"), resolveGeocodedRegion(null, "Istanbul", "Kadıköy", null, null))
        // Nothing the country lists: the address is used as reported.
        assertEquals(GeocodedRegion("Somewhere", "Town"), resolveGeocodedRegion("DE", "Somewhere", null, "Town", null))
        assertEquals(GeocodedRegion(null, null), resolveGeocodedRegion("DE", null, " ", null, null))
        assertEquals(GeocodedRegion("Pin", null), resolveGeocodedRegion("DE", null, null, null, null, placeName = "Pin"))
    }
}
