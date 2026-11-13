package org.sinfonier.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.sinfonier.data.api.RadioStation
import org.sinfonier.data.api.SubsonicClient
import org.sinfonier.data.api.SubsonicException
import org.sinfonier.data.db.RadioEntity
import org.sinfonier.data.db.RadioEntity.Companion.CREATE
import org.sinfonier.data.db.RadioEntity.Companion.DELETE
import org.sinfonier.data.db.RadioEntity.Companion.LOCAL_PREFIX
import org.sinfonier.data.db.RadioEntity.Companion.SYNCED
import org.sinfonier.data.db.RadioEntity.Companion.UPDATE
import org.sinfonier.data.db.SinfonierDatabase
import org.sinfonier.data.db.toStation
import java.util.UUID

/** A station as the UI sees it. */
data class Radio(
    val station: RadioStation,
    /** Stored on this device only. */
    val localOnly: Boolean,
    /** Has changes that haven't reached the server yet. */
    val pending: Boolean,
    /** The user may edit / delete it (own local station, or admin on the server). */
    val editable: Boolean,
)

/**
 * Internet radio stations: the server's list mirrored in the local database,
 * plus stations added on the device.
 *
 * In Navidrome only administrators can create, edit or delete stations. For
 * admins every change is written to the server (queued while offline); for
 * everybody else new stations stay on this device, next to the server ones.
 */
class RadioRepository(
    private val db: SinfonierDatabase,
    private val api: SubsonicClient,
    private val settings: SettingsRepository,
    private val network: NetworkMonitor,
) {
    private val dao get() = db.radios()
    private val mutex = Mutex()

    val stations: Flow<List<Radio>> = combine(
        dao.visible(),
        settings.settings.map { it.isAdmin }.distinctUntilChanged(),
    ) { list, admin ->
        list.map { e ->
            Radio(
                station = e.toStation(),
                localOnly = e.localOnly,
                pending = e.pending != SYNCED,
                editable = e.isLocal || admin,
            )
        }
    }

    /** Pushes local changes, then mirrors the server list. Safe to call often. */
    suspend fun sync(): Result<Unit> = mutex.withLock {
        runCatching {
            runCatching { settings.setAdmin(api.isAdmin()) }
            push()
            pull()
        }
    }

    private suspend fun push() {
        val admin = settings.current.isAdmin
        for (e in dao.all()) {
            when (e.pending) {
                CREATE -> if (admin) {
                    val denied = runCatching { api.createRadioStation(e.name, e.streamUrl, e.homePageUrl) }
                        .exceptionOrNull()?.let { if ((it as? SubsonicException)?.code == 50) true else throw it } ?: false
                    if (denied) {
                        settings.setAdmin(false)
                        dao.upsert(e.copy(pending = SYNCED, localOnly = true))
                        continue
                    }
                    // The API doesn't return the new id: find it in the fresh list.
                    val known = dao.all().map { it.id }.toSet()
                    val created = api.radioStations().firstOrNull { it.id !in known && it.streamUrl == e.streamUrl }
                    dao.delete(e.id)
                    if (created != null) dao.upsert(created.toEntity())
                } else {
                    dao.upsert(e.copy(pending = SYNCED, localOnly = true))
                }
                UPDATE -> {
                    if (!e.isLocal) api.updateRadioStation(e.id, e.name, e.streamUrl, e.homePageUrl)
                    dao.upsert(e.copy(pending = SYNCED))
                }
                DELETE -> {
                    if (!e.isLocal) runCatching { api.deleteRadioStation(e.id) }.onFailure {
                        // Already gone on the server is fine; anything else is retried later.
                        if ((it as? SubsonicException)?.code != 70) throw it
                    }
                    dao.delete(e.id)
                }
            }
        }
    }

    private suspend fun pull() {
        val remote = api.radioStations()
        val local = dao.all().associateBy { it.id }
        // Rows with unsent edits keep the local version.
        dao.upsertAll(remote.filter { local[it.id]?.pending.let { p -> p == null || p == SYNCED } }.map { it.toEntity() })
        val remoteIds = remote.map { it.id }.toSet()
        local.values.filter { !it.isLocal && it.id !in remoteIds && it.pending == SYNCED }.forEach { dao.delete(it.id) }
    }

    private fun RadioStation.toEntity() = RadioEntity(id, name, streamUrl, homePageUrl?.takeIf { it.isNotBlank() })

    private suspend fun syncSoon() {
        if (network.online.value) sync()
    }

    /** Adds a station: on the server for admins, otherwise on this device. Returns true if it stays local. */
    suspend fun add(name: String, streamUrl: String, homePageUrl: String?): Boolean {
        val admin = settings.current.isAdmin
        dao.upsert(
            RadioEntity(
                id = LOCAL_PREFIX + UUID.randomUUID(),
                name = name.trim(), streamUrl = streamUrl.trim(), homePageUrl = homePageUrl?.trim()?.ifBlank { null },
                pending = if (admin) CREATE else SYNCED,
                localOnly = !admin,
            )
        )
        if (admin) syncSoon()
        return !admin
    }

    suspend fun update(id: String, name: String, streamUrl: String, homePageUrl: String?) {
        val e = dao.get(id) ?: return
        val pending = when {
            e.pending == CREATE -> CREATE
            e.isLocal -> SYNCED
            else -> UPDATE
        }
        dao.upsert(e.copy(name = name.trim(), streamUrl = streamUrl.trim(), homePageUrl = homePageUrl?.trim()?.ifBlank { null }, pending = pending))
        if (pending != SYNCED) syncSoon()
    }

    suspend fun delete(id: String) {
        val e = dao.get(id) ?: return
        if (e.isLocal) dao.delete(id)
        else { dao.upsert(e.copy(pending = DELETE)); syncSoon() }
    }

    /** Sends a device-only station to the server (admins only). */
    suspend fun upload(id: String) {
        val e = dao.get(id) ?: return
        if (!e.isLocal || !settings.current.isAdmin) return
        dao.upsert(e.copy(pending = CREATE, localOnly = false))
        syncSoon()
    }
}
