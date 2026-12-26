package com.example.iptvplayer

interface TvApi {
    fun login(): Boolean
    fun liveCategories(): List<XCategory>
    fun vodCategories(): List<XCategory>
    fun seriesCategories(): List<XCategory>
    fun live(): List<XItem>
    fun vod(): List<XItem>
    fun series(): List<XItem>
    fun vodInfo(vodId: String): XInfo
    fun seriesDetails(seriesId: String): Pair<XInfo, List<XItem>>
    fun episodes(seriesId: String): List<XItem>
    fun shortEpg(streamId: String): List<XProgram>
    fun liveUrl(id: String): String
    fun movieUrl(id: String, ext: String?): String
    fun episodeUrl(id: String, ext: String?): String

    // Guide propre à la source (null = pas de guide local, repli sur Internet)
    fun sourceEpg(streamId: String, channelName: String, futureDays: Int): List<XProgram>? = null
}
