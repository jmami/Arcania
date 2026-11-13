package org.sinfonier.ui.library

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import org.sinfonier.R
import org.sinfonier.container
import org.sinfonier.data.Radio
import org.sinfonier.playback.RADIO_ID_PREFIX
import org.sinfonier.ui.components.CenteredLoading
import org.sinfonier.ui.components.MessageBox

/** Full screen version of the radio list, opened from Home. */
@Composable
fun RadioScreen(contentPadding: PaddingValues) {
    val nav = org.sinfonier.ui.common.LocalNavActions.current
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.statusBarsPadding().padding(start = 4.dp, end = 12.dp, top = 8.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
            Text(stringResource(R.string.tab_radio), style = MaterialTheme.typography.headlineMedium)
        }
        Box(Modifier.weight(1f)) { RadioTab(contentPadding.calculateBottomPadding()) }
    }
}

/** Horizontal strip of stations for the Home screen, ending with an "add" tile. */
@Composable
fun RadioStrip(onOpenAll: () -> Unit) {
    val app = LocalContext.current.container
    val radios by remember { app.radios.stations }.collectAsState(emptyList())
    val playerState by app.player.state.collectAsState()
    val label = stringResource(R.string.tab_radio)
    val playingId = playerState.current?.mediaId?.takeIf { it.startsWith(RADIO_ID_PREFIX) }?.removePrefix(RADIO_ID_PREFIX)
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(radios.size, key = { radios[it].station.id }) { i ->
            val radio = radios[i]
            Column(
                Modifier.width(104.dp).clip(MaterialTheme.shapes.medium)
                    .clickable { app.player.playRadio(radios.map { it.station }, i, label) },
            ) {
                StationLogo(radio.station.name, playing = radio.station.id == playingId, size = 104.dp)
                Text(
                    radio.station.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                )
            }
        }
        item(key = "add") {
            Column(Modifier.width(104.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onOpenAll)) {
                Box(
                    Modifier.size(104.dp).clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (radios.isEmpty()) Icons.Rounded.Add else Icons.Rounded.Radio, null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp),
                    )
                }
                Text(
                    stringResource(if (radios.isEmpty()) R.string.radio_add else R.string.see_all),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                )
            }
        }
    }
}

/** Internet radio stations: the server's plus the ones added on this device. */
@Composable
fun RadioTab(bottom: Dp) {
    val app = LocalContext.current.container
    val radios by remember { app.radios.stations }.collectAsState(null)
    val settings by app.settings.settings.collectAsState()
    val playerState by app.player.state.collectAsState()
    val radioLabel = stringResource(R.string.tab_radio)
    var editing by remember { mutableStateOf<Radio?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Radio?>(null) }

    // Refresh the server list whenever the tab is shown.
    LaunchedEffect(Unit) { app.radios.sync() }

    val list = radios ?: run { CenteredLoading(); return }
    val playingId = playerState.current?.mediaId?.takeIf { it.startsWith(RADIO_ID_PREFIX) }?.removePrefix(RADIO_ID_PREFIX)

    LazyColumn(contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(if (settings.isAdmin) R.string.radio_hint_admin else R.string.radio_hint_local),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                FilledTonalButton(onClick = { adding = true }, shape = MaterialTheme.shapes.medium) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.radio_add))
                }
            }
        }
        if (list.isEmpty()) {
            item { MessageBox(stringResource(R.string.radio_empty), Icons.Rounded.Radio, Modifier.padding(top = 48.dp)) }
        }
        itemsIndexed(list, key = { _, r -> r.station.id }) { i, radio ->
            RadioRow(
                radio = radio,
                playing = radio.station.id == playingId,
                canUpload = settings.isAdmin && radio.localOnly,
                onClick = { app.player.playRadio(list.map { it.station }, i, radioLabel) },
                onEdit = { editing = radio },
                onDelete = { deleting = radio },
                onUpload = { app.appScope.launch { app.radios.upload(radio.station.id) } },
            )
        }
    }

    if (adding || editing != null) {
        RadioDialog(
            initial = editing,
            admin = settings.isAdmin,
            onDismiss = { adding = false; editing = null },
            onSave = { name, url, home ->
                val target = editing
                adding = false; editing = null
                app.appScope.launch {
                    if (target == null) app.radios.add(name, url, home)
                    else app.radios.update(target.station.id, name, url, home)
                }
            },
        )
    }

    deleting?.let { radio ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.radio_delete_title)) },
            text = {
                Text(
                    stringResource(
                        if (radio.localOnly) R.string.radio_delete_local else R.string.radio_delete_server,
                        radio.station.name,
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    app.appScope.launch { app.radios.delete(radio.station.id) }
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun RadioRow(
    radio: Radio,
    playing: Boolean,
    canUpload: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onUpload: () -> Unit,
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary
    val station = radio.station
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StationLogo(station.name, playing)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                station.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (playing) primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (radio.localOnly || radio.pending) {
                    Icon(
                        if (radio.pending) Icons.Rounded.Sync else Icons.Rounded.PhoneAndroid, null,
                        Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(if (radio.pending) R.string.radio_pending else R.string.radio_on_device) + " · ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    station.streamUrl.toUri().host ?: station.streamUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, null) }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                if (!station.homePageUrl.isNullOrBlank()) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.radio_open_homepage)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                        onClick = {
                            menu = false
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, station.homePageUrl!!.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                    )
                }
                if (canUpload) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.radio_upload)) },
                        leadingIcon = { Icon(Icons.Rounded.CloudUpload, null) },
                        onClick = { menu = false; onUpload() },
                    )
                }
                if (radio.editable) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit)) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                        onClick = { menu = false; onEdit() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete)) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                        onClick = { menu = false; onDelete() },
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.radio_admin_only), style = MaterialTheme.typography.bodySmall) },
                        onClick = { menu = false },
                        enabled = false,
                    )
                }
            }
        }
    }
}

