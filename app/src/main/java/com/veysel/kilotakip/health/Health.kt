package com.veysel.kilotakip.health

import android.content.Context
import android.content.Intent
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant

/** Health Connect: yalnızca adım okuma. Bağlantı yoksa uygulamanın geri kalanı çalışmaya devam eder. */
object Health {
    val STEPS: String = HealthPermission.getReadPermission(StepsRecord::class)
    const val BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
    val PERMISSIONS: Set<String> = setOf(STEPS, BACKGROUND)

    fun sdkStatus(context: Context): Int = HealthConnectClient.getSdkStatus(context)

    fun available(context: Context): Boolean = sdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    private fun client(context: Context) = HealthConnectClient.getOrCreate(context)

    suspend fun granted(context: Context): Set<String> =
        if (!available(context)) emptySet()
        else try {
            client(context).permissionController.getGrantedPermissions()
        } catch (e: Exception) {
            emptySet()
        }

    suspend fun hasSteps(context: Context): Boolean = STEPS in granted(context)

    /** Toplulaştırılmış adım (Health Connect kaynakların çakışmasını kendisi çözer). Hata olursa null. */
    suspend fun steps(context: Context, start: Instant, end: Instant): Long? = try {
        val result = client(context).aggregate(
            AggregateRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(start, end),
            ),
        )
        result[StepsRecord.COUNT_TOTAL] ?: 0L
    } catch (e: Exception) {
        null
    }

    fun settingsIntent(): Intent = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
}
