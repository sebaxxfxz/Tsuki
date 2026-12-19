package com.example.tsuki.network.video

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class CommentSortOption(
    val title: String,
    val continuationToken: String,
    val isSelected: Boolean = false
)

@Serializable
data class CommentRepliesPage(
    val replies: List<VideoComment>,
    val continuation: String? = null
)

data class CommentTimestampSpan(
    val start: Int,
    val end: Int,
    val label: String,
    val positionMs: Long
)

@Serializable
data class VideoComment(
    val id: String,
    val author: String,
    val avatarUrl: String?,
    val text: String,
    val likesCountText: String? = null,
    val publishedTimeText: String? = null,
    val replyCount: Int = 0,
    val replyContinuationToken: String? = null,
    val isLiked: Boolean = false,
    val isHearted: Boolean = false,
    val isPinned: Boolean = false,
    val likeActionToken: String? = null,
    val unlikeActionToken: String? = null,
    val replyCreateParams: String? = null,
    val isAuthorChannelOwner: Boolean = false
)

@Serializable
data class CommentThreadPage(
    val comments: List<VideoComment>,
    val continuation: String?,
    val totalCountText: String? = null,
    val sortOptions: List<CommentSortOption> = emptyList(),
    val createCommentParams: String? = null
)

private val TIMESTAMP_REGEX = Regex("(?<![\\w:])(?:(\\d{1,2}):)?([0-5]?\\d):([0-5]\\d)(?![\\w:])")

fun findCommentTimestamps(text: String): List<CommentTimestampSpan> {
    if (text.isBlank()) return emptyList()
    return TIMESTAMP_REGEX.findAll(text).mapNotNull { match ->
        val hours = match.groupValues[1].takeIf { it.isNotEmpty() }?.toLongOrNull() ?: 0L
        val mins = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
        val secs = match.groupValues[3].toLongOrNull() ?: return@mapNotNull null
        val positionMs = ((hours * 3600L) + (mins * 60L) + secs) * 1000L
        CommentTimestampSpan(
            start = match.range.first,
            end = match.range.last + 1,
            label = match.value,
            positionMs = positionMs
        )
    }.toList()
}

suspend fun fetchCommentThreads(
    videoId: String,
    continuation: String? = null,
    cookie: String? = null,
    visitorData: String? = null,
    dataSyncId: String? = null
): CommentThreadPage {
    var totalCountFromWatchNext: String? = null
    return try {
        if (continuation.isNullOrBlank()) {
            val watchNextBody = buildJsonObject {
                put("context", VideoNetworkClient.buildClientContext(visitorData, dataSyncId))
                put("videoId", videoId)
            }
            val watchNextResponse = VideoNetworkClient.postInnerTube("next", watchNextBody, cookie, visitorData)
            val initialToken = parseCommentTokenFromWatchNext(watchNextResponse)
            totalCountFromWatchNext = parseCommentTotalCountFromWatchNext(watchNextResponse)

            val page = if (initialToken.isNullOrBlank()) {
                CommentThreadPage(emptyList(), null, totalCountFromWatchNext)
            } else {
                val commentsBody = buildJsonObject {
                    put("context", VideoNetworkClient.buildClientContext(visitorData, dataSyncId))
                    put("continuation", initialToken)
                }
                val commentsResponse = VideoNetworkClient.postInnerTube("next", commentsBody, cookie, visitorData)
                val parsed = parseCommentsFromResponse(commentsResponse)
                if (parsed.totalCountText == null && totalCountFromWatchNext != null) {
                    parsed.copy(totalCountText = totalCountFromWatchNext)
                } else {
                    parsed
                }
            }
            if (page.comments.isNotEmpty()) {
                page
            } else {
                val fallback = fetchCommentsFallbackNewPipe(videoId)
                if (fallback.isNotEmpty()) {
                    CommentThreadPage(
                        comments = fallback,
                        continuation = null,
                        totalCountText = page.totalCountText ?: totalCountFromWatchNext,
                        sortOptions = page.sortOptions,
                        createCommentParams = page.createCommentParams
                    )
                } else {
                    page
                }
            }
        } else {
            val commentsBody = buildJsonObject {
                put("context", VideoNetworkClient.buildClientContext(visitorData, dataSyncId))
                put("continuation", continuation)
            }
            val commentsResponse = VideoNetworkClient.postInnerTube("next", commentsBody, cookie, visitorData)
            parseCommentsFromResponse(commentsResponse)
        }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        if (continuation.isNullOrBlank()) {
            val fallback = fetchCommentsFallbackNewPipe(videoId)
            CommentThreadPage(fallback, null, totalCountFromWatchNext)
        } else {
            CommentThreadPage(emptyList(), null, null)
        }
    }
}