/** A coloured tile with the station's initial (stations have no artwork). */
@Composable
fun StationLogo(name: String, playing: Boolean, size: Dp = 52.dp) {
    val primary = MaterialTheme.colorScheme.primary
    // Stable hue per station so the list isn't a wall of identical tiles.
    val hue = ((name.lowercase().hashCode() and 0x7fffffff) % 360).toFloat()
    val base = Color.hsl(hue, 0.45f, 0.42f)
    Box(
        Modifier
            .size(size)
            .clip(MaterialTheme.shapes.medium)
            .background(Brush.linearGradient(listOf(lerp(base, primary, 0.35f), lerp(base, Color.Black, 0.35f)))),
        contentAlignment = Alignment.Center,
    ) {
        if (playing) {
            Icon(Icons.Rounded.GraphicEq, null, tint = Color.White, modifier = Modifier.size(size * 0.5f))
        } else {
            val initial = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
            if (initial != null) {
                Text(
                    initial.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.graphicsLayer { alpha = 0.95f },
                )
            } else {
                Icon(Icons.Rounded.Radio, null, tint = Color.White, modifier = Modifier.size(size * 0.5f))
            }
        }
    }
}

@Composable
private fun RadioDialog(
    initial: Radio?,
    admin: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, streamUrl: String, homePageUrl: String?) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.station?.name.orEmpty()) }
    var url by remember { mutableStateOf(initial?.station?.streamUrl.orEmpty()) }
    var home by remember { mutableStateOf(initial?.station?.homePageUrl.orEmpty()) }
    val urlValid = url.trim().let { it.startsWith("http://", true) || it.startsWith("https://", true) }
    val homeValid = home.isBlank() || home.trim().let { it.startsWith("http://", true) || it.startsWith("https://", true) }
    val canSave = name.isNotBlank() && urlValid && homeValid
    val local = initial?.localOnly ?: !admin

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Radio, null) },
        title = { Text(stringResource(if (initial == null) R.string.radio_add else R.string.radio_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    name, { name = it }, singleLine = true,
                    label = { Text(stringResource(R.string.radio_name)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    url, { url = it }, singleLine = true,
                    label = { Text(stringResource(R.string.radio_stream_url)) },
                    placeholder = { Text("https://…") },
                    isError = url.isNotBlank() && !urlValid,
                    supportingText = { Text(stringResource(R.string.radio_stream_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    home, { home = it }, singleLine = true,
                    label = { Text(stringResource(R.string.radio_homepage)) },
                    isError = !homeValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                )
                Text(
                    stringResource(if (local) R.string.radio_saved_local else R.string.radio_saved_server),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, url, home.ifBlank { null }) }, enabled = canSave) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
