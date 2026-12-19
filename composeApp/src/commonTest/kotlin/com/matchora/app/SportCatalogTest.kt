package com.matchora.app

import com.matchora.app.domain.Sport
import com.matchora.app.state.*
import kotlin.test.*

/** The approved 1.6 branch catalog: 131 sports, 54 games and the manual "Özel / Diğer" code. */
class SportCatalogTest {
    // The approved catalog, transcribed: tab > family > "CODE|label|emoji", in display order.
    private val approved = """
        # Spor
        ## Takım
        FOOTBALL|Futbol|⚽
        FUTSAL|Futsal|🥅
        BEACH_SOCCER|Plaj Futbolu|🏖️
        BASKETBALL|Basketbol|🏀
        VOLLEYBALL|Voleybol|🏐
        BEACH_VOLLEYBALL|Plaj Voleybolu|🏝️
        HANDBALL|Hentbol|🤾
        RUGBY|Ragbi|🏉
        AMERICAN_FOOTBALL|Amerikan Futbolu|🏈
        FLAG_FOOTBALL|Flag Futbolu|🚩
        BASEBALL|Beyzbol|⚾
        SOFTBALL|Softbol|🥎
        CRICKET|Kriket|🏏
        HOCKEY|Çim Hokeyi|🏑
        LACROSSE|Lakros|🥍
        ULTIMATE_FRISBEE|Ultimate Frizbi|🥏
        NETBALL|Netbol|🤾‍♀️
        KORFBALL|Korfbol|🧺
        FOOTBALL_TENNIS|Ayak Tenisi|👟
        SEPAK_TAKRAW|Sepak Takraw|🧶
        DODGEBALL|Yakan Top|🔴
        KABADDI|Kabaddi|🤼‍♀️
        ## Raket
        TENNIS|Tenis|🎾
        PADEL|Padel|🎾
        TABLE_TENNIS|Masa Tenisi|🏓
        BADMINTON|Badminton|🏸
        SQUASH|Squash|🧱
        PICKLEBALL|Pickleball|🥒
        BEACH_TENNIS|Plaj Tenisi|🌴
        ## Dövüş
        BOXING|Boks|🥊
        KICKBOXING|Kick Boks|🦵
        MUAY_THAI|Muay Thai|🤛
        MMA|MMA|👊
        WRESTLING|Güreş|🤼
        OIL_WRESTLING|Yağlı Güreş|🏺
        ARM_WRESTLING|Bilek Güreşi|🤜
        JUDO|Judo|🥋
        KARATE|Karate|✋
        TAEKWONDO|Tekvando|🦶
        BRAZILIAN_JIU_JITSU|Brezilya Jiu-Jitsu|🤼‍♂️
        AIKIDO|Aikido|🙇
        KUNG_FU|Kung Fu / Wushu|🐉
        FENCING|Eskrim|🤺
        KENDO|Kendo|⚔️
        KRAV_MAGA|Krav Maga|🛡️
        CAPOEIRA|Capoeira|🥁
        ## Su
        SWIMMING|Yüzme|🏊
        OPEN_WATER_SWIMMING|Açık Su Yüzme|🌅
        ARTISTIC_SWIMMING|Artistik Yüzme|🩱
        WATER_POLO|Su Topu|🤽
        DIVING|Dalış|🤿
        FREEDIVING|Serbest Dalış|🐬
        ROWING|Kürek|🚣
        CANOEING|Kano|🛶
        RAFTING|Rafting|🌊
        DRAGON_BOAT|Dragon Bot|🐲
        SAILING|Yelken|⛵
        SURFING|Sörf|🏄
        WINDSURFING|Rüzgar Sörfü|🌬️
        KITESURFING|Uçurtma Sörfü|🪁
        SUP|SUP|🏄‍♂️
        WATER_SKIING|Su Kayağı / Wakeboard|🚤
        SPORT_FISHING|Sportif Balıkçılık|🎣
        ## Kış
        SKIING|Kayak|🎿
        CROSS_COUNTRY_SKIING|Kayaklı Koşu|⛷️
        SNOWBOARDING|Snowboard|🏂
        ICE_SKATING|Buz Pateni|⛸️
        ICE_HOCKEY|Buz Hokeyi|🏒
        CURLING|Curling|🥌
        SLEDDING|Kızak|🛷
        BIATHLON|Biatlon|❄️
        ## Açık hava & macera
        RUNNING|Koşu|🏃
        TRAIL_RUNNING|Patika Koşusu|⛰️
        WALKING|Yürüyüş|🚶
        HIKING|Doğa Yürüyüşü|🥾
        MOUNTAINEERING|Dağcılık|🏔️
        CLIMBING|Tırmanış|🧗
        CAMPING|Kamp|🏕️
        ORIENTEERING|Oryantiring|🧭
        CYCLING|Bisiklet|🚴
        MOUNTAIN_BIKING|Dağ Bisikleti|🚵
        BMX|BMX|🚲
        TRIATHLON|Triatlon|🏅
        SKATEBOARDING|Kaykay|🛹
        ROLLER_SKATING|Paten|🛼
        SCOOTER|Scooter|🛴
        PARKOUR|Parkur|🏙️
        PARAGLIDING|Yamaç Paraşütü|🪂
        PAINTBALL|Paintball|🎨
        AIRSOFT|Airsoft|🥽
        KARTING|Karting|🏎️
        MOTOCROSS|Motokros|🏍️
        OFF_ROAD|Off-Road|🚙
        ## Antrenman
        FITNESS|Fitness / GYM|🏋️
        WEIGHTLIFTING|Halter|🏋️‍♂️
        POWERLIFTING|Powerlifting|🦾
        BODYBUILDING|Vücut Geliştirme|💪
        CROSSFIT|CrossFit|🔥
        HIIT|HIIT|⏱️
        CALISTHENICS|Kalistenik|🤸‍♂️
        PILATES_YOGA|Pilates & Yoga|🧘
        TAI_CHI|Tai Chi|☯️
        SPINNING|Spinning|🌀
        AEROBICS|Aerobik|🎽
        DANCE|Dans|💃
        ZUMBA|Zumba|🎶
        GYMNASTICS|Jimnastik|🤸
        RHYTHMIC_GYMNASTICS|Ritmik Jimnastik|🎀
        TRAMPOLINE|Trambolin|🦘
        JUMP_ROPE|İp Atlama|➰
        ATHLETICS|Atletizm|🏟️
        CHEERLEADING|Cheerleading|📣
        ## Hedef & beceri
        GOLF|Golf|⛳
        MINI_GOLF|Mini Golf|🏌️
        ARCHERY|Okçuluk|🏹
        SHOOTING|Atıcılık|🔫
        DARTS|Dart|🎯
        BOWLING|Bowling|🎳
        BILLIARDS|Bilardo|🎱
        BOCCE|Bocce / Petank|🔵
        TABLE_FOOTBALL|Langırt|🕹️
        AXE_THROWING|Balta Atma|🪓
        EQUESTRIAN|Binicilik|🏇
        POLO|Polo|🐎
        JEREED|Cirit|🐴
        DRONE_RACING|Drone Yarışı|🚁
        ## Engelli sporları
        WHEELCHAIR_BASKETBALL|Tekerlekli Sandalye Basketbolu|♿
        AMPUTEE_FOOTBALL|Ampute Futbolu|🦿
        GOALBALL|Goalball|🔔
        SITTING_VOLLEYBALL|Oturarak Voleybol|🪑
        BOCCIA|Boccia|🟠
        # E-spor & Oyun
        ## Mobil
        ESPORTS_PUBG_MOBILE|PUBG Mobile|🪂
        ESPORTS_FREE_FIRE|Free Fire|🔥
        ESPORTS_COD_MOBILE|Call of Duty: Mobile|💥
        ESPORTS_MOBILE_LEGENDS|Mobile Legends|🛡️
        ESPORTS_WILD_RIFT|Wild Rift|🌀
        ESPORTS_HONOR_OF_KINGS|Honor of Kings|🤴
        ESPORTS_ARENA_OF_VALOR|Arena of Valor|🗡️
        ESPORTS_BRAWL_STARS|Brawl Stars|⭐
        ESPORTS_CLASH_ROYALE|Clash Royale|👑
        ESPORTS_CLASH_OF_CLANS|Clash of Clans|🏰
        ESPORTS_FC_MOBILE|EA SPORTS FC Mobile|⚽
        ESPORTS_STANDOFF2|Standoff 2|🔫
        ## PC & Konsol
        ESPORTS_FC|EA SPORTS FC|🎮
        ESPORTS_EFOOTBALL|eFootball|🥅
        ESPORTS_NBA2K|NBA 2K|🏀
        ESPORTS_VALORANT|Valorant|🎯
        ESPORTS_CS2|CS2|💣
        ESPORTS_LOL|League of Legends|⚔️
        ESPORTS_DOTA2|Dota 2|🧙
        ESPORTS_TFT|Teamfight Tactics|🐧
        ESPORTS_FORTNITE|Fortnite|🦙
        ESPORTS_APEX|Apex Legends|🔺
        ESPORTS_PUBG|PUBG|🍳
        ESPORTS_COD|Call of Duty / Warzone|🎖️
        ESPORTS_OVERWATCH|Overwatch 2|🦸
        ESPORTS_MARVEL_RIVALS|Marvel Rivals|🕷️
        ESPORTS_R6|Rainbow Six Siege|🧨
        ESPORTS_ROCKET_LEAGUE|Rocket League|🚗
        ESPORTS_SIM_RACING|Sim Yarış|🏁
        ESPORTS_TEKKEN|Tekken|👊
        ESPORTS_STREET_FIGHTER|Street Fighter|🥋
        ESPORTS_MORTAL_KOMBAT|Mortal Kombat|🐉
        ESPORTS_STARCRAFT2|StarCraft II|🛸
        ESPORTS_AGE_OF_EMPIRES|Age of Empires|🏹
        ESPORTS_HEARTHSTONE|Hearthstone|🃏
        ESPORTS_MINECRAFT|Minecraft|⛏️
        ESPORTS_GTA_ONLINE|GTA Online|🚓
        ESPORTS_MARIO_KART|Mario Kart|🍄
        ESPORTS_VR|VR Oyunları|🕶️
        ## Zeka & masa
        CHESS|Satranç|♟️
        BACKGAMMON|Tavla|🎲
        OKEY|Okey / 101|🔢
        BATAK|Batak|♠️
        KING_CARD|King|♥️
        BRIDGE|Briç|♣️
        MAHJONG|Mahjong|🀄
        GO_GAME|Go|⚪
        CHECKERS|Dama|🔘
        MANGALA|Mangala|🟤
        WORD_GAME|Kelime Oyunu|🔤
        BOARD_GAMES|Kutu Oyunları|🧩
        TABLETOP_RPG|FRP|📜
        TRIVIA|Bilgi Yarışması|❓
        SPEEDCUBING|Zeka Küpü|🟦
    """.trimIndent()