private suspend fun fetchCommentsFallbackNewPipe(videoId: String): List<VideoComment> = withContext(Dispatchers.IO) {
    try {
        val extractor = org.schabi.newpipe.extractor.ServiceList.YouTube
            .getCommentsExtractor("https://www.youtube.com/watch?v=$videoId")
        extractor.fetchPage()
        extractor.initialPage?.items?.mapNotNull { item ->
            try {
                val text = item.commentText?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val author = item.uploaderName?.takeIf { it.isNotBlank() }
                    ?: item.name?.takeIf { it.isNotBlank() }
                    ?: "Anonymous"
                val avatar = com.example.tsuki.network.ImageUrlPolicy.normalizeImageUrl(
                    item.uploaderAvatars?.maxByOrNull { it.height }?.url
                        ?: item.thumbnails?.maxByOrNull { it.height }?.url
                )
                val id = item.commentId?.takeIf { it.isNotBlank() }
                    ?: item.url?.ifBlank { null }
                    ?: (author + text).hashCode().toString()
                VideoComment(
                    id = id,
                    author = author,
                    avatarUrl = avatar,
                    text = text,
                    likesCountText = item.likeCount.takeIf { it > 0 }?.toString(),
                    publishedTimeText = item.textualUploadDate,
                    replyCount = item.replyCount.coerceAtLeast(0),
                    isHearted = item.isHeartedByUploader,
                    isPinned = item.isPinned
                )
            } catch (_: Exception) {
                null
            }
        }?.take(50) ?: emptyList()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        emptyList()
    }
}

suspend fun loadRepliesPage(
    replyToken: String,
    cookie: String? = null,
    visitorData: String? = null,
    dataSyncId: String? = null
): CommentRepliesPage {
    if (replyToken.isBlank()) return CommentRepliesPage(emptyList(), null)
    return try {
        val body = buildJsonObject {
            put("context", VideoNetworkClient.buildClientContext(visitorData, dataSyncId))
            put("continuation", replyToken)
        }
        val response = VideoNetworkClient.postInnerTube("next", body, cookie, visitorData)
        parseRepliesPageFromResponse(response)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        CommentRepliesPage(emptyList(), null)
    }
}

suspend fun loadReplies(
    replyToken: String,
    cookie: String? = null,
    visitorData: String? = null
): List<VideoComment> = loadRepliesPage(replyToken, cookie, visitorData).replies

suspend fun likeComment(
    commentId: String,
    like: Boolean,
    actionToken: String? = null,
    cookie: String? = null,
    visitorData: String? = null,
    dataSyncId: String? = null
): Boolean {
    if (cookie.isNullOrBlank()) return false
    val token = actionToken?.takeIf { it.isNotBlank() } ?: return false

    return try {
        val body = buildJsonObject {
            put("context", VideoNetworkClient.buildClientContext(visitorData, dataSyncId))
            put("actions", buildJsonArray { add(token) })
        }
        val response = VideoNetworkClient.postInnerTube("comment/perform_comment_action", body, cookie, visitorData)
        val respObj = response.asObject()
        respObj != null && !respObj.containsKey("error")
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        false
    }
}

