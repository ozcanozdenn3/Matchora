package com.matchora.app.state

import com.matchora.app.domain.Sport

/** The two tabs of the branch picker. */
enum class SportTab(val label: String) {
    SPORT("Spor"),
    GAME("E-spor & Oyun")
}

/** Branch families in display order. A family lives in one tab; the manual code's family lives in none. */
enum class SportFamily(val label: String, val tab: SportTab?) {
    TEAM("Takım", SportTab.SPORT),
    RACKET("Raket", SportTab.SPORT),
    COMBAT("Dövüş", SportTab.SPORT),
    WATER("Su", SportTab.SPORT),
    WINTER("Kış", SportTab.SPORT),
    OUTDOOR("Açık hava & macera", SportTab.SPORT),
    TRAINING("Antrenman", SportTab.SPORT),
    TARGET("Hedef & beceri", SportTab.SPORT),
    ADAPTIVE("Engelli sporları", SportTab.SPORT),
    MOBILE("Mobil", SportTab.GAME),
    PC_CONSOLE("PC & Konsol", SportTab.GAME),
    MIND("Zeka & masa", SportTab.GAME),
    OTHER("Diğer", null)
}

/**
 * Everything the app knows about one branch.
 * [label] is the Turkish name and the translation key, [order] the position inside the family,
 * [popular] the position in the tab's "Popüler" block (null when it is not there).
 */
internal class SportInfo(
    val label: String,
    val emoji: String,
    val family: SportFamily,
    val order: Int,
    val team: Boolean = false,
    val popular: Int? = null
)

/**
 * The single description of every branch. The `when` has no `else`: a code added to [Sport] does not
 * compile until it is described here, and label, emoji, tab, family, team flag and order all come from this table.
 */