    // The 63 codes of the live apps, in their wire/enum order.
    private val legacyCodes = """
        FOOTBALL TENNIS PADEL BASKETBALL VOLLEYBALL RUNNING SWIMMING TABLE_TENNIS BADMINTON FITNESS
        PILATES_YOGA CYCLING HANDBALL FUTSAL RUGBY AMERICAN_FOOTBALL BASEBALL SOFTBALL CRICKET HOCKEY
        ICE_HOCKEY WATER_POLO BEACH_VOLLEYBALL SQUASH PICKLEBALL BOXING KICKBOXING WRESTLING JUDO KARATE
        TAEKWONDO FENCING ATHLETICS GYMNASTICS WEIGHTLIFTING CROSSFIT DANCE HIKING CLIMBING ORIENTEERING
        TRIATHLON ROWING CANOEING SAILING SURFING DIVING SKIING SNOWBOARDING ICE_SKATING SKATEBOARDING
        ROLLER_SKATING GOLF ARCHERY EQUESTRIAN BOWLING BILLIARDS DARTS ESPORTS_FC ESPORTS_VALORANT
        ESPORTS_LOL ESPORTS_CS2 CHESS CUSTOM
    """.trimIndent().split(Regex("\\s+"))

    private data class Row(val code: String, val label: String, val emoji: String, val tab: String, val family: String)

