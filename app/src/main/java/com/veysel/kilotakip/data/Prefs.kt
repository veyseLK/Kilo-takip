package com.veysel.kilotakip.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore(name = "ayarlar")

/** Arayüz tercihleri (DataStore). Kaynak veriler Room'da. */
object Prefs {
    private val HIDE_WIDGET_WEIGHT = booleanPreferencesKey("widget_kilo_gizle")

    fun hideWidgetWeightFlow(context: Context): Flow<Boolean> =
        context.store.data.map { it[HIDE_WIDGET_WEIGHT] ?: false }

    suspend fun hideWidgetWeight(context: Context): Boolean = hideWidgetWeightFlow(context).first()

    suspend fun setHideWidgetWeight(context: Context, value: Boolean) {
        context.store.edit { it[HIDE_WIDGET_WEIGHT] = value }
    }
}
