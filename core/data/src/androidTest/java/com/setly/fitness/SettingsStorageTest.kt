package com.setly.fitness

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.setly.fitness.data.settings.DataStoreSettingsRepository
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.AppTheme
import com.setly.fitness.domain.settings.UnitSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.UUID

class SettingsStorageTest {
    @Test fun preferencesSurviveStoreRecreationAndInvalidUpdateDoesNotReplaceData() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "settings-test-${UUID.randomUUID()}.preferences_pb")
        var job = SupervisorJob()
        try {
            var repository = DataStoreSettingsRepository(PreferenceDataStoreFactory.create(
                scope = CoroutineScope(Dispatchers.IO + job), produceFile = { file }))
            assertEquals(AppSettings(), repository.settings.first())
            val expected = AppSettings(AppTheme.DARK, UnitSystem.IMPERIAL, true, true, true, 1.25,
                copyWorkoutTime = true)
            repository.update { expected }
            assertEquals(expected, repository.settings.first())
            job.cancelAndJoin()
            job = SupervisorJob()
            repository = DataStoreSettingsRepository(PreferenceDataStoreFactory.create(
                scope = CoroutineScope(Dispatchers.IO + job), produceFile = { file }))
            assertEquals(expected, repository.settings.first())
            try {
                repository.update { it.copy(weightIncrementKg = Double.NaN) }
                fail("Invalid increment must be rejected")
            } catch (_: IllegalArgumentException) { }
            assertEquals(expected, repository.settings.first())
        } finally {
            job.cancelAndJoin()
            file.delete()
        }
    }
}