    private val rows: List<Row> = buildList {
        var tab = ""
        var family = ""
        approved.lines().filter { it.isNotBlank() }.forEach { line ->
            when {
                line.startsWith("## ") -> family = line.removePrefix("## ")
                line.startsWith("# ") -> tab = line.removePrefix("# ")
                else -> line.split('|').let { add(Row(it[0], it[1], it[2], tab, family)) }
            }
        }
    }

    private fun sport(code: String): Sport = Sport.valueOf(code)
    private fun codes(sports: Iterable<Sport>) = sports.map { it.name }
    private fun words(text: String) = text.split(Regex("[,\\s]+")).filter { it.isNotBlank() }

    @Test fun catalogHolds131SportsAnd54GamesPlusTheManualCode() {
        assertEquals(185, rows.size, "fixture")
        assertEquals(186, Sport.entries.size)
        assertEquals(131, Sport.entries.count { it.tab == SportTab.SPORT })
        assertEquals(54, Sport.entries.count { it.tab == SportTab.GAME })
        assertEquals(listOf(Sport.CUSTOM), Sport.entries.filter { it.tab == null })
        assertEquals(rows.map { it.code }.toSet() + "CUSTOM", codes(Sport.entries).toSet())
    }

    @Test fun liveCodesKeepTheirNamesAndPositionsAndNewOnesAreAppended() {
        assertEquals(63, legacyCodes.size, "fixture")
        assertEquals(legacyCodes, codes(Sport.entries.take(63)))
        assertEquals(123, Sport.entries.size - 63)
    }

