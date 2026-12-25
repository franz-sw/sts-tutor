package de.franzsw.ststutor.core.usage.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.franzsw.ststutor.core.usage.domain.CategoryModelUsage
import de.franzsw.ststutor.core.usage.domain.SystemTimeProvider
import de.franzsw.ststutor.core.usage.domain.TimeProvider
import de.franzsw.ststutor.core.usage.domain.UsageCategory
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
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

    override fun observeUsage(): Flow<List<CategoryModelUsage>> = dataStore.data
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
                .toCategoryModelUsageList()
        }

    override suspend fun recordUsage(
        category: UsageCategory,
        modelName: String,
        metrics: UsageMetrics,
    ) {
        val sanitized = metrics.sanitized()
        if (modelName.isBlank() || sanitized.isZero) return
        dataStore.edit { prefs ->
            val updated = prefs.toUsageSnapshot().add(
                category = category,
                modelName = modelName,
                metrics = sanitized,
                now = timeProvider.now(),
                timeZone = timeZoneProvider(),
            )
            prefs[KEY_DAILY_DATE] = updated.dailyDate
            prefs[KEY_DAILY_BY_CATEGORY_MODEL] = UsageSnapshot.encodeMetricsMap(updated.dailyByKey)
            prefs[KEY_MONTH] = updated.monthKey
            prefs[KEY_MONTHLY_BY_CATEGORY_MODEL] = UsageSnapshot.encodeMetricsMap(updated.monthlyByKey)
            prefs[KEY_TOTAL_BY_CATEGORY_MODEL] = UsageSnapshot.encodeMetricsMap(updated.totalByKey)
            prefs.remove(KEY_LEGACY_DAILY_BY_MODEL)
            prefs.remove(KEY_LEGACY_MONTHLY_BY_MODEL)
            prefs.remove(KEY_LEGACY_TOTAL_BY_MODEL)
        }
    }

    private fun Preferences.toUsageSnapshot(): UsageSnapshot = UsageSnapshot(
        dailyDate = this[KEY_DAILY_DATE].orEmpty(),
        dailyByKey = UsageSnapshot.migrateLegacyMap(
            newRaw = this[KEY_DAILY_BY_CATEGORY_MODEL],
            legacyRaw = this[KEY_LEGACY_DAILY_BY_MODEL],
        ),
        monthKey = this[KEY_MONTH].orEmpty(),
        monthlyByKey = UsageSnapshot.migrateLegacyMap(
            newRaw = this[KEY_MONTHLY_BY_CATEGORY_MODEL],
            legacyRaw = this[KEY_LEGACY_MONTHLY_BY_MODEL],
        ),
        totalByKey = UsageSnapshot.migrateLegacyMap(
            newRaw = this[KEY_TOTAL_BY_CATEGORY_MODEL],
            legacyRaw = this[KEY_LEGACY_TOTAL_BY_MODEL],
        ),
    )

    private companion object {
        val KEY_DAILY_DATE = stringPreferencesKey("usage_daily_date")
        val KEY_MONTH = stringPreferencesKey("usage_month")
        val KEY_DAILY_BY_CATEGORY_MODEL = stringPreferencesKey("usage_daily_by_category_model")
        val KEY_MONTHLY_BY_CATEGORY_MODEL = stringPreferencesKey("usage_monthly_by_category_model")
        val KEY_TOTAL_BY_CATEGORY_MODEL = stringPreferencesKey("usage_total_by_category_model")
        val KEY_LEGACY_DAILY_BY_MODEL = stringPreferencesKey("usage_daily_by_model")
        val KEY_LEGACY_MONTHLY_BY_MODEL = stringPreferencesKey("usage_monthly_by_model")
        val KEY_LEGACY_TOTAL_BY_MODEL = stringPreferencesKey("usage_total_by_model")
    }
}
