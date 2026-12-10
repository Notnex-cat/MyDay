package com.notnex.myday.ui.screens.mainactivity

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.notnex.myday.R


@Composable
internal fun MainTopBar(
    title: String,
    avatarUrl: String?,
    onMenuClick: () -> Unit,
    onAccountClick: () -> Unit,
    onTitleClick: () -> Unit,
    onTitleLongClick: () -> Unit
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        ), title = {
            Text(
                modifier = Modifier.combinedClickable(
                    onClick = onTitleClick,
                    onLongClick = onTitleLongClick
                ),
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
        }, navigationIcon = { // кнопка бокового меню
            IconButton(onClick = onMenuClick) {
                Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.menu))
            }
        }, actions = { // аккаунт: фото профиля или значок-заглушка
            IconButton(onClick = onAccountClick) {
                if (avatarUrl != null) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = stringResource(R.string.profile_picture),
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.AccountCircle,
                        contentDescription = stringResource(R.string.profile_picture),
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        })
}

