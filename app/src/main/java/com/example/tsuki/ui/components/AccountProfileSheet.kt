package com.example.tsuki.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.tsuki.R
import com.example.tsuki.auth.YouTubeAccount
import com.example.tsuki.network.YouTubeAccountInfo

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AccountProfileSheet(
    accountInfo: YouTubeAccountInfo,
    accounts: List<YouTubeAccount>,
    activeAccountId: String?,
    onDismiss: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onRemoveAccount: ((String) -> Unit)? = null,
    onAddAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmSignOut by remember { mutableStateOf(false) }

    val displayName = accountInfo.name.takeIf { it.isNotBlank() } ?: stringResource(R.string.home_google_account)
    val handle = accountInfo.channelHandle?.takeIf { it.isNotBlank() }
    val email = accountInfo.email?.takeIf { it.isNotBlank() }
    val savedAccounts = if (accounts.size > 1) accounts else emptyList()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AccountAvatar(
                        avatarUrl = accountInfo.avatarUrl,
                        name = displayName,
                        size = 88.dp,
                        shape = MaterialShapes.Cookie9Sided.toShape()
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.headlineSmallEmphasized,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        listOfNotNull(handle, email).forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = stringResource(R.string.account_connected_badge),
                            style = MaterialTheme.typography.labelLargeEmphasized
                        )
                    }
                }
            }

            if (savedAccounts.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.account_saved_accounts),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                val itemColors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest)
                savedAccounts.forEachIndexed { index, account ->
                    val isCurrent = account.id == activeAccountId || (activeAccountId == null && account.isActive)
                    val accountName = account.accountInfo?.name?.takeIf { it.isNotBlank() } ?: account.alias
                    val accountSub = account.accountInfo?.channelHandle?.takeIf { it.isNotBlank() }
                        ?: account.accountInfo?.email?.takeIf { it.isNotBlank() }
                    SegmentedListItem(
                        selected = isCurrent,
                        onClick = {
                            if (!isCurrent) {
                                onSwitchAccount(account.id)
                                onDismiss()
                            }
                        },
                        shapes = ListItemDefaults.segmentedShapes(index = index, count = savedAccounts.size + 1),
                        colors = itemColors,
                        leadingContent = {
                            AccountAvatar(
                                avatarUrl = account.accountInfo?.avatarUrl,
                                name = accountName,
                                size = 48.dp,
                                shape = CircleShape
                            )
                        },
                        supportingContent = accountSub?.let { sub ->
                            { Text(text = sub, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        },
                        trailingContent = {
                            if (isCurrent) {
                                Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = stringResource(R.string.account_active))
                            } else if (onRemoveAccount != null) {
                                IconButton(onClick = { onRemoveAccount(account.id) }, shapes = IconButtonDefaults.shapes()) {
                                    Icon(imageVector = Icons.Rounded.Close, contentDescription = stringResource(R.string.common_delete))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = accountName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                SegmentedListItem(
                    onClick = {
                        onDismiss()
                        onAddAccount()
                    },
                    shapes = ListItemDefaults.segmentedShapes(index = savedAccounts.size, count = savedAccounts.size + 1),
                    colors = itemColors,
                    leadingContent = {
                        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(imageVector = Icons.Rounded.PersonAdd, contentDescription = null)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.account_add_another))
                }
            }

            val signOutContainer by animateColorAsState(
                targetValue = if (confirmSignOut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.errorContainer,
                animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                label = "signOutContainer"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (confirmSignOut) {
                            onDismiss()
                            onSignOut()
                        } else {
                            confirmSignOut = true
                        }
                    },
                    shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = signOutContainer,
                        contentColor = if (confirmSignOut) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier.weight(1f).heightIn(min = ButtonDefaults.MediumContainerHeight)
                ) {
                    Icon(imageVector = Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(if (confirmSignOut) R.string.account_sign_out_confirm else R.string.home_sign_out))
                }
                if (confirmSignOut) {
                    FilledTonalIconButton(
                        onClick = { confirmSignOut = false },
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(imageVector = Icons.Rounded.Close, contentDescription = stringResource(R.string.common_cancel))
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountAvatar(
    avatarUrl: String?,
    name: String,
    size: Dp,
    shape: Shape
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name.trim().take(1).uppercase().ifEmpty { "U" },
            style = if (size > 56.dp) MaterialTheme.typography.headlineMediumEmphasized else MaterialTheme.typography.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.onPrimary
        )
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = rememberAvatarImageModel(avatarUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
