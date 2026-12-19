package com.matchora.app.state

import com.matchora.app.domain.Sport

private val groupActivity = listOf("Grup · 6 kişi", "Grup · 12 kişi", "Grup · 20 kişi")
private val smallTable = listOf("Grup · 4 kişi", "Grup · 6 kişi", "Grup · 8 kişi")
private val lobby = listOf("Grup · 4 kişi", "Grup · 8 kişi", "Grup · 12 kişi")

/**
 * Formats are shared by the demo creation UI; group activities do not imply opposing teams.
 * Only two shapes exist: "NvN" (two sides) and "Grup · N kişi" (one group). The first entry is the default
 * unless [defaultFormatForSport] says otherwise.
 */
fun formatsForSport(sport: Sport): List<String> = when (sport) {
    // Team sports
    Sport.FOOTBALL -> listOf("5v5", "6v6", "7v7", "11v11")
    Sport.FUTSAL, Sport.BEACH_SOCCER -> listOf("5v5")
    Sport.BASKETBALL -> listOf("1v1", "2v2", "3v3", "5v5")
    Sport.VOLLEYBALL -> listOf("2v2", "4v4", "6v6")
    Sport.BEACH_VOLLEYBALL -> listOf("2v2", "4v4")
    Sport.HANDBALL, Sport.WATER_POLO, Sport.NETBALL, Sport.KABADDI, Sport.JEREED, Sport.AMPUTEE_FOOTBALL -> listOf("7v7")
    Sport.RUGBY -> listOf("7v7", "15v15")
    Sport.AMERICAN_FOOTBALL, Sport.HOCKEY, Sport.CRICKET -> listOf("11v11")
    Sport.FLAG_FOOTBALL, Sport.ULTIMATE_FRISBEE -> listOf("5v5", "7v7")
    Sport.BASEBALL, Sport.SOFTBALL -> listOf("9v9")
    Sport.ICE_HOCKEY, Sport.DODGEBALL, Sport.SITTING_VOLLEYBALL -> listOf("6v6")
    Sport.LACROSSE -> listOf("6v6", "10v10")
    Sport.KORFBALL -> listOf("4v4", "8v8")
    Sport.FOOTBALL_TENNIS -> listOf("1v1", "2v2", "3v3")
    Sport.SEPAK_TAKRAW -> listOf("2v2", "3v3")
    Sport.CURLING -> listOf("2v2", "4v4")
    Sport.POLO -> listOf("3v3", "4v4")
    Sport.WHEELCHAIR_BASKETBALL -> listOf("3v3", "5v5")
    Sport.GOALBALL -> listOf("3v3")
    Sport.PAINTBALL -> listOf("5v5", "7v7", "10v10")
    Sport.AIRSOFT -> listOf("5v5", "10v10", "Grup · 20 kişi")
    Sport.DRAGON_BOAT -> listOf("Grup · 12 kişi", "Grup · 22 kişi")
    // Racket and one-on-one
    Sport.TENNIS, Sport.PADEL, Sport.TABLE_TENNIS, Sport.BADMINTON, Sport.SQUASH, Sport.PICKLEBALL, Sport.BEACH_TENNIS,
    Sport.TABLE_FOOTBALL, Sport.ESPORTS_FC, Sport.CHESS, Sport.ESPORTS_CLASH_ROYALE -> listOf("1v1", "2v2")
    Sport.BOCCE, Sport.BOCCIA -> listOf("1v1", "2v2", "3v3")
    // Combat: sparring arts pair up, practice arts train as a group
    Sport.BOXING, Sport.KICKBOXING, Sport.WRESTLING, Sport.JUDO, Sport.KARATE, Sport.TAEKWONDO, Sport.FENCING,
    Sport.MUAY_THAI, Sport.MMA, Sport.OIL_WRESTLING, Sport.ARM_WRESTLING, Sport.BRAZILIAN_JIU_JITSU, Sport.KENDO,
    Sport.AXE_THROWING, Sport.SPEEDCUBING -> listOf("1v1", "Grup · 6 kişi")
    Sport.AIKIDO, Sport.KUNG_FU, Sport.KRAV_MAGA, Sport.CAPOEIRA -> listOf("Grup · 6 kişi", "Grup · 12 kişi", "1v1")
    // Small crews
    Sport.ARTISTIC_SWIMMING -> listOf("Grup · 2 kişi", "Grup · 8 kişi")
    Sport.RAFTING -> listOf("Grup · 6 kişi", "Grup · 8 kişi", "Grup · 12 kişi")
    Sport.MINI_GOLF -> smallTable
    // Team shooters and MOBAs
    Sport.ESPORTS_VALORANT, Sport.ESPORTS_LOL, Sport.ESPORTS_CS2, Sport.ESPORTS_MOBILE_LEGENDS, Sport.ESPORTS_WILD_RIFT,
    Sport.ESPORTS_HONOR_OF_KINGS, Sport.ESPORTS_ARENA_OF_VALOR, Sport.ESPORTS_R6 -> listOf("5v5")
    Sport.ESPORTS_DOTA2 -> listOf("5v5", "1v1")
    Sport.ESPORTS_STANDOFF2 -> listOf("5v5", "2v2")
    Sport.ESPORTS_OVERWATCH -> listOf("5v5", "6v6")
    Sport.ESPORTS_MARVEL_RIVALS -> listOf("6v6")
    Sport.ESPORTS_BRAWL_STARS -> listOf("3v3", "5v5", "Grup · 2 kişi")
    Sport.ESPORTS_ROCKET_LEAGUE -> listOf("3v3", "2v2", "1v1")
    Sport.ESPORTS_CLASH_OF_CLANS -> listOf("5v5", "10v10", "15v15", "20v20")
    // Battle royale: squad, trio or duo
    Sport.ESPORTS_PUBG_MOBILE, Sport.ESPORTS_FREE_FIRE -> listOf("Grup · 4 kişi", "Grup · 2 kişi", "4v4")
    Sport.ESPORTS_PUBG -> listOf("Grup · 4 kişi", "Grup · 2 kişi")
    Sport.ESPORTS_APEX -> listOf("Grup · 3 kişi", "Grup · 2 kişi")
    Sport.ESPORTS_FORTNITE -> listOf("Grup · 4 kişi", "Grup · 3 kişi", "Grup · 2 kişi")
    Sport.ESPORTS_COD -> listOf("Grup · 4 kişi", "Grup · 3 kişi", "Grup · 2 kişi", "6v6")
    Sport.ESPORTS_COD_MOBILE -> listOf("5v5", "Grup · 4 kişi", "Grup · 2 kişi")
    // Sports, fighting, strategy and card games
    Sport.ESPORTS_FC_MOBILE, Sport.ESPORTS_TEKKEN, Sport.ESPORTS_STREET_FIGHTER, Sport.ESPORTS_MORTAL_KOMBAT,
    Sport.ESPORTS_HEARTHSTONE, Sport.BACKGAMMON, Sport.GO_GAME, Sport.CHECKERS, Sport.MANGALA -> listOf("1v1")
    Sport.ESPORTS_EFOOTBALL -> listOf("1v1", "3v3")
    Sport.ESPORTS_NBA2K -> listOf("1v1", "2v2", "3v3", "5v5")
    Sport.ESPORTS_STARCRAFT2, Sport.ESPORTS_AGE_OF_EMPIRES -> listOf("1v1", "2v2", "3v3", "4v4")
    Sport.ESPORTS_TFT -> listOf("Grup · 8 kişi")
    Sport.ESPORTS_MINECRAFT, Sport.ESPORTS_GTA_ONLINE, Sport.ESPORTS_MARIO_KART -> lobby
    Sport.ESPORTS_VR -> listOf("Grup · 2 kişi", "Grup · 4 kişi", "Grup · 6 kişi")
    // Table games
    Sport.OKEY, Sport.BATAK -> listOf("Grup · 4 kişi", "2v2")
    Sport.KING_CARD, Sport.MAHJONG -> listOf("Grup · 4 kişi")
    Sport.BRIDGE -> listOf("2v2")
    Sport.WORD_GAME -> listOf("1v1", "Grup · 4 kişi")
    Sport.BOARD_GAMES, Sport.TABLETOP_RPG -> smallTable
    Sport.TRIVIA -> listOf("Grup · 6 kişi", "Grup · 12 kişi", "1v1")
    // Everything else is done together: runs, rides, classes, outings
    else -> groupActivity
}

fun defaultFormatForSport(sport: Sport): String = when (sport) {
    Sport.FOOTBALL, Sport.ULTIMATE_FRISBEE -> "7v7"
    Sport.BASKETBALL, Sport.SEPAK_TAKRAW -> "3v3"
    Sport.VOLLEYBALL -> "6v6"
    Sport.PADEL, Sport.BEACH_TENNIS, Sport.TABLE_FOOTBALL, Sport.FOOTBALL_TENNIS -> "2v2"
    Sport.CURLING, Sport.POLO -> "4v4"
    Sport.WHEELCHAIR_BASKETBALL -> "5v5"
    else -> formatsForSport(sport).first()
}

fun capacityForFormat(format: String): Int {
    val group = Regex("Grup · (\\d+) kişi").matchEntire(format)?.groupValues?.get(1)?.toIntOrNull()
    if (group != null) return group.coerceIn(2, 40)
    val sides = format.split("v").mapNotNull { it.toIntOrNull() }
    return if (sides.size == 2 && sides.all { it in 1..20 }) sides.sum() else 6
}

fun bookingShare(total: Int, people: Int): Int =
    (total.coerceAtLeast(0) + people.coerceAtLeast(1) - 1) / people.coerceAtLeast(1)