suspend fun postComment(
    commentText: String,
    createCommentParams: String,
    cookie: String?,
    visitorData: String? = null,
    dataSyncId: String? = null
): Boolean {
    if (cookie.isNullOrBlank() || createCommentParams.isBlank() || commentText.isBlank()) return false
    return try {
        val body = buildJsonObject {
            put("context", VideoNetworkClient.buildClientContext(visitorData, dataSyncId))
            put("createCommentParams", createCommentParams)
            put("commentText", commentText)
        }
        val response = VideoNetworkClient.postInnerTube("comment/create_comment", body, cookie, visitorData)
        val respObj = response.asObject()
        respObj != null && !respObj.containsKey("error")
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        false
    }
}

suspend fun postCommentReply(
    replyText: String,
    createReplyParams: String,
    cookie: String?,
    visitorData: String? = null,
    dataSyncId: String? = null
): Boolean {
    if (cookie.isNullOrBlank() || createReplyParams.isBlank() || replyText.isBlank()) return false
    return try {
        val body = buildJsonObject {
            put("context", VideoNetworkClient.buildClientContext(visitorData, dataSyncId))
            put("createReplyParams", createReplyParams)
            put("commentText", replyText)
        }
        val response = VideoNetworkClient.postInnerTube("comment/create_comment_reply", body, cookie, visitorData)
        val respObj = response.asObject()
        respObj != null && !respObj.containsKey("error")
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        false
    }
}

fun parseCommentTokenFromWatchNext(watchNextJson: JsonElement): String? {
    val rootObj = watchNextJson.asObject() ?: return null

    val panels = rootObj["engagementPanels"]?.asArray()
    if (panels != null) {
        for (panel in panels) {
            val renderer = panel.asObject()?.get("engagementPanelSectionListRenderer")?.asObject() ?: continue
            val id = renderer["panelIdentifier"].asString().orEmpty()
            if (!id.contains("comment", ignoreCase = true)) continue

            val content = renderer["content"]?.asObject() ?: continue
            val directToken = content["continuationItemRenderer"]?.asObject()
                ?.get("continuationEndpoint")?.asObject()
                ?.get("continuationCommand")?.asObject()
                ?.get("token").asString()
            if (!directToken.isNullOrBlank()) return directToken

            val sectionList = content["sectionListRenderer"]?.asObject()
            val sectionContents = sectionList?.get("contents")?.asArray()
            if (sectionContents != null) {
                for (item in sectionContents) {
                    val token = item.asObject()?.get("continuationItemRenderer")?.asObject()
                        ?.get("continuationEndpoint")?.asObject()
                        ?.get("continuationCommand")?.asObject()
                        ?.get("token").asString()
                    if (!token.isNullOrBlank()) return token
                }
            }
        }
    }

    val contents = rootObj["contents"]?.asObject()
    val twoCol = contents?.get("twoColumnWatchNextResults")?.asObject()
    val results = twoCol?.get("results")?.asObject()
    val innerResults = results?.get("results")?.asObject()
    val sectionContents = innerResults?.get("contents")?.asArray()
    if (sectionContents != null) {
        for (sec in sectionContents) {
            val itemSec = sec.asObject()?.get("itemSectionRenderer")?.asObject() ?: continue
            val secId = itemSec["sectionIdentifier"].asString().orEmpty()
            if (secId == "comment-item-section" || secId.contains("comment", ignoreCase = true)) {
                val secItems = itemSec["contents"]?.asArray() ?: continue
                for (it in secItems) {
                    val token = it.asObject()?.get("continuationItemRenderer")?.asObject()
                        ?.get("continuationEndpoint")?.asObject()
                        ?.get("continuationCommand")?.asObject()
                        ?.get("token").asString()
                    if (!token.isNullOrBlank()) return token
                }
            }
        }
    }

    return null
}

fun parseCommentTotalCountFromWatchNext(watchNextJson: JsonElement): String? {
    val rootObj = watchNextJson.asObject() ?: return null
    val panels = rootObj["engagementPanels"]?.asArray()
    if (panels != null) {
        for (panel in panels) {
            val renderer = panel.asObject()?.get("engagementPanelSectionListRenderer")?.asObject() ?: continue
            val id = renderer["panelIdentifier"].asString().orEmpty()
            if (!id.contains("comment", ignoreCase = true)) continue
            val header = renderer["header"]?.asObject()?.get("engagementPanelTitleHeaderRenderer")?.asObject()
            val text = header?.get("contextualInfo").extractText()
            if (!text.isNullOrBlank()) return text
        }
    }
    return null
}