    @Test fun everyBranchCarriesTheApprovedLabelEmojiTabAndFamily() {
        rows.forEach { row ->
            val sport = sport(row.code)
            assertEquals(row.label, sport.label, row.code)
            assertEquals(row.emoji, sport.emoji, row.code)
            assertEquals(row.tab, sport.tab?.label, row.code)
            assertEquals(row.family, sport.family.label, row.code)
        }
    }

    @Test fun labelAndEmojiChangesOfLiveCodesAreApplied() {
        assertEquals("EA SPORTS FC", Sport.ESPORTS_FC.label)
        assertEquals("🎾", Sport.PADEL.emoji)
        assertEquals("🥅", Sport.FUTSAL.emoji)
        assertEquals("🧱", Sport.SQUASH.emoji)
        assertEquals("🥒", Sport.PICKLEBALL.emoji)
        assertEquals("🦵", Sport.KICKBOXING.emoji)
        assertEquals("🏅", Sport.TRIATHLON.emoji)
    }

    @Test fun displayOrderFollowsTheApprovedTablesWithTheManualCodeLast() {
        assertEquals(rows.map { it.code } + "CUSTOM", codes(sportsInDisplayOrder))
        assertEquals(rows.filter { it.tab == "Spor" }.map { it.code }, codes(physicalSports))
        assertEquals(rows.filter { it.tab == "E-spor & Oyun" }.map { it.code }, codes(esportSports))
    }

