package com.music.bitchord.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Upgrade
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.halilibo.richtext.markdown.Markdown
import com.halilibo.richtext.ui.RichTextStyle
import com.halilibo.richtext.ui.material3.RichText
import com.music.bitchord.BuildConfig
import com.music.bitchord.R
import com.music.bitchord.data.AppUpdateChecker
import com.music.bitchord.data.AppUpdateChecker.UpdateInfo
import com.music.bitchord.data.ReleaseFeed
import com.music.bitchord.ui.components.AlertAction
import com.music.bitchord.ui.components.AlertScaffold
import com.music.bitchord.ui.components.IosSwitch
import dev.chrisbanes.haze.HazeState
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun releaseDate(time: Long): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(time))

@Composable
internal fun ObserveUpdates() {
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current.applicationContext
    LaunchedEffect(owner, context) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                ReleaseFeed.refresh(context)
                delay(ReleaseFeed.INTERVAL_MS)
            }
        }
    }
}

@Composable
internal fun UpdatesSettingsRow(onClick: () -> Unit) {
    val available by AppUpdateChecker.available.collectAsStateWithLifecycle()
    val feed by ReleaseFeed.state.collectAsStateWithLifecycle()
    SettingsRow(
        icon = Icons.Rounded.Upgrade,
        title = stringResource(R.string.akmusic_updates),
        subtitle = stringResource(R.string.updates_current, BuildConfig.VERSION_NAME),
        value = available?.let { "v${it.version}" } ?: feed.unread?.let { stringResource(R.string.whats_new) },
        onClick = onClick,
    )
}

@Composable
private fun Notes(entry: UpdateInfo) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        RichText(style = RichTextStyle.Default) {
            Markdown(entry.notes ?: stringResource(R.string.updates_no_notes))
        }
    }
}

@Composable
internal fun ReleaseNotesDialog(entry: UpdateInfo, haze: HazeState, onClose: () -> Unit) {
    val context = LocalContext.current
    AlertScaffold(haze, onClose) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text(
                stringResource(if (entry.isOta) R.string.updates_ota else R.string.whats_new) +
                    " · " + releaseDate(entry.publishedAt),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(entry.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 8.dp))
            Box(Modifier.heightIn(max = 270.dp).verticalScroll(rememberScrollState())) { Notes(entry) }
        }
        AlertAction(stringResource(R.string.updates_mark_read), emphasised = true, onClick = {
            onClose()
            ReleaseFeed.markRead(context, entry)
        })
        AlertAction(stringResource(R.string.later), emphasised = false, onClick = onClose)
    }
}

@Composable
internal fun UpdatesScreen(contentPadding: PaddingValues, onUpgrade: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feed by ReleaseFeed.state.collectAsStateWithLifecycle()
    val upgrade by AppUpdateChecker.available.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { Toast.makeText(context, url, Toast.LENGTH_LONG).show() }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            SettingsPageTitle(stringResource(R.string.akmusic_updates))
            SettingsGroup(topSpacing = 0.dp) {
                SettingsRow(
                    icon = Icons.Rounded.Upgrade,
                    title = stringResource(R.string.updates_current, BuildConfig.VERSION_NAME),
                    subtitle = when {
                        feed.loading -> stringResource(R.string.updates_checking)
                        feed.offline -> stringResource(R.string.updates_offline)
                        upgrade != null -> stringResource(R.string.update_available, upgrade?.version.orEmpty())
                        feed.entries.isEmpty() -> stringResource(R.string.updates_empty)
                        else -> stringResource(R.string.updates_latest)
                    },
                )
                HorizontalDivider(color = colors.onSurface.copy(alpha = .09f))
                SettingsRow(
                    title = stringResource(R.string.updates_wifi),
                    subtitle = stringResource(R.string.updates_wifi_note),
                    trailing = {
                        IosSwitch(checked = feed.autoDownload, onCheckedChange = {
                            ReleaseFeed.setAutoDownload(context, it)
                        })
                    },
                )
                TextButton(
                    enabled = !feed.loading,
                    onClick = { scope.launch { ReleaseFeed.refresh(context, force = true) } },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (feed.loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.updates_check))
                }
            }
            Text(
                stringResource(R.string.updates_history),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 14.dp),
            )
        }
        itemsIndexed(feed.entries, key = { _, item -> item.tag }) { index, entry ->
            val installed = entry.version == BuildConfig.VERSION_NAME
            val actionable = entry.tag == upgrade?.tag
            val unread = feed.isUnread(entry)
            val highlighted = installed || actionable || unread
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).drawBehind {
                val x = if (layoutDirection == LayoutDirection.Ltr) 7.dp.toPx() else size.width - 7.dp.toPx()
                val center = Offset(x, 13.dp.toPx())
                if (index != feed.entries.lastIndex) {
                    drawLine(colors.outlineVariant, center, Offset(x, size.height), 2.dp.toPx())
                }
                if (index > 0) drawLine(colors.outlineVariant, Offset(x, 0f), center, 2.dp.toPx())
                drawCircle(if (highlighted) colors.primary else colors.outline, 7.dp.toPx(), center)
            }) {
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f).padding(start = 14.dp, bottom = 24.dp)) {
                    Text(
                        buildString {
                            append(releaseDate(entry.publishedAt))
                            if (entry.isOta) append(" · ").append(context.getString(R.string.updates_ota))
                            if (installed) append(" · ").append(context.getString(R.string.updates_installed))
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (highlighted) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.surfaceVariant.copy(alpha = .55f),
                        contentColor = colors.onSurface,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text(
                                if (entry.isOta || entry.title.contains(entry.version)) entry.title
                                else "v${entry.version} · ${entry.title}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(10.dp))
                            Notes(entry)
                            if (actionable) {
                                Button(onClick = onUpgrade, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                                    Text(stringResource(R.string.updates_details))
                                }
                            }
                            if (unread) {
                                TextButton(onClick = { ReleaseFeed.markRead(context, entry) }) {
                                    Text(stringResource(R.string.updates_mark_read))
                                }
                            }
                            entry.apkUrl?.let { url ->
                                OutlinedButton(onClick = { open(url) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                    Text(stringResource(R.string.updates_download_apk))
                                }
                            }
                            TextButton(onClick = { open(entry.releaseUrl) }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.updates_github))
                            }
                        }
                    }
                }
            }
        }
        item {
            TextButton(onClick = { open(ReleaseFeed.WEBSITE) }, modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
                Text(stringResource(R.string.open_releases_page))
            }
        }
    }
}