private fun parseCommentsHeader(
    header: JsonObject,
    outSortOptions: MutableList<CommentSortOption>
): Pair<String?, String?> {
    val countText = header["countText"].extractText()
    val subMenuItems = header["sortMenu"]?.asObject()
        ?.get("sortFilterSubMenuRenderer")?.asObject()
        ?.get("subMenuItems")?.asArray().orEmpty()
    if (outSortOptions.isEmpty()) {
        for (item in subMenuItems) {
            val itemObj = item.asObject() ?: continue
            val title = itemObj["title"].asString()?.takeIf { it.isNotBlank() } ?: continue
            val token = itemObj["serviceEndpoint"]?.asObject()
                ?.get("continuationCommand")?.asObject()
                ?.get("token").asString()?.takeIf { it.isNotBlank() } ?: continue
            val selected = itemObj["selected"]?.asString() == "true"
            outSortOptions.add(CommentSortOption(title, token, selected))
        }
    }
    val createParams = header["createRenderer"]?.asObject()
        ?.get("commentSimpleboxRenderer")?.asObject()
        ?.get("submitButton")?.asObject()
        ?.get("buttonRenderer")?.asObject()
        ?.get("serviceEndpoint")?.asObject()
        ?.get("createCommentEndpoint")?.asObject()
        ?.get("createCommentParams").asString()
    return countText to createParams
}

fun parseCommentsFromResponse(commentsJson: JsonElement): CommentThreadPage {
    return try {
        val rootObj = commentsJson.asObject() ?: return CommentThreadPage(emptyList(), null)
        val comments = mutableListOf<VideoComment>()
        var nextContinuation: String? = null
        var totalCount: String? = null
        var createCommentParams: String? = null
        val sortOptions = mutableListOf<CommentSortOption>()

        val mutations = mutableMapOf<String, JsonObject>()
        val authorMutations = mutableMapOf<String, JsonObject>()
        val toolbarStateMutations = mutableMapOf<String, JsonObject>()
        val toolbarSurfaceMutations = mutableMapOf<String, JsonObject>()
        extractCommentMutations(
            rootObj = rootObj,
            mutations = mutations,
            authorMutations = authorMutations,
            toolbarStateMutations = toolbarStateMutations,
            toolbarSurfaceMutations = toolbarSurfaceMutations
        )

        val endpoints = rootObj["onResponseReceivedEndpoints"]?.asArray()
        val rawItems = mutableListOf<JsonElement>()
        if (endpoints != null) {
            for (ep in endpoints) {
                val epObj = ep.asObject() ?: continue
                val action = epObj["appendContinuationItemsAction"]?.asObject()
                    ?: epObj["reloadContinuationItemsCommand"]?.asObject()
                val header = action?.get("header")?.asObject()?.get("commentsHeaderRenderer")?.asObject()
                if (header != null) {
                    val (cnt, cParams) = parseCommentsHeader(header, sortOptions)
                    if (totalCount == null) totalCount = cnt
                    if (createCommentParams == null) createCommentParams = cParams
                }
                val items = action?.get("continuationItems")?.asArray()
                if (items != null) {
                    rawItems.addAll(items)
                }
            }
        }

        for (item in rawItems) {
            val itemObj = item.asObject() ?: continue

            val inlineHeader = itemObj["commentsHeaderRenderer"]?.asObject()
            if (inlineHeader != null) {
                val (cnt, cParams) = parseCommentsHeader(inlineHeader, sortOptions)
                if (totalCount == null) totalCount = cnt
                if (createCommentParams == null) createCommentParams = cParams
                continue
            }

            val thread = itemObj["commentThreadRenderer"]?.asObject()
            if (thread != null) {
                val parsed = parseSingleCommentThread(
                    thread = thread,
                    mutations = mutations,
                    authorMutations = authorMutations,
                    toolbarStateMutations = toolbarStateMutations,
                    toolbarSurfaceMutations = toolbarSurfaceMutations
                )
                if (parsed != null) {
                    comments.add(parsed)
                }
                continue
            }

            val commentRenderer = itemObj["commentRenderer"]?.asObject()
            if (commentRenderer != null) {
                val parsed = parseClassicCommentRenderer(commentRenderer)
                if (parsed != null) {
                    comments.add(parsed)
                }
                continue
            }

            val viewModel = itemObj["commentViewModel"]?.asObject()
            if (viewModel != null) {
                val parsed = parseCommentViewModel(
                    viewModel = viewModel,
                    mutations = mutations,
                    authorMutations = authorMutations,
                    toolbarStateMutations = toolbarStateMutations,
                    toolbarSurfaceMutations = toolbarSurfaceMutations,
                    replyToken = null,
                    threadPinned = false
                )
                if (parsed != null) {
                    comments.add(parsed)
                }
                continue
            }

            val cir = itemObj["continuationItemRenderer"]?.asObject()
            if (cir != null && nextContinuation == null) {
                nextContinuation = cir["continuationEndpoint"]?.asObject()
                    ?.get("continuationCommand")?.asObject()
                    ?.get("token").asString()
                    ?: cir["button"]?.asObject()
                        ?.get("buttonRenderer")?.asObject()
                        ?.get("command")?.asObject()
                        ?.get("continuationCommand")?.asObject()
                        ?.get("token").asString()
            }
        }

        CommentThreadPage(
            comments = comments,
            continuation = nextContinuation,
            totalCountText = totalCount,
            sortOptions = sortOptions,
            createCommentParams = createCommentParams
        )
    } catch (e: Exception) {
        CommentThreadPage(emptyList(), null)
    }
}

