package eu.kanade.tachiyomi.data.sync.service

import android.content.Context
import android.text.TextUtils
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.sync.SyncNotifier
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import mihon.app.di.appGraph
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import java.io.IOException

/** A sync stopped halfway, as Android does when the app is left or the network goes. */
class SyncStoppedTest {

    @AfterEach
    fun tearDown() = unmockkAll()

    private val syncData = SyncData(deviceId = "this", backup = Backup())

    /** What the service does when asking Drive ends with [error]. */
    private fun driveSync(error: Exception): Backup? {
        mockkStatic("tachiyomi.core.common.i18n.LocalizeKt", "mihon.app.di.AppGraphUtilsKt")
        mockkStatic(TextUtils::class)
        every { TextUtils.isEmpty(any()) } returns false
        val context = mockk<Context>()
        every { context.applicationContext } returns context
        every { context.appGraph.syncPreferences } returns mockk()
        every { context.stringResource(MR.strings.app_name) } returns "AniTenshi"
        mockkConstructor(GoogleDriveService::class)
        coEvery { anyConstructed<GoogleDriveService>().refreshToken() } returns Unit
        every { anyConstructed<GoogleDriveService>().driveService } throws error
        return runBlocking { GoogleDriveSyncService(context, Json, mockk(), ProtoBuf).doSync(syncData) }
    }

    @Test
    fun `a sync with Drive that was stopped isn't one that failed`() {
        shouldThrow<CancellationException> { driveSync(CancellationException("Job was cancelled")) }
    }

    @Test
    fun `a sync that can't reach Drive has failed`() {
        driveSync(IOException("No connection")) shouldBe null
    }

    @Test
    fun `a sync with SyncYomi that was stopped shows no error`() {
        val notifier = mockk<SyncNotifier>(relaxed = true)
        val preferences = mockk<SyncPreferences> {
            every { clientHost() } throws CancellationException("Job was cancelled")
        }

        shouldThrow<CancellationException> {
            runBlocking { SyncYomiSyncService(mockk(), Json, preferences, notifier, ProtoBuf).doSync(syncData) }
        }

        verify(exactly = 0) { notifier.showSyncError(any()) }
    }

    @Test
    fun `this device's own copy is replaced only when what it brought is here`() {
        var pending = false
        val preferences = mockk<SyncPreferences> {
            every { uniqueDeviceID() } returns "this"
            every { syncMergePending() } returns mockk { every { get() } answers { pending } }
        }
        val service = object : SyncService(mockk(), Json, preferences) {
            override suspend fun doSync(syncData: SyncData): Backup? = error("Unused in this test")

            fun replaces(deviceId: String) = canReplace(deviceId)
        }

        service.replaces("this") shouldBe true
        service.replaces("another") shouldBe false

        // Sent what it had merged, then stopped before taking it
        pending = true
        service.replaces("this") shouldBe false

        pending = false
        service.replaces("this") shouldBe true
    }
}
