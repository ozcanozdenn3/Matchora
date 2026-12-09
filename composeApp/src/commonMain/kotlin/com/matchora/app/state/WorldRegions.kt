package com.matchora.app.state

/** The country the app started in; its province list lives in [turkeyCities]. */
const val HomeCountryCode = "TR"

private val letterFold: Map<Char, Char> by lazy {
    buildMap { for (index in worldLetterFoldPairs.indices step 2) put(worldLetterFoldPairs[index], worldLetterFoldPairs[index + 1]) }
}

/** Key for comparing place names of any country: case, Turkish letters and Latin accents are ignored. */
fun regionSearchKey(value: String?): String {
    val key = canonicalTurkishKey(value)
    if (key.isEmpty()) return ""
    return buildString(key.length) {
        for (ch in key) if (ch !in '̀'..'ͯ') append(letterFold[ch] ?: ch)
    }
}

fun normalizedCountryCode(value: String?): String? =
    value?.trim()?.uppercase()?.takeIf { it.length == 2 && it.all { ch -> ch in 'A'..'Z' } }

/** The flag of a country as an emoji (two regional indicator letters); empty when the code is not a country code. */
fun countryFlag(countryCode: String?): String {
    val code = normalizedCountryCode(countryCode) ?: return ""
    return buildString(4) { for (ch in code) { append('\uD83C'); append((0xDDE6 + (ch - 'A')).toChar()) } }
}

/** The provinces of one country, with the other spellings each of them is known by. */
class CountryProvinces internal constructor(rows: List<List<String>>) {
    val names: List<String> = rows.map { it.first() }
    private val searchKeys: List<List<String>> = rows.map { row -> row.map(::regionSearchKey) }
    private val byKey: Map<String, String> = buildMap {
        rows.forEachIndexed { index, row -> put(searchKeys[index].first(), row.first()) }
        rows.forEachIndexed { index, row -> searchKeys[index].drop(1).forEach { key -> if (!containsKey(key)) put(key, row.first()) } }
    }

    /** The listed spelling of [raw], or null when this country has no such province. */
    fun canonical(raw: String?): String? = byKey[regionSearchKey(raw)]

    /** Provinces whose name or another spelling contains [query]; names starting with it come first. */
    fun search(query: String): List<String> {
        val needle = regionSearchKey(query)
        if (needle.isEmpty()) return names
        val matches = names.indices.filter { index -> searchKeys[index].any { it.contains(needle) } }
        return matches.sortedBy { index -> if (searchKeys[index].first().startsWith(needle)) 0 else 1 }.map { names[it] }
    }
}

private val provinceCache = mutableMapOf<String, CountryProvinces?>()

fun countryProvinces(countryCode: String?): CountryProvinces? {
    val code = normalizedCountryCode(countryCode) ?: return null
    return provinceCache.getOrPut(code) {
        when (code) {
            HomeCountryCode -> CountryProvinces(turkeyCities.map { listOf(it) })
            else -> worldProvinceRows[code]?.let { chunks -> CountryProvinces(chunks.flatMap { it.split('|') }.map { it.split('~') }) }
        }
    }
}

fun provincesOf(countryCode: String?): List<String> = countryProvinces(countryCode)?.names.orEmpty()

/** Every country the pickers can list provinces for. */
val worldCountryCodes: List<String> by lazy { (worldProvinceRows.keys + HomeCountryCode).sorted() }

/** The listed spelling of a province in [countryCode], or the trimmed input when it is not listed there. */
fun canonicalProvinceName(raw: String?, countryCode: String?): String {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return ""
    val code = normalizedCountryCode(countryCode)
    if (code == null || code == HomeCountryCode) return canonicalTurkishCityName(trimmed)
    return countryProvinces(code)?.canonical(trimmed) ?: trimmed
}

/** The province a country's pickers start on: the one its capital is in. */
fun defaultProvinceOf(countryCode: String?): String? {
    val code = normalizedCountryCode(countryCode) ?: return null
    if (code == HomeCountryCode) return "İstanbul"
    return worldDefaultProvince[code] ?: provincesOf(code).firstOrNull()
}

/** Province key to the countries listing it; most names belong to exactly one. */
private val provinceCountries: Map<String, List<String>> by lazy {
    val index = mutableMapOf<String, MutableList<String>>()
    turkeyCities.forEach { index.getOrPut(regionSearchKey(it)) { mutableListOf() }.add(HomeCountryCode) }
    worldProvinceRows.forEach { (code, chunks) ->
        chunks.forEach { chunk ->
            chunk.split('|').forEach { row -> index.getOrPut(regionSearchKey(row.substringBefore('~'))) { mutableListOf() }.add(code) }
        }
    }
    index
}

/**
 * The country [city] is a province of. A name shared by several countries resolves to [preferred]
 * when it is one of them, then to the home country; otherwise it stays unknown.
 */
fun countryOfProvince(city: String?, preferred: String? = null): String? {
    val owners = provinceCountries[regionSearchKey(city)] ?: return null
    val wanted = normalizedCountryCode(preferred)
    return when {
        wanted != null && wanted in owners -> wanted
        owners.size == 1 -> owners.first()
        HomeCountryCode in owners -> HomeCountryCode
        else -> null
    }
}

data class GeocodedRegion(val city: String?, val district: String?)

/**
 * Turns the parts of a reverse-geocoded address into the app's city (province) and district.
 * Parts run from the most general to the most specific. Countries differ in which level their
 * province list uses (French departments and Italian provinces are the geocoder's second level),
 * so the city is the first part the country lists and the district is the next finer part.
 */
fun resolveGeocodedRegion(
    countryCode: String?,
    admin: String?,
    subAdmin: String?,
    locality: String?,
    subLocality: String?,
    placeName: String? = null
): GeocodedRegion {
    val parts = listOf(admin, subAdmin, locality, subLocality).map { it?.trim()?.takeIf(String::isNotBlank) }
    val code = normalizedCountryCode(countryCode)
    val provinces = if (code == null || code == HomeCountryCode) null else countryProvinces(code)
    if (provinces != null) {
        for (index in 0..2) {
            val city = provinces.canonical(parts[index]) ?: continue
            val cityKey = regionSearchKey(city)
            val partKey = regionSearchKey(parts[index])
            val district = parts.drop(index + 1).firstOrNull { it != null && regionSearchKey(it).let { key -> key != cityKey && key != partKey } }
            return GeocodedRegion(city, district)
        }
    }
    val city = parts[0] ?: parts[2] ?: parts[1] ?: placeName?.trim()?.takeIf(String::isNotBlank)
    val district = parts[1] ?: parts[2] ?: parts[3]
    return GeocodedRegion(city?.let { canonicalProvinceName(it, code) }, district)
}