fun parseRepliesPageFromResponse(repliesJson: JsonElement): CommentRepliesPage {
    return try {
        val rootObj = repliesJson.asObject() ?: return CommentRepliesPage(emptyList(), null)
        val results = mutableListOf<VideoComment>()
        var nextContinuation: String? = null
        val mutations = mutableMapOf<String, JsonObject>()
        val authorMutations = mutableMapOf<String, JsonObject>()
        val toolbarStateMutations = mutableMapOf<String, JsonObject>()
        val toolbarSurfaceMutations = mutableMapOf<String, JsonObject>()
        extractCommentMutations(
            rootObj = rootObj,
            mutations = mutations,
            authorMutations = authorMutations,
            toolbarStateMutations = toolbarStateMutations,
            toolbarSurfaceMutations = toolbarSurfaceMutations
        )
        val endpoints = rootObj["onResponseReceivedEndpoints"]?.asArray() ?: return CommentRepliesPage(emptyList(), null)

        for (ep in endpoints) {
            val epObj = ep.asObject() ?: continue
            val action = epObj["appendContinuationItemsAction"]?.asObject()
                ?: epObj["reloadContinuationItemsCommand"]?.asObject()
            val items = action?.get("continuationItems")?.asArray() ?: continue

            for (item in items) {
                val itemObj = item.asObject() ?: continue
                val commentRenderer = itemObj["commentRenderer"]?.asObject()
                if (commentRenderer != null) {
                    parseClassicCommentRenderer(commentRenderer)?.let { results.add(it) }
                    continue
                }
                val viewModel = itemObj["commentViewModel"]?.asObject()
                if (viewModel != null) {
                    parseCommentViewModel(
                        viewModel = viewModel,
                        mutations = mutations,
                        authorMutations = authorMutations,
                        toolbarStateMutations = toolbarStateMutations,
                        toolbarSurfaceMutations = toolbarSurfaceMutations,
                        replyToken = null,
                        threadPinned = false
                    )?.let { results.add(it) }
                    continue
                }
                val cir = itemObj["continuationItemRenderer"]?.asObject()
                if (cir != null && nextContinuation == null) {
                    nextContinuation = cir["continuationEndpoint"]?.asObject()
                        ?.get("continuationCommand")?.asObject()
                        ?.get("token").asString()
                        ?: cir["button"]?.asObject()
                            ?.get("buttonRenderer")?.asObject()
                            ?.get("command")?.asObject()
                            ?.get("continuationCommand")?.asObject()
                            ?.get("token").asString()
                }
            }
        }
        CommentRepliesPage(results, nextContinuation)
    } catch (e: Exception) {
        CommentRepliesPage(emptyList(), null)
    }
}

