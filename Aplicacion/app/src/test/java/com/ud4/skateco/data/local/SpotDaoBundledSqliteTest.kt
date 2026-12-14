package com.ud4.skateco.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.cash.turbine.test
import com.ud4.skateco.data.local.dao.SpotDao
import com.ud4.skateco.data.local.entity.SpotEntity
import com.ud4.skateco.domain.model.SyncStatus
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.UUID

class SpotDaoBundledSqliteTest {

    private lateinit var database: SkateCODatabase
    private lateinit var spotDao: SpotDao

    @BeforeEach
    fun setUp() {
        val context = mockk<Context>(relaxed = true)
        database = Room.inMemoryDatabaseBuilder(context, SkateCODatabase::class.java)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        spotDao = database.spotDao()
    }

    @AfterEach
    fun tearDown() {
        database.close()
    }

    @Test
    fun `mergeRemoteSpotsPreservingPending never overwrites PENDIENTE_SYNC or SINCRONIZANDO rows`() = runTest {
        val pendingId = UUID.randomUUID().toString()
        val syncingId = UUID.randomUUID().toString()
        val syncedId = UUID.randomUUID().toString()

        val localPending = createEntity(id = pendingId, name = "Local Pending", status = SyncStatus.PENDIENTE_SYNC)
        val localSyncing = createEntity(id = syncingId, name = "Local Syncing", status = SyncStatus.SINCRONIZANDO)
        val localSynced = createEntity(id = syncedId, name = "Old Remote", status = SyncStatus.SINCRONIZADO)

        spotDao.upsertAll(listOf(localPending, localSyncing, localSynced))

        val remoteUpdates = listOf(
            createEntity(id = pendingId, name = "Remote Overwrite Attempt 1", status = SyncStatus.SINCRONIZADO),
            createEntity(id = syncingId, name = "Remote Overwrite Attempt 2", status = SyncStatus.SINCRONIZADO),
            createEntity(id = syncedId, name = "Updated Remote", status = SyncStatus.SINCRONIZADO)
        )

        spotDao.mergeRemoteSpotsPreservingPending(remoteUpdates)

        val pendingAfter = spotDao.getById(pendingId)
        val syncingAfter = spotDao.getById(syncingId)
        val syncedAfter = spotDao.getById(syncedId)

        assertNotNull(pendingAfter)
        assertEquals("Local Pending", pendingAfter!!.name)
        assertEquals(SyncStatus.PENDIENTE_SYNC, pendingAfter.syncStatus)

        assertNotNull(syncingAfter)
        assertEquals("Local Syncing", syncingAfter!!.name)
        assertEquals(SyncStatus.SINCRONIZANDO, syncingAfter.syncStatus)

        assertNotNull(syncedAfter)
        assertEquals("Updated Remote", syncedAfter!!.name)
    }

    @Test
    fun `observeSpots filters reactively by obstacleCode and query`() = runTest {
        val ledge = createEntity(
            id = UUID.randomUUID().toString(),
            name = "Plaza de Colón",
            obstacleCode = "LEDGE",
            status = SyncStatus.SINCRONIZADO
        )
        val bowl = createEntity(
            id = UUID.randomUUID().toString(),
            name = "Madrid Río Bowl",
            obstacleCode = "BOWL",
            status = SyncStatus.SINCRONIZADO
        )
        spotDao.upsertAll(listOf(ledge, bowl))

        spotDao.observeSpots(query = "", obstacleCode = "LEDGE").test {
            val items = awaitItem()
            assertEquals(1, items.size)
            assertEquals("Plaza de Colón", items.first().name)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun createEntity(
        id: String,
        name: String,
        obstacleCode: String = "LEDGE",
        status: SyncStatus
    ) = SpotEntity(
        id = id,
        name = name,
        description = "Descripción de $name",
        obstacleCode = obstacleCode,
        obstacleLabel = obstacleCode,
        groundState = "LISO",
        latitude = 40.4168,
        longitude = -3.7038,
        rating = 4.5f,
        validationCount = 10,
        syncStatus = status,
        updatedAtEpochMs = 1_000L
    )
}