private fun describe(sport: Sport): SportInfo = when (sport) {
    // Spor · Takım
    Sport.FOOTBALL -> SportInfo("Futbol", "⚽", SportFamily.TEAM, 1, team = true, popular = 1)
    Sport.FUTSAL -> SportInfo("Futsal", "🥅", SportFamily.TEAM, 2, team = true)
    Sport.BEACH_SOCCER -> SportInfo("Plaj Futbolu", "🏖️", SportFamily.TEAM, 3, team = true)
    Sport.BASKETBALL -> SportInfo("Basketbol", "🏀", SportFamily.TEAM, 4, team = true, popular = 2)
    Sport.VOLLEYBALL -> SportInfo("Voleybol", "🏐", SportFamily.TEAM, 5, team = true, popular = 3)
    Sport.BEACH_VOLLEYBALL -> SportInfo("Plaj Voleybolu", "🏝️", SportFamily.TEAM, 6, team = true)
    Sport.HANDBALL -> SportInfo("Hentbol", "🤾", SportFamily.TEAM, 7, team = true)
    Sport.RUGBY -> SportInfo("Ragbi", "🏉", SportFamily.TEAM, 8, team = true)
    Sport.AMERICAN_FOOTBALL -> SportInfo("Amerikan Futbolu", "🏈", SportFamily.TEAM, 9, team = true)
    Sport.FLAG_FOOTBALL -> SportInfo("Flag Futbolu", "🚩", SportFamily.TEAM, 10, team = true)
    Sport.BASEBALL -> SportInfo("Beyzbol", "⚾", SportFamily.TEAM, 11, team = true)
    Sport.SOFTBALL -> SportInfo("Softbol", "🥎", SportFamily.TEAM, 12, team = true)
    Sport.CRICKET -> SportInfo("Kriket", "🏏", SportFamily.TEAM, 13, team = true)
    Sport.HOCKEY -> SportInfo("Çim Hokeyi", "🏑", SportFamily.TEAM, 14, team = true)
    Sport.LACROSSE -> SportInfo("Lakros", "🥍", SportFamily.TEAM, 15, team = true)
    Sport.ULTIMATE_FRISBEE -> SportInfo("Ultimate Frizbi", "🥏", SportFamily.TEAM, 16, team = true)
    Sport.NETBALL -> SportInfo("Netbol", "🤾‍♀️", SportFamily.TEAM, 17, team = true)
    Sport.KORFBALL -> SportInfo("Korfbol", "🧺", SportFamily.TEAM, 18, team = true)
    Sport.FOOTBALL_TENNIS -> SportInfo("Ayak Tenisi", "👟", SportFamily.TEAM, 19, team = true)
    Sport.SEPAK_TAKRAW -> SportInfo("Sepak Takraw", "🧶", SportFamily.TEAM, 20, team = true)
    Sport.DODGEBALL -> SportInfo("Yakan Top", "🔴", SportFamily.TEAM, 21, team = true)
    Sport.KABADDI -> SportInfo("Kabaddi", "🤼‍♀️", SportFamily.TEAM, 22, team = true)
    // Spor · Raket
    Sport.TENNIS -> SportInfo("Tenis", "🎾", SportFamily.RACKET, 1, popular = 4)
    Sport.PADEL -> SportInfo("Padel", "🎾", SportFamily.RACKET, 2, popular = 5)
    Sport.TABLE_TENNIS -> SportInfo("Masa Tenisi", "🏓", SportFamily.RACKET, 3, popular = 9)
    Sport.BADMINTON -> SportInfo("Badminton", "🏸", SportFamily.RACKET, 4, popular = 12)
    Sport.SQUASH -> SportInfo("Squash", "🧱", SportFamily.RACKET, 5)
    Sport.PICKLEBALL -> SportInfo("Pickleball", "🥒", SportFamily.RACKET, 6)
    Sport.BEACH_TENNIS -> SportInfo("Plaj Tenisi", "🌴", SportFamily.RACKET, 7)
    // Spor · Dövüş
    Sport.BOXING -> SportInfo("Boks", "🥊", SportFamily.COMBAT, 1)
    Sport.KICKBOXING -> SportInfo("Kick Boks", "🦵", SportFamily.COMBAT, 2)
    Sport.MUAY_THAI -> SportInfo("Muay Thai", "🤛", SportFamily.COMBAT, 3)
    Sport.MMA -> SportInfo("MMA", "👊", SportFamily.COMBAT, 4)
    Sport.WRESTLING -> SportInfo("Güreş", "🤼", SportFamily.COMBAT, 5)
    Sport.OIL_WRESTLING -> SportInfo("Yağlı Güreş", "🏺", SportFamily.COMBAT, 6)
    Sport.ARM_WRESTLING -> SportInfo("Bilek Güreşi", "🤜", SportFamily.COMBAT, 7)
    Sport.JUDO -> SportInfo("Judo", "🥋", SportFamily.COMBAT, 8)
    Sport.KARATE -> SportInfo("Karate", "✋", SportFamily.COMBAT, 9)
    Sport.TAEKWONDO -> SportInfo("Tekvando", "🦶", SportFamily.COMBAT, 10)
    Sport.BRAZILIAN_JIU_JITSU -> SportInfo("Brezilya Jiu-Jitsu", "🤼‍♂️", SportFamily.COMBAT, 11)
    Sport.AIKIDO -> SportInfo("Aikido", "🙇", SportFamily.COMBAT, 12)
    Sport.KUNG_FU -> SportInfo("Kung Fu / Wushu", "🐉", SportFamily.COMBAT, 13)
    Sport.FENCING -> SportInfo("Eskrim", "🤺", SportFamily.COMBAT, 14)
    Sport.KENDO -> SportInfo("Kendo", "⚔️", SportFamily.COMBAT, 15)
    Sport.KRAV_MAGA -> SportInfo("Krav Maga", "🛡️", SportFamily.COMBAT, 16)
    Sport.CAPOEIRA -> SportInfo("Capoeira", "🥁", SportFamily.COMBAT, 17)
    // Spor · Su
    Sport.SWIMMING -> SportInfo("Yüzme", "🏊", SportFamily.WATER, 1, popular = 8)
    Sport.OPEN_WATER_SWIMMING -> SportInfo("Açık Su Yüzme", "🌅", SportFamily.WATER, 2)
    Sport.ARTISTIC_SWIMMING -> SportInfo("Artistik Yüzme", "🩱", SportFamily.WATER, 3)
    Sport.WATER_POLO -> SportInfo("Su Topu", "🤽", SportFamily.WATER, 4, team = true)
    Sport.DIVING -> SportInfo("Dalış", "🤿", SportFamily.WATER, 5)
    Sport.FREEDIVING -> SportInfo("Serbest Dalış", "🐬", SportFamily.WATER, 6)
    Sport.ROWING -> SportInfo("Kürek", "🚣", SportFamily.WATER, 7)
    Sport.CANOEING -> SportInfo("Kano", "🛶", SportFamily.WATER, 8)
    Sport.RAFTING -> SportInfo("Rafting", "🌊", SportFamily.WATER, 9)
    Sport.DRAGON_BOAT -> SportInfo("Dragon Bot", "🐲", SportFamily.WATER, 10, team = true)
    Sport.SAILING -> SportInfo("Yelken", "⛵", SportFamily.WATER, 11)
    Sport.SURFING -> SportInfo("Sörf", "🏄", SportFamily.WATER, 12)
    Sport.WINDSURFING -> SportInfo("Rüzgar Sörfü", "🌬️", SportFamily.WATER, 13)
    Sport.KITESURFING -> SportInfo("Uçurtma Sörfü", "🪁", SportFamily.WATER, 14)
    Sport.SUP -> SportInfo("SUP", "🏄‍♂️", SportFamily.WATER, 15)
    Sport.WATER_SKIING -> SportInfo("Su Kayağı / Wakeboard", "🚤", SportFamily.WATER, 16)
    Sport.SPORT_FISHING -> SportInfo("Sportif Balıkçılık", "🎣", SportFamily.WATER, 17)
    // Spor · Kış
    Sport.SKIING -> SportInfo("Kayak", "🎿", SportFamily.WINTER, 1)
    Sport.CROSS_COUNTRY_SKIING -> SportInfo("Kayaklı Koşu", "⛷️", SportFamily.WINTER, 2)
    Sport.SNOWBOARDING -> SportInfo("Snowboard", "🏂", SportFamily.WINTER, 3)
    Sport.ICE_SKATING -> SportInfo("Buz Pateni", "⛸️", SportFamily.WINTER, 4)
    Sport.ICE_HOCKEY -> SportInfo("Buz Hokeyi", "🏒", SportFamily.WINTER, 5, team = true)
    Sport.CURLING -> SportInfo("Curling", "🥌", SportFamily.WINTER, 6, team = true)
    Sport.SLEDDING -> SportInfo("Kızak", "🛷", SportFamily.WINTER, 7)
    Sport.BIATHLON -> SportInfo("Biatlon", "❄️", SportFamily.WINTER, 8)
    // Spor · Açık hava & macera
    Sport.RUNNING -> SportInfo("Koşu", "🏃", SportFamily.OUTDOOR, 1, popular = 6)
    Sport.TRAIL_RUNNING -> SportInfo("Patika Koşusu", "⛰️", SportFamily.OUTDOOR, 2)
    Sport.WALKING -> SportInfo("Yürüyüş", "🚶", SportFamily.OUTDOOR, 3)
    Sport.HIKING -> SportInfo("Doğa Yürüyüşü", "🥾", SportFamily.OUTDOOR, 4)
    Sport.MOUNTAINEERING -> SportInfo("Dağcılık", "🏔️", SportFamily.OUTDOOR, 5)
    Sport.CLIMBING -> SportInfo("Tırmanış", "🧗", SportFamily.OUTDOOR, 6)
    Sport.CAMPING -> SportInfo("Kamp", "🏕️", SportFamily.OUTDOOR, 7)
    Sport.ORIENTEERING -> SportInfo("Oryantiring", "🧭", SportFamily.OUTDOOR, 8)
    Sport.CYCLING -> SportInfo("Bisiklet", "🚴", SportFamily.OUTDOOR, 9, popular = 10)
    Sport.MOUNTAIN_BIKING -> SportInfo("Dağ Bisikleti", "🚵", SportFamily.OUTDOOR, 10)
    Sport.BMX -> SportInfo("BMX", "🚲", SportFamily.OUTDOOR, 11)
    Sport.TRIATHLON -> SportInfo("Triatlon", "🏅", SportFamily.OUTDOOR, 12)
    Sport.SKATEBOARDING -> SportInfo("Kaykay", "🛹", SportFamily.OUTDOOR, 13)
    Sport.ROLLER_SKATING -> SportInfo("Paten", "🛼", SportFamily.OUTDOOR, 14)
    Sport.SCOOTER -> SportInfo("Scooter", "🛴", SportFamily.OUTDOOR, 15)
    Sport.PARKOUR -> SportInfo("Parkur", "🏙️", SportFamily.OUTDOOR, 16)
    Sport.PARAGLIDING -> SportInfo("Yamaç Paraşütü", "🪂", SportFamily.OUTDOOR, 17)
    Sport.PAINTBALL -> SportInfo("Paintball", "🎨", SportFamily.OUTDOOR, 18)
    Sport.AIRSOFT -> SportInfo("Airsoft", "🥽", SportFamily.OUTDOOR, 19)
    Sport.KARTING -> SportInfo("Karting", "🏎️", SportFamily.OUTDOOR, 20)
    Sport.MOTOCROSS -> SportInfo("Motokros", "🏍️", SportFamily.OUTDOOR, 21)
    Sport.OFF_ROAD -> SportInfo("Off-Road", "🚙", SportFamily.OUTDOOR, 22)
    // Spor · Antrenman
    Sport.FITNESS -> SportInfo("Fitness / GYM", "🏋️", SportFamily.TRAINING, 1, popular = 7)
    Sport.WEIGHTLIFTING -> SportInfo("Halter", "🏋️‍♂️", SportFamily.TRAINING, 2)
    Sport.POWERLIFTING -> SportInfo("Powerlifting", "🦾", SportFamily.TRAINING, 3)
    Sport.BODYBUILDING -> SportInfo("Vücut Geliştirme", "💪", SportFamily.TRAINING, 4)
    Sport.CROSSFIT -> SportInfo("CrossFit", "🔥", SportFamily.TRAINING, 5)
    Sport.HIIT -> SportInfo("HIIT", "⏱️", SportFamily.TRAINING, 6)
    Sport.CALISTHENICS -> SportInfo("Kalistenik", "🤸‍♂️", SportFamily.TRAINING, 7)
    Sport.PILATES_YOGA -> SportInfo("Pilates & Yoga", "🧘", SportFamily.TRAINING, 8, popular = 11)
    Sport.TAI_CHI -> SportInfo("Tai Chi", "☯️", SportFamily.TRAINING, 9)
    Sport.SPINNING -> SportInfo("Spinning", "🌀", SportFamily.TRAINING, 10)
    Sport.AEROBICS -> SportInfo("Aerobik", "🎽", SportFamily.TRAINING, 11)
    Sport.DANCE -> SportInfo("Dans", "💃", SportFamily.TRAINING, 12)
    Sport.ZUMBA -> SportInfo("Zumba", "🎶", SportFamily.TRAINING, 13)
    Sport.GYMNASTICS -> SportInfo("Jimnastik", "🤸", SportFamily.TRAINING, 14)
    Sport.RHYTHMIC_GYMNASTICS -> SportInfo("Ritmik Jimnastik", "🎀", SportFamily.TRAINING, 15)
    Sport.TRAMPOLINE -> SportInfo("Trambolin", "🦘", SportFamily.TRAINING, 16)
    Sport.JUMP_ROPE -> SportInfo("İp Atlama", "➰", SportFamily.TRAINING, 17)
    Sport.ATHLETICS -> SportInfo("Atletizm", "🏟️", SportFamily.TRAINING, 18)
    Sport.CHEERLEADING -> SportInfo("Cheerleading", "📣", SportFamily.TRAINING, 19)
    // Spor · Hedef & beceri
    Sport.GOLF -> SportInfo("Golf", "⛳", SportFamily.TARGET, 1)
    Sport.MINI_GOLF -> SportInfo("Mini Golf", "🏌️", SportFamily.TARGET, 2)
    Sport.ARCHERY -> SportInfo("Okçuluk", "🏹", SportFamily.TARGET, 3)
    Sport.SHOOTING -> SportInfo("Atıcılık", "🔫", SportFamily.TARGET, 4)
    Sport.DARTS -> SportInfo("Dart", "🎯", SportFamily.TARGET, 5)
    Sport.BOWLING -> SportInfo("Bowling", "🎳", SportFamily.TARGET, 6)
    Sport.BILLIARDS -> SportInfo("Bilardo", "🎱", SportFamily.TARGET, 7)
    Sport.BOCCE -> SportInfo("Bocce / Petank", "🔵", SportFamily.TARGET, 8)
    Sport.TABLE_FOOTBALL -> SportInfo("Langırt", "🕹️", SportFamily.TARGET, 9)
    Sport.AXE_THROWING -> SportInfo("Balta Atma", "🪓", SportFamily.TARGET, 10)
    Sport.EQUESTRIAN -> SportInfo("Binicilik", "🏇", SportFamily.TARGET, 11)
    Sport.POLO -> SportInfo("Polo", "🐎", SportFamily.TARGET, 12)
    Sport.JEREED -> SportInfo("Cirit", "🐴", SportFamily.TARGET, 13)
    Sport.DRONE_RACING -> SportInfo("Drone Yarışı", "🚁", SportFamily.TARGET, 14)
    // Spor · Engelli sporları
    Sport.WHEELCHAIR_BASKETBALL -> SportInfo("Tekerlekli Sandalye Basketbolu", "♿", SportFamily.ADAPTIVE, 1, team = true)
    Sport.AMPUTEE_FOOTBALL -> SportInfo("Ampute Futbolu", "🦿", SportFamily.ADAPTIVE, 2, team = true)
    Sport.GOALBALL -> SportInfo("Goalball", "🔔", SportFamily.ADAPTIVE, 3, team = true)
    Sport.SITTING_VOLLEYBALL -> SportInfo("Oturarak Voleybol", "🪑", SportFamily.ADAPTIVE, 4, team = true)
    Sport.BOCCIA -> SportInfo("Boccia", "🟠", SportFamily.ADAPTIVE, 5)
    // E-spor & Oyun · Mobil
    Sport.ESPORTS_PUBG_MOBILE -> SportInfo("PUBG Mobile", "🪂", SportFamily.MOBILE, 1, team = true, popular = 5)
    Sport.ESPORTS_FREE_FIRE -> SportInfo("Free Fire", "🔥", SportFamily.MOBILE, 2, team = true)
    Sport.ESPORTS_COD_MOBILE -> SportInfo("Call of Duty: Mobile", "💥", SportFamily.MOBILE, 3, team = true)
    Sport.ESPORTS_MOBILE_LEGENDS -> SportInfo("Mobile Legends", "🛡️", SportFamily.MOBILE, 4, team = true, popular = 6)
    Sport.ESPORTS_WILD_RIFT -> SportInfo("Wild Rift", "🌀", SportFamily.MOBILE, 5, team = true)
    Sport.ESPORTS_HONOR_OF_KINGS -> SportInfo("Honor of Kings", "🤴", SportFamily.MOBILE, 6, team = true)
    Sport.ESPORTS_ARENA_OF_VALOR -> SportInfo("Arena of Valor", "🗡️", SportFamily.MOBILE, 7, team = true)
    Sport.ESPORTS_BRAWL_STARS -> SportInfo("Brawl Stars", "⭐", SportFamily.MOBILE, 8, team = true, popular = 7)
    Sport.ESPORTS_CLASH_ROYALE -> SportInfo("Clash Royale", "👑", SportFamily.MOBILE, 9)
    Sport.ESPORTS_CLASH_OF_CLANS -> SportInfo("Clash of Clans", "🏰", SportFamily.MOBILE, 10)
    Sport.ESPORTS_FC_MOBILE -> SportInfo("EA SPORTS FC Mobile", "⚽", SportFamily.MOBILE, 11)
    Sport.ESPORTS_STANDOFF2 -> SportInfo("Standoff 2", "🔫", SportFamily.MOBILE, 12, team = true)
    // E-spor & Oyun · PC & Konsol
    Sport.ESPORTS_FC -> SportInfo("EA SPORTS FC", "🎮", SportFamily.PC_CONSOLE, 1, popular = 4)
    Sport.ESPORTS_EFOOTBALL -> SportInfo("eFootball", "🥅", SportFamily.PC_CONSOLE, 2)
    Sport.ESPORTS_NBA2K -> SportInfo("NBA 2K", "🏀", SportFamily.PC_CONSOLE, 3)
    Sport.ESPORTS_VALORANT -> SportInfo("Valorant", "🎯", SportFamily.PC_CONSOLE, 4, team = true, popular = 1)
    Sport.ESPORTS_CS2 -> SportInfo("CS2", "💣", SportFamily.PC_CONSOLE, 5, team = true, popular = 2)
    Sport.ESPORTS_LOL -> SportInfo("League of Legends", "⚔️", SportFamily.PC_CONSOLE, 6, team = true, popular = 3)
    Sport.ESPORTS_DOTA2 -> SportInfo("Dota 2", "🧙", SportFamily.PC_CONSOLE, 7, team = true)
    Sport.ESPORTS_TFT -> SportInfo("Teamfight Tactics", "🐧", SportFamily.PC_CONSOLE, 8)
    Sport.ESPORTS_FORTNITE -> SportInfo("Fortnite", "🦙", SportFamily.PC_CONSOLE, 9, popular = 8)
    Sport.ESPORTS_APEX -> SportInfo("Apex Legends", "🔺", SportFamily.PC_CONSOLE, 10, team = true)
    Sport.ESPORTS_PUBG -> SportInfo("PUBG", "🍳", SportFamily.PC_CONSOLE, 11, team = true)
    Sport.ESPORTS_COD -> SportInfo("Call of Duty / Warzone", "🎖️", SportFamily.PC_CONSOLE, 12, team = true)
    Sport.ESPORTS_OVERWATCH -> SportInfo("Overwatch 2", "🦸", SportFamily.PC_CONSOLE, 13, team = true)
    Sport.ESPORTS_MARVEL_RIVALS -> SportInfo("Marvel Rivals", "🕷️", SportFamily.PC_CONSOLE, 14, team = true)
    Sport.ESPORTS_R6 -> SportInfo("Rainbow Six Siege", "🧨", SportFamily.PC_CONSOLE, 15, team = true)
    Sport.ESPORTS_ROCKET_LEAGUE -> SportInfo("Rocket League", "🚗", SportFamily.PC_CONSOLE, 16, team = true)
    Sport.ESPORTS_SIM_RACING -> SportInfo("Sim Yarış", "🏁", SportFamily.PC_CONSOLE, 17)
    Sport.ESPORTS_TEKKEN -> SportInfo("Tekken", "👊", SportFamily.PC_CONSOLE, 18)
    Sport.ESPORTS_STREET_FIGHTER -> SportInfo("Street Fighter", "🥋", SportFamily.PC_CONSOLE, 19)
    Sport.ESPORTS_MORTAL_KOMBAT -> SportInfo("Mortal Kombat", "🐉", SportFamily.PC_CONSOLE, 20)
    Sport.ESPORTS_STARCRAFT2 -> SportInfo("StarCraft II", "🛸", SportFamily.PC_CONSOLE, 21)
    Sport.ESPORTS_AGE_OF_EMPIRES -> SportInfo("Age of Empires", "🏹", SportFamily.PC_CONSOLE, 22)
    Sport.ESPORTS_HEARTHSTONE -> SportInfo("Hearthstone", "🃏", SportFamily.PC_CONSOLE, 23)
    Sport.ESPORTS_MINECRAFT -> SportInfo("Minecraft", "⛏️", SportFamily.PC_CONSOLE, 24)
    Sport.ESPORTS_GTA_ONLINE -> SportInfo("GTA Online", "🚓", SportFamily.PC_CONSOLE, 25)
    Sport.ESPORTS_MARIO_KART -> SportInfo("Mario Kart", "🍄", SportFamily.PC_CONSOLE, 26)
    Sport.ESPORTS_VR -> SportInfo("VR Oyunları", "🕶️", SportFamily.PC_CONSOLE, 27)
    // E-spor & Oyun · Zeka & masa
    Sport.CHESS -> SportInfo("Satranç", "♟️", SportFamily.MIND, 1, popular = 9)
    Sport.BACKGAMMON -> SportInfo("Tavla", "🎲", SportFamily.MIND, 2, popular = 10)
    Sport.OKEY -> SportInfo("Okey / 101", "🔢", SportFamily.MIND, 3, popular = 11)
    Sport.BATAK -> SportInfo("Batak", "♠️", SportFamily.MIND, 4)
    Sport.KING_CARD -> SportInfo("King", "♥️", SportFamily.MIND, 5)
    Sport.BRIDGE -> SportInfo("Briç", "♣️", SportFamily.MIND, 6)
    Sport.MAHJONG -> SportInfo("Mahjong", "🀄", SportFamily.MIND, 7)
    Sport.GO_GAME -> SportInfo("Go", "⚪", SportFamily.MIND, 8)
    Sport.CHECKERS -> SportInfo("Dama", "🔘", SportFamily.MIND, 9)
    Sport.MANGALA -> SportInfo("Mangala", "🟤", SportFamily.MIND, 10)
    Sport.WORD_GAME -> SportInfo("Kelime Oyunu", "🔤", SportFamily.MIND, 11)
    Sport.BOARD_GAMES -> SportInfo("Kutu Oyunları", "🧩", SportFamily.MIND, 12)
    Sport.TABLETOP_RPG -> SportInfo("FRP", "📜", SportFamily.MIND, 13)
    Sport.TRIVIA -> SportInfo("Bilgi Yarışması", "❓", SportFamily.MIND, 14)
    Sport.SPEEDCUBING -> SportInfo("Zeka Küpü", "🟦", SportFamily.MIND, 15)
    // Manual name
    Sport.CUSTOM -> SportInfo("Özel / Diğer", "✨", SportFamily.OTHER, 1)
}