fun parseRepliesFromResponse(repliesJson: JsonElement): List<VideoComment> =
    parseRepliesPageFromResponse(repliesJson).replies

private fun extractCommentMutations(
    rootObj: JsonObject,
    mutations: MutableMap<String, JsonObject>,
    authorMutations: MutableMap<String, JsonObject>,
    toolbarStateMutations: MutableMap<String, JsonObject>,
    toolbarSurfaceMutations: MutableMap<String, JsonObject>
) {
    val frameworkUpdates = rootObj["frameworkUpdates"]?.asObject() ?: return
    val entityBatch = frameworkUpdates["entityBatchUpdate"]?.asObject() ?: return
    val mutationList = entityBatch["mutations"]?.asArray() ?: entityBatch["payloads"]?.asArray() ?: return
    for (m in mutationList) {
        val mObj = m.asObject() ?: continue
        val nestedPayload = mObj["payload"]?.asObject()
        val commentPayload = nestedPayload?.get("commentEntityPayload")?.asObject()
            ?: mObj["commentEntityPayload"]?.asObject()
        val authorPayload = nestedPayload?.get("authorEntityPayload")?.asObject()
            ?: mObj["authorEntityPayload"]?.asObject()
        val toolbarStatePayload = nestedPayload?.get("engagementToolbarStateEntityPayload")?.asObject()
            ?: mObj["engagementToolbarStateEntityPayload"]?.asObject()
        val toolbarSurfacePayload = nestedPayload?.get("engagementToolbarSurfaceEntityPayload")?.asObject()
            ?: mObj["engagementToolbarSurfaceEntityPayload"]?.asObject()
        val key = mObj["entityKey"].asString()
            ?: mObj["key"].asString()
            ?: commentPayload?.get("key").asString()
            ?: authorPayload?.get("key").asString()
            ?: toolbarStatePayload?.get("key").asString()
            ?: toolbarSurfacePayload?.get("key").asString()
        if (key != null) {
            when {
                authorPayload != null -> authorMutations[key] = authorPayload
                toolbarStatePayload != null -> toolbarStateMutations[key] = toolbarStatePayload
                toolbarSurfacePayload != null -> toolbarSurfaceMutations[key] = toolbarSurfacePayload
                else -> mutations[key] = mObj
            }
        }
    }
}

private fun parseSingleCommentThread(
    thread: JsonObject,
    mutations: Map<String, JsonObject>,
    authorMutations: Map<String, JsonObject>,
    toolbarStateMutations: Map<String, JsonObject>,
    toolbarSurfaceMutations: Map<String, JsonObject>
): VideoComment? {
    val commentWrapper = thread["comment"]?.asObject()
    val viewModel = thread["commentViewModel"]?.asObject()?.get("commentViewModel")?.asObject()
        ?: commentWrapper?.get("commentViewModel")?.asObject()
        ?: thread["commentViewModel"]?.asObject()
    if (viewModel != null) {
        val repliesObj = thread["replies"]?.asObject()
        val replyToken = repliesObj?.get("commentRepliesRenderer")?.asObject()
            ?.get("contents")?.asArray()?.firstOrNull()?.asObject()
            ?.get("continuationItemRenderer")?.asObject()
            ?.get("continuationEndpoint")?.asObject()
            ?.get("continuationCommand")?.asObject()
            ?.get("token").asString()
        val isPinned = thread.containsKey("isPinned") || thread.containsKey("pinnedCommentBadge")
        return parseCommentViewModel(
            viewModel = viewModel,
            mutations = mutations,
            authorMutations = authorMutations,
            toolbarStateMutations = toolbarStateMutations,
            toolbarSurfaceMutations = toolbarSurfaceMutations,
            replyToken = replyToken,
            threadPinned = isPinned
        )
    }

    val classic = commentWrapper?.get("commentRenderer")?.asObject()
    if (classic != null) {
        return parseClassicCommentRenderer(classic)
    }

    return null
}

