package de.franzsw.ststutor.core.usage.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.franzsw.ststutor.core.usage.domain.ModelUsage
import de.franzsw.ststutor.core.usage.domain.SystemTimeProvider
import de.franzsw.ststutor.core.usage.domain.TimeProvider
import de.franzsw.ststutor.core.usage.domain.UsageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import java.io.IOException

private val Context.usageStatsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "usage_stats",
)

class AndroidUsageRepository(
    context: Context,
    private val timeProvider: TimeProvider = SystemTimeProvider,
    private val timeZoneProvider: () -> TimeZone = { TimeZoneContext.System.currentTimeZone() },
) : UsageRepository {

    private val dataStore = context.applicationContext.usageStatsDataStore

    override fun observeUsage(): Flow<List<ModelUsage>> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            prefs.toUsageSnapshot()
                .effectiveFor(now = timeProvider.now(), timeZone = timeZoneProvider())
                .toModelUsageList()
        }

    override suspend fun addUsage(modelName: String, seconds: Long) {
        if (modelName.isBlank() || seconds <= 0L) return
        dataStore.edit { prefs ->
            val updated = prefs.toUsageSnapshot().add(
                modelName = modelName,
                seconds = seconds,
                now = timeProvider.now(),
                timeZone = timeZoneProvider(),
            )
            prefs[KEY_DAILY_DATE] = updated.dailyDate
            prefs[KEY_DAILY_BY_MODEL] = UsageSnapshot.encodeMap(updated.dailyByModel)
            prefs[KEY_MONTH] = updated.monthKey
            prefs[KEY_MONTHLY_BY_MODEL] = UsageSnapshot.encodeMap(updated.monthlyByModel)
            prefs[KEY_TOTAL_BY_MODEL] = UsageSnapshot.encodeMap(updated.totalByModel)
        }
    }

    private fun Preferences.toUsageSnapshot(): UsageSnapshot = UsageSnapshot(
        dailyDate = this[KEY_DAILY_DATE].orEmpty(),
        dailyByModel = UsageSnapshot.decodeMap(this[KEY_DAILY_BY_MODEL]),
        monthKey = this[KEY_MONTH].orEmpty(),
        monthlyByModel = UsageSnapshot.decodeMap(this[KEY_MONTHLY_BY_MODEL]),
        totalByModel = UsageSnapshot.decodeMap(this[KEY_TOTAL_BY_MODEL]),
    )

    private companion object {
        val KEY_DAILY_DATE = stringPreferencesKey("usage_daily_date")
        val KEY_DAILY_BY_MODEL = stringPreferencesKey("usage_daily_by_model")
        val KEY_MONTH = stringPreferencesKey("usage_month")
        val KEY_MONTHLY_BY_MODEL = stringPreferencesKey("usage_monthly_by_model")
        val KEY_TOTAL_BY_MODEL = stringPreferencesKey("usage_total_by_model")
    }
}