// Indexed by enum position, in memory only; nothing stores the position.
private val catalog: List<SportInfo> = Sport.entries.map(::describe)
internal val Sport.info: SportInfo get() = catalog[ordinal]

val Sport.label: String get() = info.label
val Sport.emoji: String get() = info.emoji
val Sport.family: SportFamily get() = info.family
val Sport.tab: SportTab? get() = info.family.tab

/** Played by sides of several people, so a listing looks for "players" instead of an "opponent". */
val Sport.isTeamSport: Boolean get() = info.team

/** Every branch of the "E-spor & Oyun" tab. */
val Sport.isESport: Boolean get() = tab == SportTab.GAME

val Sport.category: SportCategory
    get() = when (tab) {
        SportTab.SPORT -> SportCategory.PHYSICAL
        SportTab.GAME -> SportCategory.ESPORTS
        null -> SportCategory.CUSTOM
    }

/** Every branch as it is shown: tab, family, then the order inside the family. The manual code is last. */
val sportsInDisplayOrder: List<Sport> = Sport.entries.sortedWith(compareBy({ it.family.ordinal }, { it.info.order }))
private val displayPosition: Map<Sport, Int> = sportsInDisplayOrder.withIndex().associate { it.value to it.index }

val physicalSports: List<Sport> = sportsInDisplayOrder.filter { it.tab == SportTab.SPORT }
val esportSports: List<Sport> = sportsInDisplayOrder.filter { it.tab == SportTab.GAME }

