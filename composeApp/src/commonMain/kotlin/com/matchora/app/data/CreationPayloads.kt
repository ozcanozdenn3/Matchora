package com.matchora.app.data

import androidx.compose.ui.graphics.toArgb
import com.matchora.app.domain.Sport
import com.matchora.app.state.CommunityAccess
import com.matchora.app.state.CommunityInfo
import com.matchora.app.state.MANUAL_SPORT_NAMES_MAX
import com.matchora.app.state.MatchMemoryPost
import com.matchora.app.state.TeamProfile
import com.matchora.app.state.TournamentInfo
import com.matchora.app.state.manualSportName
import kotlinx.serialization.json.JsonObject

// The typed name of a manual branch is sent only when there is one. A record that keeps CUSTOM without a name
// (made by a released app) is edited without the field, and the server keeps what it has stored.

/** Adds `customSportName` for the manual branch of a single-branch record. */
internal fun JsonObject.withCustomSportName(sport: Sport?, name: String?): JsonObject {
    val typed = name?.let(::manualSportName)?.takeIf { sport == Sport.CUSTOM } ?: return this
    return JsonObject(this + apiPayload("customSportName" to typed))
}

/** Adds `customSportNames` for the manual branch of a branch list: the usable names, each once, at most five. */
internal fun JsonObject.withCustomSportNames(sports: List<Sport>, names: List<String>): JsonObject {
    val typed = names.mapNotNull(::manualSportName).distinct().take(MANUAL_SPORT_NAMES_MAX)
    return if (Sport.CUSTOM !in sports || typed.isEmpty()) this else JsonObject(this + apiPayload("customSportNames" to typed))
}

fun TeamProfile.toApiPayload() = apiPayload(
    "name" to name, "sport" to sport, "city" to city, "area" to area,
    "homeVenue" to homeVenue, "networkScope" to networkScope.name,
    "description" to description, "availability" to availability,
    "recruitingOpen" to recruitingOpen, "requiredMmr" to requiredMmr, "badge" to badge,
    "colorHex" to ("#" + color.toArgb().toUInt().toString(16).padStart(8, '0'))
).withCustomSportName(sport, customSportName)

fun TournamentInfo.toApiPayload() = apiPayload(
    "name" to name, "sport" to sport, "format" to format, "capacity" to capacity,
    "dates" to dates, "requirement" to requirement, "feeNote" to feeNote, "isLeague" to isLeague,
    "city" to city, "area" to area, "networkScope" to networkScope.name, "venue" to venue,
    "prizeToken" to prizeToken, "prizeCash" to prizeCash, "customSportName" to customSportName,
    "organizerName" to organizer, "gamePlatform" to gamePlatform, "serverRegion" to serverRegion,
    "formatCode" to formatCode, "minRating" to minRating, "verifiedOnly" to verifiedOnly,
    "rosterSize" to rosterSize
)

/** A community's first branch is its main one; its name is the first typed name. */
private fun JsonObject.withCommunitySports(sports: List<Sport>, names: List<String>): JsonObject {
    val main = sports.firstOrNull() ?: Sport.FOOTBALL
    return JsonObject(this + apiPayload("sport" to main, "sports" to sports.map { it.name }))
        .withCustomSportName(main, names.firstNotNullOfOrNull(::manualSportName))
        .withCustomSportNames(sports, names)
}

fun CommunityInfo.toApiPayload() = apiPayload(
    "name" to name, "type" to type, "access" to access, "city" to city, "area" to area,
    "description" to description
).withCommunitySports(sports, customSportNames)

fun communityUpdatePayload(
    communityId: String, expectedVersion: Int, name: String, description: String, access: CommunityAccess,
    sports: List<Sport>, customSportNames: List<String>
) = apiPayload(
    "communityId" to communityId, "expectedVersion" to expectedVersion, "name" to name, "description" to description, "access" to access
).withCommunitySports(sports, customSportNames)

/** A new memory for the showcase; [shareThreadId] also posts it to that chat. */
fun MatchMemoryPost.toCreatePayload(shareThreadId: String?) = apiPayload(
    "caption" to caption, "sport" to sport, "venue" to venue,
    "area" to area, "city" to city, "uploadId" to remoteUploadId,
    "shareThreadId" to shareThreadId, "matchScoreTag" to matchScoreTag,
    "sceneTheme" to sceneTheme, "approximateLocation" to approximateLocation?.let {
        mapOf("latitude" to it.latitude, "longitude" to it.longitude)
    }
).withCustomSportName(sport, customSportName)

/** An edit of a published memory; [uploadId] is the photo it shows after the edit. */
fun MatchMemoryPost.toUpdatePayload(uploadId: String?) = apiPayload(
    "memoryId" to id, "expectedVersion" to version,
    "caption" to caption, "venue" to venue, "area" to area, "city" to city, "sport" to sport,
    "matchScoreTag" to matchScoreTag, "sceneTheme" to sceneTheme, "uploadId" to uploadId,
    "approximateLocation" to approximateLocation?.let { mapOf("latitude" to it.latitude, "longitude" to it.longitude) }
).withCustomSportName(sport, customSportName)