private fun parseCommentViewModel(
    viewModel: JsonObject,
    mutations: Map<String, JsonObject>,
    authorMutations: Map<String, JsonObject>,
    toolbarStateMutations: Map<String, JsonObject>,
    toolbarSurfaceMutations: Map<String, JsonObject>,
    replyToken: String?,
    threadPinned: Boolean
): VideoComment? {
    val commentKey = viewModel["commentKey"].asString() ?: ""
    val mutation = mutations[commentKey]
    val payload = mutation?.get("payload")?.asObject()?.get("commentEntityPayload")?.asObject()
        ?: mutation?.get("commentEntityPayload")?.asObject()
        ?: mutation
        ?: return null
    val props = payload["properties"]?.asObject()
    val author = payload["author"]?.asObject()
    val toolbar = payload["toolbar"]?.asObject()
    val id = props?.get("commentId").asString()
        ?: viewModel["commentId"].asString()
        ?: commentKey.ifBlank { return null }
    val text = (props?.get("content").extractText()
        ?: props?.get("content")?.asObject()?.get("contentText").extractText())
        ?.takeIf { it.isNotBlank() }
        ?: return null

    val authorKey = author?.get("key").asString()
    val resolvedAuthor = authorKey?.let { authorMutations[it] }
    val authorName = resolvedAuthor?.get("displayName").asString()
        ?: author?.get("displayName").asString()
        ?: "Anonymous"
    val avatar = com.example.tsuki.network.ImageUrlPolicy.normalizeImageUrl(
        resolvedAuthor?.get("avatar")?.asObject()?.extractBestThumbnail()
            ?: resolvedAuthor?.get("avatarThumbnailUrl").asString()
            ?: author?.get("avatarThumbnailUrl").asString()
            ?: payload["avatar"]?.asObject()?.get("image").extractBestThumbnail()
    )

    val toolbarStateKey = viewModel["toolbarStateKey"].asString()
    val toolbarSurfaceKey = viewModel["toolbarSurfaceKey"].asString()
    val toolbarState = toolbarStateKey?.let { toolbarStateMutations[it] }
    val toolbarSurface = toolbarSurfaceKey?.let { toolbarSurfaceMutations[it] }

    val replyCount = toolbar?.get("replyCount").asString()?.toIntOrNull() ?: 0
    val likesText = toolbar?.get("likeCountNotliked").extractText()?.takeIf { it != "0" }
        ?: toolbar?.get("likeCountLiked").extractText()?.takeIf { it != "0" }
    val pubText = props?.get("publishedTime").extractText()
        ?: props?.get("publishedTimeText").extractText()
    val isPinned = threadPinned || props?.get("pinnedText") != null || viewModel["pinnedText"] != null
    val isLiked = toolbarState?.get("likeState").asString()?.equals("TOOLBAR_LIKE_STATE_LIKED", ignoreCase = true) == true
    val isHearted = toolbarState?.get("heartState").asString()?.equals("TOOLBAR_HEART_STATE_HEARTED", ignoreCase = true) == true ||
        !toolbar?.get("heartActiveTooltip").asString().isNullOrBlank()
    val likeActionToken = toolbarSurface?.get("likeCommand")?.asObject()
        ?.get("innertubeCommand")?.asObject()
        ?.get("performCommentActionEndpoint")?.asObject()
        ?.get("action").asString()
    val unlikeActionToken = toolbarSurface?.get("unlikeCommand")?.asObject()
        ?.get("innertubeCommand")?.asObject()
        ?.get("performCommentActionEndpoint")?.asObject()
        ?.get("action").asString()
    val replyCreateParams = toolbarSurface?.get("replyCommand")?.asObject()
        ?.get("innertubeCommand")?.asObject()
        ?.get("createCommentReplyDialogEndpoint")?.asObject()
        ?.get("dialog")?.asObject()
        ?.get("commentReplyDialogRenderer")?.asObject()
        ?.get("replyButton")?.asObject()
        ?.get("buttonRenderer")?.asObject()
        ?.get("serviceEndpoint")?.asObject()
        ?.get("createCommentReplyEndpoint")?.asObject()
        ?.get("createReplyParams").asString()
    val isAuthorChannelOwner = author?.get("isCreator")?.asString() == "true" ||
        resolvedAuthor?.get("isCreator")?.asString() == "true"

    return VideoComment(
        id = id,
        author = authorName,
        avatarUrl = avatar,
        text = text,
        likesCountText = likesText,
        publishedTimeText = pubText,
        replyCount = replyCount,
        replyContinuationToken = replyToken,
        isLiked = isLiked,
        isHearted = isHearted,
        isPinned = isPinned,
        likeActionToken = likeActionToken,
        unlikeActionToken = unlikeActionToken,
        replyCreateParams = replyCreateParams,
        isAuthorChannelOwner = isAuthorChannelOwner
    )
}