/** The branches shown first in a tab. */
fun popularSports(tab: SportTab): List<Sport> =
    Sport.entries.filter { it.tab == tab && it.info.popular != null }.sortedBy { it.info.popular }

private val sportsByCode: Map<String, Sport> = Sport.entries.associateBy { it.name }

/**
 * Branch for a code sent by the server. A code this build does not know is a manual branch, never football.
 * Only a record that carries no sport at all keeps the football default of the live apps.
 */
fun sportFromWire(code: String): Sport = if (code.isBlank()) Sport.FOOTBALL else sportsByCode[code] ?: Sport.CUSTOM

// ── Picker model ─────────────────────────────────────────────────────────────

/** One block of picker rows. [family] is null for the "Popüler" block. */
data class SportSection(val family: SportFamily?, val sports: List<Sport>) {
    val title: String get() = family?.label ?: "Popüler"
}

private fun List<Sport>.inDisplayOrder(): List<Sport> = distinct().sortedBy { displayPosition.getValue(it) }

/** Tabs that hold at least one branch of [sports]; the picker shows its tab bar only when there are two. */
fun sportPickerTabs(sports: List<Sport>): List<SportTab> = SportTab.entries.filter { tab -> sports.any { it.tab == tab } }

/**
 * Rows of one tab when nothing is searched: "Popüler" first, then one block per family.
 * With a [family] chip only that family is listed. A list no longer than its popular block is not repeated.
 */
