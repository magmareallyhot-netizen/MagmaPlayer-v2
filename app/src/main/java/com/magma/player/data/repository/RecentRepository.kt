package com.magma.player.data.repository

import com.magma.player.data.db.MagmaDatabase
import com.magma.player.data.db.RecentEntity
import com.magma.player.data.db.TrackEntity
import com.magma.player.data.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** "Recently played" history — stored locally, never synced anywhere. */
@Singleton
class RecentRepository @Inject constructor(
    private val db: MagmaDatabase,
) {
    private val dao get() = db.recentDao()

    val recent: Flow<List<Track>> = dao.observeTracks(50).map { rows ->
        rows.map { it.toDomain() }
    }

    suspend fun record(track: Track) {
        dao.insert(RecentEntity(trackUri = track.uri, playedAt = System.currentTimeMillis()))
        dao.trim(50)
    }

    suspend fun clear() = dao.clear()
}
