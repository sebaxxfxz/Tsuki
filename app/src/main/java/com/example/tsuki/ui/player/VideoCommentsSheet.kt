package com.example.tsuki.ui.player

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.auth.YouTubeAccount
import com.example.tsuki.auth.hasValidAuthCookie
import com.example.tsuki.network.video.CommentSortOption
import com.example.tsuki.network.video.CommentTimestampSpan
import com.example.tsuki.network.video.VideoComment
import com.example.tsuki.network.video.fetchCommentThreads
import com.example.tsuki.network.video.findCommentTimestamps
import com.example.tsuki.network.video.likeComment
import com.example.tsuki.network.video.loadRepliesPage
import com.example.tsuki.network.video.postComment
import com.example.tsuki.network.video.postCommentReply
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoCommentsSheet(
    videoId: String,
    cookie: String?,
    visitorData: String?,
    dataSyncId: String?,
    activeAccount: YouTubeAccount?,
    onSeekTo: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var comments by remember(videoId) { mutableStateOf<List<VideoComment>>(emptyList()) }
    var commentsContinuation by remember(videoId) { mutableStateOf<String?>(null) }
    var totalCountText by remember(videoId) { mutableStateOf<String?>(null) }
    var sortOptions by remember(videoId) { mutableStateOf<List<CommentSortOption>>(emptyList()) }
    var selectedSortTitle by remember(videoId) { mutableStateOf<String?>(null) }
    var createCommentParams by remember(videoId) { mutableStateOf<String?>(null) }
    var commentsLoading by remember(videoId) { mutableStateOf(true) }
    var commentsError by remember(videoId) { mutableStateOf(false) }
    var isLoadingMoreComments by remember(videoId) { mutableStateOf(false) }
    var expandedReplies by remember(videoId) { mutableStateOf<Map<String, List<VideoComment>>>(emptyMap()) }
    var replyContinuations by remember(videoId) { mutableStateOf<Map<String, String?>>(emptyMap()) }
    var loadingRepliesIds by remember(videoId) { mutableStateOf<Set<String>>(emptySet()) }
    var loadingMoreRepliesIds by remember(videoId) { mutableStateOf<Set<String>>(emptySet()) }
    var draftText by remember(videoId) { mutableStateOf("") }
    var replyTarget by remember(videoId) { mutableStateOf<VideoComment?>(null) }
    var isSubmittingComment by remember(videoId) { mutableStateOf(false) }
    val isSignedIn = !cookie.isNullOrBlank() && hasValidAuthCookie(cookie)

    LaunchedEffect(videoId, cookie, visitorData, dataSyncId) {
        if (videoId.isBlank()) return@LaunchedEffect
        commentsLoading = true
        commentsError = false
        withContext(Dispatchers.IO) {
            try {
                val page = fetchCommentThreads(videoId, null, cookie, visitorData, dataSyncId)
                withContext(Dispatchers.Main) {
                    comments = page.comments
                    commentsContinuation = page.continuation
                    totalCountText = page.totalCountText
                    sortOptions = page.sortOptions
                    selectedSortTitle = page.sortOptions.firstOrNull { it.isSelected }?.title ?: page.sortOptions.firstOrNull()?.title
                    createCommentParams = page.createCommentParams
                    if (page.comments.isEmpty()) commentsError = true
                    commentsLoading = false
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    commentsError = true
                    commentsLoading = false
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        commentsLoading -> stringResource(R.string.vid_comments_loading)
                        !totalCountText.isNullOrBlank() -> stringResource(R.string.vid_comments) + " ($totalCountText)"
                        comments.isNotEmpty() -> stringResource(R.string.vid_comments_count, comments.size)
                        else -> stringResource(R.string.vid_comments)
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close))
                }
            }

            if (sortOptions.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                ) {
                    items(sortOptions, key = { it.title }) { opt ->
                        FilterChip(
                            selected = selectedSortTitle == opt.title,
                            onClick = {
                                if (selectedSortTitle == opt.title) return@FilterChip
                                selectedSortTitle = opt.title
                                commentsLoading = true
                                expandedReplies = emptyMap()
                                replyContinuations = emptyMap()
                                scope.launch(Dispatchers.IO) {
                                    try {
                                        val sortedPage = fetchCommentThreads(videoId, opt.continuationToken, cookie, visitorData, dataSyncId)
                                        withContext(Dispatchers.Main) {
                                            comments = sortedPage.comments
                                            commentsContinuation = sortedPage.continuation
                                            commentsLoading = false
                                        }
                                    } catch (_: Exception) {
                                        withContext(Dispatchers.Main) { commentsLoading = false }
                                    }
                                }
                            },
                            label = { Text(opt.title) }
                        )
                    }
                }
            }

            val activeCreateParams = createCommentParams
            val activeReplyTarget = replyTarget
            val activeReplyParams = activeReplyTarget?.replyCreateParams
            if (isSignedIn && (activeCreateParams != null || activeReplyParams != null)) {
                if (activeReplyTarget != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Respondiendo a ${activeReplyTarget.author}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { replyTarget = null },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close), modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                ) {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        placeholder = {
                            Text(
                                if (activeReplyTarget != null) "Escribe una respuesta..." else "Añade un comentario...",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        singleLine = false,
                        maxLines = 3,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        enabled = draftText.isNotBlank() && !isSubmittingComment,
                        onClick = {
                            val textToSend = draftText.trim()
                            if (textToSend.isBlank()) return@IconButton
                            isSubmittingComment = true
                            scope.launch(Dispatchers.IO) {
                                val ok = if (activeReplyTarget != null && !activeReplyParams.isNullOrBlank()) {
                                    postCommentReply(textToSend, activeReplyParams, cookie, visitorData, dataSyncId)
                                } else if (!activeCreateParams.isNullOrBlank()) {
                                    postComment(textToSend, activeCreateParams, cookie, visitorData, dataSyncId)
                                } else false
                                withContext(Dispatchers.Main) {
                                    isSubmittingComment = false
                                    if (ok) {
                                        val myName = activeAccount?.accountInfo?.name?.takeIf { it.isNotBlank() } ?: "Tú"
                                        val myAvatar = activeAccount?.accountInfo?.avatarUrl
                                        val localItem = VideoComment(
                                            id = "local_${System.currentTimeMillis()}",
                                            author = myName,
                                            avatarUrl = myAvatar,
                                            text = textToSend,
                                            publishedTimeText = "Ahora"
                                        )
                                        if (activeReplyTarget != null) {
                                            val currentList = expandedReplies[activeReplyTarget.id].orEmpty()
                                            expandedReplies = expandedReplies + (activeReplyTarget.id to (currentList + localItem))
                                            comments = comments.map {
                                                if (it.id == activeReplyTarget.id) it.copy(replyCount = it.replyCount + 1) else it
                                            }
                                            replyTarget = null
                                            Toast.makeText(context, context.getString(R.string.toast_reply_posted), Toast.LENGTH_SHORT).show()
                                        } else {
                                            comments = listOf(localItem) + comments
                                            Toast.makeText(context, context.getString(R.string.toast_comment_posted), Toast.LENGTH_SHORT).show()
                                        }
                                        draftText = ""
                                    } else {
                                        Toast.makeText(context, context.getString(R.string.toast_post_failed), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    ) {
                        if (isSubmittingComment) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Enviar",
                                tint = if (draftText.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            when {
                commentsLoading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(vertical = 16.dp)) {
                        repeat(4) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(width = 110.dp, height = 12.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
                                    Box(Modifier.size(width = 240.dp, height = 12.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
                                }
                            }
                        }
                    }
                }
                commentsError || comments.isEmpty() -> {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (commentsError) stringResource(R.string.vid_comments_fail) else stringResource(R.string.vid_comments_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(comments, key = { idx, c -> "cmt_${c.id}_$idx" }) { _, comment ->
                            CommentThreadRow(
                                comment = comment,
                                isSignedIn = isSignedIn,
                                isExpanded = expandedReplies.containsKey(comment.id),
                                isLoadingReplies = loadingRepliesIds.contains(comment.id),
                                replies = expandedReplies[comment.id].orEmpty(),
                                nextReplyToken = replyContinuations[comment.id],
                                isLoadingMoreReplies = loadingMoreRepliesIds.contains(comment.id),
                                onTimestampClick = { span ->
                                    onSeekTo(span.positionMs)
                                    Toast.makeText(context, context.getString(R.string.toast_jumped_to, span.label), Toast.LENGTH_SHORT).show()
                                },
                                onLikeClick = {
                                    if (!isSignedIn) {
                                        Toast.makeText(context, context.getString(R.string.toast_sign_in_like), Toast.LENGTH_SHORT).show()
                                    } else {
                                        val targetLiked = !comment.isLiked
                                        val prevLiked = comment.isLiked
                                        val token = if (targetLiked) comment.likeActionToken else comment.unlikeActionToken
                                        if (token.isNullOrBlank()) {
                                            Toast.makeText(context, context.getString(R.string.toast_action_unavailable), Toast.LENGTH_SHORT).show()
                                        } else {
                                            comments = comments.map {
                                                if (it.id == comment.id) it.copy(isLiked = targetLiked) else it
                                            }
                                            scope.launch(Dispatchers.IO) {
                                                val ok = likeComment(
                                                    commentId = comment.id,
                                                    like = targetLiked,
                                                    actionToken = token,
                                                    cookie = cookie,
                                                    visitorData = visitorData,
                                                    dataSyncId = dataSyncId
                                                )
                                                if (!ok) {
                                                    withContext(Dispatchers.Main) {
                                                        comments = comments.map {
                                                            if (it.id == comment.id) it.copy(isLiked = prevLiked) else it
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                onReplyClick = { replyTarget = comment },
                                onToggleReplies = {
                                    val repToken = comment.replyContinuationToken
                                    if (expandedReplies.containsKey(comment.id)) {
                                        expandedReplies = expandedReplies - comment.id
                                    } else if (!loadingRepliesIds.contains(comment.id) && !repToken.isNullOrBlank()) {
                                        loadingRepliesIds = loadingRepliesIds + comment.id
                                        scope.launch(Dispatchers.IO) {
                                            try {
                                                val repPage = loadRepliesPage(repToken, cookie, visitorData, dataSyncId)
                                                withContext(Dispatchers.Main) {
                                                    expandedReplies = expandedReplies + (comment.id to repPage.replies)
                                                    replyContinuations = replyContinuations + (comment.id to repPage.continuation)
                                                    loadingRepliesIds = loadingRepliesIds - comment.id
                                                }
                                            } catch (_: Exception) {
                                                withContext(Dispatchers.Main) {
                                                    loadingRepliesIds = loadingRepliesIds - comment.id
                                                }
                                            }
                                        }
                                    }
                                },
                                onLoadMoreReplies = { nextRepToken ->
                                    if (!loadingMoreRepliesIds.contains(comment.id)) {
                                        loadingMoreRepliesIds = loadingMoreRepliesIds + comment.id
                                        scope.launch(Dispatchers.IO) {
                                            try {
                                                val repPage = loadRepliesPage(nextRepToken, cookie, visitorData, dataSyncId)
                                                withContext(Dispatchers.Main) {
                                                    val cur = expandedReplies[comment.id].orEmpty()
                                                    val existingIds = cur.map { it.id }.toSet()
                                                    expandedReplies = expandedReplies + (comment.id to (cur + repPage.replies.filterNot { it.id in existingIds }))
                                                    replyContinuations = replyContinuations + (comment.id to repPage.continuation)
                                                    loadingMoreRepliesIds = loadingMoreRepliesIds - comment.id
                                                }
                                            } catch (_: Exception) {
                                                withContext(Dispatchers.Main) {
                                                    loadingMoreRepliesIds = loadingMoreRepliesIds - comment.id
                                                }
                                            }
                                        }
                                    }
                                }
                            )
                        }

                        if (commentsContinuation != null) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isLoadingMoreComments) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        OutlinedButton(
                                            onClick = {
                                                val cont = commentsContinuation ?: return@OutlinedButton
                                                isLoadingMoreComments = true
                                                scope.launch(Dispatchers.IO) {
                                                    try {
                                                        val nextPage = fetchCommentThreads(videoId, cont, cookie, visitorData, dataSyncId)
                                                        withContext(Dispatchers.Main) {
                                                            comments = comments + nextPage.comments
                                                            commentsContinuation = nextPage.continuation
                                                            isLoadingMoreComments = false
                                                        }
                                                    } catch (_: Exception) {
                                                        withContext(Dispatchers.Main) {
                                                            isLoadingMoreComments = false
                                                        }
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Cargar más comentarios")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentThreadRow(
    comment: VideoComment,
    isSignedIn: Boolean,
    isExpanded: Boolean,
    isLoadingReplies: Boolean,
    replies: List<VideoComment>,
    nextReplyToken: String?,
    isLoadingMoreReplies: Boolean,
    onTimestampClick: (CommentTimestampSpan) -> Unit,
    onLikeClick: () -> Unit,
    onReplyClick: () -> Unit,
    onToggleReplies: () -> Unit,
    onLoadMoreReplies: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (comment.isPinned) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(start = 44.dp, bottom = 3.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "Fijado",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                if (!comment.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = com.example.tsuki.ui.components.rememberAvatarImageModel(comment.avatarUrl),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = comment.author.take(1).uppercase(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (comment.isAuthorChannelOwner) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = comment.author,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    } else {
                        Text(
                            text = comment.author,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    comment.publishedTimeText?.takeIf { it.isNotBlank() }?.let { published ->
                        Text(
                            text = published,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                CommentTextWithTimestamps(
                    text = comment.text,
                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    onTimestampClick = onTimestampClick
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.clickable(onClick = onLikeClick)
                    ) {
                        Icon(
                            imageVector = if (comment.isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                            contentDescription = null,
                            tint = if (comment.isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        comment.likesCountText?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (comment.isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (comment.isHearted) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    if (isSignedIn && !comment.replyCreateParams.isNullOrBlank()) {
                        Text(
                            text = "Responder",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable(onClick = onReplyClick)
                        )
                    }

                    if (comment.replyCount > 0 && !comment.replyContinuationToken.isNullOrBlank()) {
                        Text(
                            text = if (isLoadingReplies) "Cargando respuestas..."
                                   else if (isExpanded) "Ocultar respuestas"
                                   else "Ver ${comment.replyCount} respuestas",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClick = onToggleReplies)
                        )
                    }
                }

                if (isExpanded && replies.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        replies.forEach { reply ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!reply.avatarUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = com.example.tsuki.ui.components.rememberAvatarImageModel(reply.avatarUrl),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Text(
                                            text = reply.author.take(1).uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = reply.author,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    CommentTextWithTimestamps(
                                        text = reply.text,
                                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                                        onTimestampClick = onTimestampClick
                                    )
                                }
                            }
                        }
                        if (!nextReplyToken.isNullOrBlank()) {
                            if (isLoadingMoreReplies) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text(
                                    text = "Ver más respuestas",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .clickable { onLoadMoreReplies(nextReplyToken) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentTextWithTimestamps(
    text: String,
    style: TextStyle,
    onTimestampClick: (CommentTimestampSpan) -> Unit
) {
    val spans = remember(text) { findCommentTimestamps(text) }
    if (spans.isEmpty()) {
        Text(text = text, style = style)
        return
    }
    val linkColor = MaterialTheme.colorScheme.primary
    val annotated = remember(text, spans, linkColor) {
        buildAnnotatedString {
            var cursor = 0
            for (span in spans) {
                if (span.start > cursor) {
                    append(text.substring(cursor, span.start))
                }
                pushLink(
                    LinkAnnotation.Clickable(
                        tag = "ts_${span.positionMs}",
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    ) {
                        onTimestampClick(span)
                    }
                )
                append(span.label)
                pop()
                cursor = span.end
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }
    Text(text = annotated, style = style)
}