fun sportPickerSections(sports: List<Sport>, tab: SportTab, family: SportFamily? = null): List<SportSection> {
    val inTab = sports.filter { it.tab == tab }.inDisplayOrder()
    val families = inTab.groupBy { it.family }.map { SportSection(it.key, it.value) }
    if (family != null) return families.filter { it.family == family }
    val popular = popularSports(tab).filter { it in inTab }
    return if (popular.isEmpty() || popular.size == inTab.size) families else listOf(SportSection(null, popular)) + families
}

/**
 * The tab the picker opens on: the selected branch's tab, the game tab for a typed game ([typedGame]),
 * otherwise the first tab [sports] has.
 */
fun sportPickerStartTab(sports: List<Sport>, selected: Sport?, typedGame: Boolean = false): SportTab {
    val tabs = sportPickerTabs(sports)
    val wanted = selected?.tab ?: SportTab.GAME.takeIf { selected == Sport.CUSTOM && typedGame }
    return wanted?.takeIf { it in tabs } ?: tabs.firstOrNull() ?: SportTab.SPORT
}

/** Search results as blocks: the open tab first, then the other tab, the manual code (no tab) last. */
fun groupSportsByTab(found: List<Sport>, openTab: SportTab): List<Pair<SportTab?, List<Sport>>> =
    found.groupBy { it.tab }.toList().sortedBy { (tab, _) -> if (tab == openTab) 0 else if (tab != null) 1 else 2 }