    @Test fun familiesHaveTheApprovedSizesAndTabs() {
        val expected = listOf(
            "Spor" to "Takım" to 22, "Spor" to "Raket" to 7, "Spor" to "Dövüş" to 17, "Spor" to "Su" to 17, "Spor" to "Kış" to 8,
            "Spor" to "Açık hava & macera" to 22, "Spor" to "Antrenman" to 19, "Spor" to "Hedef & beceri" to 14,
            "Spor" to "Engelli sporları" to 5, "E-spor & Oyun" to "Mobil" to 12, "E-spor & Oyun" to "PC & Konsol" to 27,
            "E-spor & Oyun" to "Zeka & masa" to 15
        )
        val actual = SportFamily.entries.filter { it.tab != null }.map { family ->
            family.tab?.label to family.label to Sport.entries.count { it.family == family }
        }
        assertEquals(expected, actual)
        assertEquals(listOf(Sport.CUSTOM), Sport.entries.filter { it.family.tab == null })
    }

    @Test fun popularBranchesComeInTheApprovedOrder() {
        assertEquals(
            words("FOOTBALL, BASKETBALL, VOLLEYBALL, TENNIS, PADEL, RUNNING, FITNESS, SWIMMING, TABLE_TENNIS, CYCLING, PILATES_YOGA, BADMINTON"),
            codes(popularSports(SportTab.SPORT))
        )
        assertEquals(
            words("ESPORTS_VALORANT, ESPORTS_CS2, ESPORTS_LOL, ESPORTS_FC, ESPORTS_PUBG_MOBILE, ESPORTS_MOBILE_LEGENDS, ESPORTS_BRAWL_STARS, ESPORTS_FORTNITE, CHESS, BACKGAMMON, OKEY"),
            codes(popularSports(SportTab.GAME))
        )
    }

    @Test fun teamSportsAreExactlyTheApprovedSet() {
        val expected = rows.filter { it.family == "Takım" }.map { it.code }.toSet() +
            words("WATER_POLO, ICE_HOCKEY, CURLING, DRAGON_BOAT, WHEELCHAIR_BASKETBALL, AMPUTEE_FOOTBALL, GOALBALL, SITTING_VOLLEYBALL") +
            words(
                "ESPORTS_VALORANT, ESPORTS_LOL, ESPORTS_CS2, ESPORTS_DOTA2, ESPORTS_MOBILE_LEGENDS, ESPORTS_WILD_RIFT, ESPORTS_HONOR_OF_KINGS, " +
                    "ESPORTS_ARENA_OF_VALOR, ESPORTS_OVERWATCH, ESPORTS_MARVEL_RIVALS, ESPORTS_R6, ESPORTS_ROCKET_LEAGUE, ESPORTS_PUBG, " +
                    "ESPORTS_PUBG_MOBILE, ESPORTS_FREE_FIRE, ESPORTS_APEX, ESPORTS_COD, ESPORTS_COD_MOBILE, ESPORTS_STANDOFF2, ESPORTS_BRAWL_STARS"
            )
        assertEquals(50, expected.size, "fixture")
        assertEquals(expected, codes(Sport.entries.filter { it.isTeamSport }).toSet())
    }

    @Test fun everyGameTabCodeIsAnESportAndNothingElseIs() {
        Sport.entries.forEach { sport ->
            assertEquals(sport.tab == SportTab.GAME, sport.isESport, sport.name)
            val category = when (sport.tab) {
                SportTab.SPORT -> SportCategory.PHYSICAL
                SportTab.GAME -> SportCategory.ESPORTS
                null -> SportCategory.CUSTOM
            }
            assertEquals(category, sport.category, sport.name)
        }
        assertTrue(sport("BACKGAMMON").isESport)
        assertFalse(sport("MMA").isESport)
    }

    @Test fun noBranchHasABlankOrRepeatedLabel() {
        Sport.entries.forEach { sport ->
            assertTrue(sport.label.isNotBlank(), sport.name)
            assertTrue(sport.emoji.isNotBlank(), sport.name)
        }
        assertEquals(Sport.entries.size, Sport.entries.map { it.label }.toSet().size)
        assertEquals("Özel / Diğer", Sport.CUSTOM.label)
        assertEquals("✨", Sport.CUSTOM.emoji)
    }

