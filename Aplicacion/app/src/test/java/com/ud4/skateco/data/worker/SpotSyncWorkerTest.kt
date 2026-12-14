package com.ud4.skateco.data.worker

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.ud4.skateco.data.local.SkateCODatabase
import com.ud4.skateco.data.local.dao.SpotDao
import com.ud4.skateco.data.local.entity.SpotEntity
import com.ud4.skateco.data.remote.SpotRemoteDataSource
import com.ud4.skateco.domain.model.SyncStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.util.UUID

class SpotSyncWorkerTest {

    private lateinit var database: SkateCODatabase
    private lateinit var spotDao: SpotDao
    private lateinit var remoteDataSource: SpotRemoteDataSource
    private lateinit var context: Context

    @BeforeEach
    fun setUp() {
        context = mockk(relaxed = true)
        every { context.applicationContext } returns context
        database = Room.inMemoryDatabaseBuilder(context, SkateCODatabase::class.java)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        spotDao = database.spotDao()
        remoteDataSource = mockk()
    }

    @AfterEach
    fun tearDown() {
        database.close()
    }

    @Test
    fun `doWork transitions PENDIENTE_SYNC to SINCRONIZADO and returns success`() = runTest {
        val spotId = UUID.randomUUID().toString()
        val pendingSpot = SpotEntity(
            id = spotId,
            name = "Spot Offline",
            description = "Creado sin cobertura",
            obstacleCode = "STAIRS",
            obstacleLabel = "Escaleras",
            groundState = "LISO",
            latitude = 40.42,
            longitude = -3.70,
            rating = 0f,
            validationCount = 0,
            syncStatus = SyncStatus.PENDIENTE_SYNC,
            updatedAtEpochMs = 1_000L
        )
        spotDao.upsert(pendingSpot)

        coEvery { remoteDataSource.uploadSpot(any()) } returns
            pendingSpot.copy(syncStatus = SyncStatus.SINCRONIZADO)

        val worker = buildWorker()
        val result = worker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        val saved = spotDao.getById(spotId)
        assertEquals(SyncStatus.SINCRONIZADO, saved?.syncStatus)
        coVerify(exactly = 1) { remoteDataSource.uploadSpot(match { it.id == spotId }) }
    }

    @Test
    fun `doWork marks ERROR_SYNC and returns retry when upload fails`() = runTest {
        val spotId = UUID.randomUUID().toString()
        val pendingSpot = SpotEntity(
            id = spotId,
            name = "Spot Error",
            description = "Fallo temporal",
            obstacleCode = "LEDGE",
            obstacleLabel = "Bordillo",
            groundState = "RUGOSO",
            latitude = 40.42,
            longitude = -3.70,
            rating = 0f,
            validationCount = 0,
            syncStatus = SyncStatus.PENDIENTE_SYNC,
            updatedAtEpochMs = 1_000L
        )
        spotDao.upsert(pendingSpot)

        coEvery { remoteDataSource.uploadSpot(any()) } throws IOException("Network timeout")

        val worker = buildWorker()
        val result = worker.doWork()

        assertEquals(ListenableWorker.Result.retry(), result)
        val saved = spotDao.getById(spotId)
        assertEquals(SyncStatus.ERROR_SYNC, saved?.syncStatus)
    }

    @Test
    fun `doWork rethrows CancellationException without swallowing it`() = runTest {
        val spotId = UUID.randomUUID().toString()
        spotDao.upsert(
            SpotEntity(
                id = spotId,
                name = "Spot Cancel",
                description = "Cancel test",
                obstacleCode = "GAP",
                obstacleLabel = "Gap",
                groundState = "LISO",
                latitude = 40.42,
                longitude = -3.70,
                rating = 0f,
                validationCount = 0,
                syncStatus = SyncStatus.PENDIENTE_SYNC,
                updatedAtEpochMs = 1_000L
            )
        )
        coEvery { remoteDataSource.uploadSpot(any()) } throws CancellationException("Cancelled")

        val worker = buildWorker()
        assertThrows(CancellationException::class.java) {
            kotlinx.coroutines.runBlocking {
                worker.doWork()
            }
        }
    }

    private fun buildWorker(): SpotSyncWorker {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters
            ): ListenableWorker {
                return SpotSyncWorker(
                    appContext = appContext,
                    workerParams = workerParameters,
                    spotDao = spotDao,
                    remoteDataSource = remoteDataSource
                )
            }
        }
        return TestListenableWorkerBuilder<SpotSyncWorker>(context)
            .setWorkerFactory(factory)
            .build()
    }
}