/** The "N aktif branş" number: the manual code is not a branch of its own. */
fun activeBranchCount(sports: List<Sport>): Int = sports.distinct().count { it != Sport.CUSTOM }

/** Folds case, Turkish letters and code underscores, so "yuzme" finds "Yüzme" and "ip" finds "İp". */
fun sportSearchKey(text: String): String = buildString(text.length) {
    for (char in text) when (char) {
        'İ', 'I', 'ı', 'î', 'Î' -> append('i')
        'Ş', 'ş' -> append('s')
        'Ğ', 'ğ' -> append('g')
        'Ü', 'ü', 'û', 'Û' -> append('u')
        'Ö', 'ö' -> append('o')
        'Ç', 'ç' -> append('c')
        'Â', 'â' -> append('a')
        '_' -> append(' ')
        '\u0307' -> Unit // the combining dot that lowercasing "İ" leaves behind
        else -> append(char.lowercaseChar())
    }
}.trim()

/**
 * Branches of [sports] that match [query], from both tabs at once and in display order. It looks at the Turkish
 * label, the label in the app language ([translate]), the code and the family name; labels that start with the
 * query come first. A blank query returns the whole list.
 */
fun searchSports(sports: List<Sport>, query: String, translate: (String) -> String = { it }): List<Sport> {
    val ordered = sports.inDisplayOrder()
    val key = sportSearchKey(query)
    if (key.isEmpty()) return ordered
    return ordered.mapNotNull { sport ->
        val labels = listOf(sportSearchKey(sport.label), sportSearchKey(translate(sport.label)))
        val rank = when {
            labels.any { it.startsWith(key) } -> 0
            labels.any { key in it } -> 1
            key in sportSearchKey(sport.name) -> 2
            key in sportSearchKey(sport.family.label) || key in sportSearchKey(translate(sport.family.label)) -> 3
            else -> return@mapNotNull null
        }
        rank to sport
    }.sortedBy { it.first }.map { it.second }
}

const val MANUAL_SPORT_NAME_MAX = 60

/** A typed branch name as it is sent: trimmed, single spaces, 2–60 characters. Null when it cannot be used. */
fun manualSportName(input: String): String? =
    input.trim().replace(Regex("\\s+"), " ").takeIf { it.length in 2..MANUAL_SPORT_NAME_MAX }