    @Test fun onlyTennisAndPadelShareAnEmojiInsideATab() {
        val shared = SportTab.entries.associateWith { tab ->
            Sport.entries.filter { it.tab == tab }.groupBy { it.emoji }.filterValues { it.size > 1 }.mapValues { codes(it.value).toSet() }
        }
        assertEquals(mapOf("🎾" to setOf("TENNIS", "PADEL")), shared[SportTab.SPORT])
        assertEquals(emptyMap(), shared[SportTab.GAME])
    }

    // ── Formats ──────────────────────────────────────────────────────────────

    @Test fun everyFormatStaysInsideTheExistingGrammar() {
        val grammar = Regex("\\d{1,2}v\\d{1,2}|Grup · \\d{1,2} kişi")
        Sport.entries.forEach { sport ->
            val formats = formatsForSport(sport)
            assertTrue(formats.isNotEmpty(), sport.name)
            assertEquals(formats.distinct(), formats, sport.name)
            formats.forEach { format ->
                assertTrue(grammar.matches(format), "${sport.name}: $format")
                assertTrue(capacityForFormat(format) in 2..40, "${sport.name}: $format")
            }
            assertTrue(defaultFormatForSport(sport) in formats, sport.name)
        }
    }

    @Test fun newBranchesGetTheFormatsTheyArePlayedIn() {
        assertEquals("Grup · 4 kişi", defaultFormatForSport(sport("ESPORTS_PUBG_MOBILE")))
        assertTrue("Grup · 2 kişi" in formatsForSport(sport("ESPORTS_PUBG_MOBILE")))
        assertEquals("Grup · 3 kişi", defaultFormatForSport(sport("ESPORTS_APEX")))
        words("ESPORTS_DOTA2 ESPORTS_MOBILE_LEGENDS ESPORTS_WILD_RIFT ESPORTS_HONOR_OF_KINGS ESPORTS_ARENA_OF_VALOR ESPORTS_R6").forEach {
            assertEquals("5v5", defaultFormatForSport(sport(it)), it)
        }
        assertEquals(listOf("1v1", "2v2"), formatsForSport(sport("BEACH_TENNIS")).sorted())
        assertEquals("2v2", defaultFormatForSport(sport("BEACH_TENNIS")))
        assertEquals("3v3", defaultFormatForSport(sport("ESPORTS_ROCKET_LEAGUE")))
        assertEquals("4v4", defaultFormatForSport(sport("CURLING")))
        assertEquals(listOf("7v7"), formatsForSport(sport("KABADDI")))
        assertEquals(listOf("3v3"), formatsForSport(sport("GOALBALL")))
        assertEquals("5v5", defaultFormatForSport(sport("WHEELCHAIR_BASKETBALL")))
        assertEquals(listOf("1v1"), formatsForSport(sport("BACKGAMMON")))
        assertEquals(listOf("2v2"), formatsForSport(sport("BRIDGE")))
        assertEquals("Grup · 4 kişi", defaultFormatForSport(sport("OKEY")))
        assertEquals("1v1", defaultFormatForSport(sport("MUAY_THAI")))
        assertEquals("Grup · 6 kişi", defaultFormatForSport(sport("TRAIL_RUNNING")))
        assertEquals("Grup · 6 kişi", defaultFormatForSport(sport("ZUMBA")))
    }

    @Test fun liveBranchesKeepTheirFormats() {
        assertEquals(listOf("5v5", "6v6", "7v7", "11v11"), formatsForSport(Sport.FOOTBALL))
        assertEquals("7v7", defaultFormatForSport(Sport.FOOTBALL))
        assertEquals(listOf("1v1", "2v2"), formatsForSport(Sport.CHESS))
        assertEquals(listOf("1v1", "2v2"), formatsForSport(Sport.ESPORTS_FC))
        assertEquals(listOf("5v5"), formatsForSport(Sport.ESPORTS_VALORANT))
        assertEquals(listOf("1v1", "Grup · 6 kişi"), formatsForSport(Sport.BOXING))
        assertEquals(listOf("Grup · 6 kişi", "Grup · 12 kişi", "Grup · 20 kişi"), formatsForSport(Sport.HIKING))
        assertEquals(listOf("Grup · 6 kişi", "Grup · 12 kişi", "Grup · 20 kişi"), formatsForSport(Sport.CUSTOM))
    }

