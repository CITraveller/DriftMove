package com.driftmove.mobile

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class SavedPlace(val label: String, val place: GeoPlace)

@Singleton
class PlaceStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("places", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val placesType = object : TypeToken<List<GeoPlace>>() {}.type
    private val savedType = object : TypeToken<List<SavedPlace>>() {}.type
    fun recent(): List<GeoPlace> = runCatching {
        gson.fromJson<List<GeoPlace>>(prefs.getString("recent", "[]"), placesType)
    }.getOrDefault(emptyList())
    fun saved(): List<SavedPlace> = runCatching {
        gson.fromJson<List<SavedPlace>>(prefs.getString("saved", "[]"), savedType)
    }.getOrDefault(emptyList())
    fun remember(place: GeoPlace) {
        val rows = (listOf(place) + recent().filter { it.point() != place.point() }).take(8)
        prefs.edit().putString("recent", gson.toJson(rows)).apply()
    }
    fun save(label: String, place: GeoPlace) {
        val rows = saved().filterNot { it.label.equals(label, true) } + SavedPlace(label, place)
        prefs.edit().putString("saved", gson.toJson(rows)).apply()
    }
    fun remove(label: String) {
        prefs.edit().putString("saved", gson.toJson(saved().filterNot { it.label == label })).apply()
    }
}
