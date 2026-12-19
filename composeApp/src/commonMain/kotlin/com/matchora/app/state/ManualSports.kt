package com.matchora.app.state

import com.matchora.app.domain.Sport

// A branch that is not in the catalog is stored as Sport.CUSTOM plus the name its author typed.
// Single-branch records (team, memory, listing, tournament) carry one name, branch lists (community, venue,
// passport) up to five. Filters know nothing about names: there the manual branch stays "Özel / Diğer".

/** Most typed names a branch list carries. */
const val MANUAL_SPORT_NAMES_MAX = 5

/** Shown by a form whose manual branch has no usable name. */
const val MANUAL_SPORT_NAME_REQUIRED = "Özel branş adı 2–60 karakter olmalı."

/** Shown when a branch list already holds [MANUAL_SPORT_NAMES_MAX] typed names. */
const val MANUAL_SPORT_NAMES_FULL = "En fazla 5 özel branş adı ekleyebilirsin."

/** The typed name to show for a manual branch, or null when the catalog label applies. */
fun typedSportName(sport: Sport?, customName: String?): String? =
    customName?.trim()?.takeIf { sport == Sport.CUSTOM && it.isNotEmpty() }

/** Label of a branch on a record: the typed name of a manual branch, otherwise the catalog label. */
fun sportDisplayLabel(sport: Sport, customName: String?): String = typedSportName(sport, customName) ?: sport.label

/** One branch as a record shows it. [typed] marks a name a person wrote: it is shown as written, never translated. */
data class SportBadge(val sport: Sport, val label: String, val typed: Boolean = false) {
    val emoji: String get() = sport.emoji
}

/** A branch list as it is shown: the manual branch appears once per typed name, or as "Özel / Diğer" without one. */
fun sportBadges(sports: List<Sport>, customNames: List<String>): List<SportBadge> {
    val names = customNames.map { it.trim() }.filter { it.isNotEmpty() }
    return sports.flatMap { sport ->
        if (sport == Sport.CUSTOM && names.isNotEmpty()) names.map { SportBadge(sport, it, typed = true) }
        else listOf(SportBadge(sport, sport.label))
    }
}

/**
 * [names] with one more typed name, at the end or at the front ([first]). A name that is already there (case and
 * spacing ignored) changes nothing. Null when the name cannot be used or the list is full.
 */
fun addManualSportName(names: List<String>, input: String, first: Boolean = false): List<String>? {
    val name = manualSportName(input) ?: return null
    val key = sportSearchKey(name)
    return when {
        names.any { sportSearchKey(it) == key } -> names
        names.size >= MANUAL_SPORT_NAMES_MAX -> null
        first -> listOf(name) + names
        else -> names + name
    }
}

/** Form check of a single branch: the text to show when the manual branch has no usable name, otherwise null. */
fun manualSportNameError(sport: Sport, customName: String?): String? =
    if (sport == Sport.CUSTOM && manualSportName(customName.orEmpty()) == null) MANUAL_SPORT_NAME_REQUIRED else null

/** Form check of a branch list: the manual branch needs at least one usable name. */
fun manualSportNamesError(sports: List<Sport>, customNames: List<String>): String? =
    if (Sport.CUSTOM in sports && customNames.none { manualSportName(it) != null }) MANUAL_SPORT_NAME_REQUIRED else null