    // ── Picker: search, tabs, sections, manual name ──────────────────────────

    @Test fun searchIgnoresCaseAndTurkishDiacritics() {
        val swimming = setOf("SWIMMING", "OPEN_WATER_SWIMMING", "ARTISTIC_SWIMMING")
        assertEquals(swimming, codes(searchSports(Sport.entries, "yuzme")).toSet())
        assertEquals(swimming, codes(searchSports(Sport.entries, "  YÜZME ")).toSet())
        assertEquals(listOf("JUMP_ROPE"), codes(searchSports(Sport.entries, "ip atlama")))
        assertEquals(listOf("JUMP_ROPE"), codes(searchSports(Sport.entries, "İP ATLAMA")))
        assertEquals(listOf("OIL_WRESTLING"), codes(searchSports(Sport.entries, "yagli gures")))
        assertEquals(listOf("CLIMBING"), codes(searchSports(Sport.entries, "TIRMANIS")))
    }

    @Test fun searchCoversBothTabsAtOnce() {
        val found = searchSports(Sport.entries, "kart")
        assertEquals(setOf("KARTING", "ESPORTS_MARIO_KART"), codes(found).toSet())
        assertEquals(setOf(SportTab.SPORT, SportTab.GAME), found.mapNotNull { it.tab }.toSet())
    }

    @Test fun searchMatchesTheCodeAndTheTranslatedLabel() {
        assertEquals(listOf("TABLE_TENNIS"), codes(searchSports(Sport.entries, "table tennis")))
        assertEquals(listOf("ESPORTS_DOTA2"), codes(searchSports(Sport.entries, "dota")))
        val english: (String) -> String = { if (it == "Okçuluk") "Archery" else it }
        assertEquals(listOf("ARCHERY"), codes(searchSports(Sport.entries, "arch", english)))
        assertEquals(emptyList(), codes(searchSports(Sport.entries, "qqzz")))
    }

    @Test fun searchPutsLabelsThatStartWithTheQueryFirstAndKeepsTheGivenList() {
        assertEquals(listOf("FOOTBALL", "FUTSAL"), codes(searchSports(Sport.entries, "fut").take(2)))
        assertEquals(listOf("TENNIS"), codes(searchSports(listOf(Sport.CHESS, Sport.TENNIS), "tenis")))
        assertEquals(listOf("TENNIS", "CHESS"), codes(searchSports(listOf(Sport.CHESS, Sport.TENNIS, Sport.CHESS), "")))
    }

    @Test fun tabsAreOfferedOnlyWhenTheListHoldsBothKinds() {
        assertEquals(listOf(SportTab.SPORT, SportTab.GAME), sportPickerTabs(Sport.entries))
        assertEquals(listOf(SportTab.SPORT), sportPickerTabs(physicalSports))
        assertEquals(listOf(SportTab.GAME), sportPickerTabs(esportSports + Sport.CUSTOM))
        assertEquals(emptyList(), sportPickerTabs(listOf(Sport.CUSTOM)))
    }

    @Test fun aTabListsPopularFirstThenEveryFamilyWithItsBranches() {
        val sections = sportPickerSections(Sport.entries, SportTab.SPORT)
        assertEquals(
            listOf("Popüler", "Takım", "Raket", "Dövüş", "Su", "Kış", "Açık hava & macera", "Antrenman", "Hedef & beceri", "Engelli sporları"),
            sections.map { it.title }
        )
        assertEquals(listOf(12, 22, 7, 17, 17, 8, 22, 19, 14, 5), sections.map { it.sports.size })
        assertEquals(codes(popularSports(SportTab.SPORT)), codes(sections.first().sports))
        assertEquals(rows.filter { it.family == "Raket" }.map { it.code }, codes(sections[2].sports))
        val games = sportPickerSections(Sport.entries, SportTab.GAME)
        assertEquals(listOf("Popüler", "Mobil", "PC & Konsol", "Zeka & masa"), games.map { it.title })
        assertEquals(listOf(11, 12, 27, 15), games.map { it.sports.size })
        assertTrue((sections + games).none { Sport.CUSTOM in it.sports })
    }