private fun parseClassicCommentRenderer(renderer: JsonObject): VideoComment? {
    val id = renderer["commentId"].asString()?.takeIf { it.isNotBlank() } ?: return null
    val author = renderer["authorText"].extractText() ?: "Anonymous"
    val avatar = renderer["authorThumbnail"].extractBestThumbnail()
    val text = renderer["contentText"].extractText().orEmpty()
    val likes = renderer["voteCount"].extractText()?.takeIf { it != "0" }
    val pub = renderer["publishedTimeText"].extractText()

    val actionButtons = renderer["actionButtons"]?.asObject()
        ?.get("commentActionButtonsRenderer")?.asObject()
    val likeButton = actionButtons?.get("likeButton")?.asObject()
        ?.get("toggleButtonRenderer")?.asObject()
    val likeActionToken = likeButton?.get("defaultServiceEndpoint")?.asObject()
        ?.get("performCommentActionEndpoint")?.asObject()
        ?.get("action").asString()
    val unlikeActionToken = likeButton?.get("toggledServiceEndpoint")?.asObject()
        ?.get("performCommentActionEndpoint")?.asObject()
        ?.get("action").asString()
    val isLiked = likeButton?.get("isToggled")?.asString() == "true"

    val isHearted = actionButtons?.containsKey("creatorHeart") == true
    val isPinned = renderer.containsKey("pinnedCommentBadge")
    val isAuthorChannelOwner = renderer["authorIsChannelOwner"]?.asString() == "true"
    val replyCreateParams = actionButtons?.get("replyButton")?.asObject()
        ?.get("buttonRenderer")?.asObject()
        ?.get("navigationEndpoint")?.asObject()
        ?.get("createCommentReplyDialogEndpoint")?.asObject()
        ?.get("dialog")?.asObject()
        ?.get("commentReplyDialogRenderer")?.asObject()
        ?.get("replyButton")?.asObject()
        ?.get("buttonRenderer")?.asObject()
        ?.get("serviceEndpoint")?.asObject()
        ?.get("createCommentReplyEndpoint")?.asObject()
        ?.get("createReplyParams").asString()

    return VideoComment(
        id = id,
        author = author,
        avatarUrl = avatar,
        text = text,
        likesCountText = likes,
        publishedTimeText = pub,
        replyCount = 0,
        replyContinuationToken = null,
        isLiked = isLiked,
        isHearted = isHearted,
        isPinned = isPinned,
        likeActionToken = likeActionToken,
        unlikeActionToken = unlikeActionToken,
        replyCreateParams = replyCreateParams,
        isAuthorChannelOwner = isAuthorChannelOwner
    )
}