    @Test fun aFamilyChipShowsOnlyThatFamily() {
        val racket = SportFamily.entries.first { it.label == "Raket" }
        val sections = sportPickerSections(Sport.entries, SportTab.SPORT, racket)
        assertEquals(listOf("Raket"), sections.map { it.title })
        assertEquals(7, sections.single().sports.size)
        assertEquals(emptyList(), sportPickerSections(Sport.entries, SportTab.GAME, racket))
    }

    @Test fun aShortListIsNotRepeatedUnderPopular() {
        val sections = sportPickerSections(listOf(Sport.PADEL, Sport.TENNIS, Sport.CHESS), SportTab.SPORT)
        assertEquals(listOf("Raket"), sections.map { it.title })
        assertEquals(listOf("TENNIS", "PADEL"), codes(sections.single().sports))
    }

    @Test fun thePickerOpensOnTheTabOfTheSelectedBranch() {
        assertEquals(SportTab.SPORT, sportPickerStartTab(Sport.entries, null))
        assertEquals(SportTab.GAME, sportPickerStartTab(Sport.entries, Sport.CHESS))
        assertEquals(SportTab.SPORT, sportPickerStartTab(Sport.entries, Sport.CUSTOM))
        assertEquals(SportTab.GAME, sportPickerStartTab(Sport.entries, Sport.CUSTOM, typedGame = true))
        assertEquals(SportTab.GAME, sportPickerStartTab(esportSports, Sport.TENNIS), "a list with games only")
        assertEquals(SportTab.SPORT, sportPickerStartTab(physicalSports, Sport.CUSTOM, typedGame = true), "a list with sports only")
    }

    @Test fun searchResultsAreGroupedByTabWithTheOpenTabFirstAndTheManualCodeLast() {
        val found = searchSports(Sport.entries, "kart")
        assertEquals(
            listOf(SportTab.GAME to listOf("ESPORTS_MARIO_KART"), SportTab.SPORT to listOf("KARTING")),
            groupSportsByTab(found, SportTab.GAME).map { it.first to codes(it.second) }
        )
        assertEquals(listOf<SportTab?>(SportTab.SPORT, SportTab.GAME), groupSportsByTab(found, SportTab.SPORT).map { it.first })
        assertEquals(
            listOf(SportTab.SPORT, SportTab.GAME, null),
            groupSportsByTab(listOf(Sport.CUSTOM, Sport.CHESS, Sport.TENNIS), SportTab.SPORT).map { it.first }
        )
    }

    @Test fun theBranchCountLeavesOutTheManualCode() {
        assertEquals(185, activeBranchCount(Sport.entries))
        assertEquals(131, activeBranchCount(physicalSports))
        assertEquals(54, activeBranchCount(esportSports + Sport.CUSTOM))
    }

    @Test fun aManualNameIsTrimmedAndMustHaveTwoToSixtyCharacters() {
        assertEquals("Kılıç Dövüşü", manualSportName("  Kılıç   Dövüşü "))
        assertEquals("Go", manualSportName("Go"))
        assertNull(manualSportName(" a "))
        assertNull(manualSportName(""))
        assertEquals(60, manualSportName("x".repeat(60))?.length)
        assertNull(manualSportName("x".repeat(61)))
    }

    @Test fun theAnimatedBackgroundUsesAShortCuratedEmojiList() {
        val emojis = com.matchora.app.ui.components.FlowEmojis
        assertTrue(emojis.size in 20..40, "size ${emojis.size}")
        assertEquals(emojis.distinct(), emojis)
        assertTrue(emojis.none { it.isBlank() })
    }
}
