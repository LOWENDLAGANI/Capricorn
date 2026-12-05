package com.capricorn.chat.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("capricorn", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val raw = sp.getString("settings", null) ?: return AppSettings()
        return runCatching {
            val o = JSONObject(raw)
            val customs = mutableListOf<CustomPalette>()
            o.optJSONArray("customPalettes")?.let { arr: JSONArray ->
                for (i in 0 until arr.length()) {
                    val c = arr.getJSONObject(i)
                    customs += CustomPalette(
                        id = c.optString("id"),
                        name = c.optString("name"),
                        primary = c.optInt("primary"),
                        style = c.optString("style", "balanced"),
                    )
                }
            }
            AppSettings(
                theme = o.optString("theme", "system"),
                paletteId = o.optString("paletteId", "orion"),
                customPalettes = customs,
                appFont = o.optString("appFont", "spaceGrotesk"),
                fontScale = o.optDouble("fontScale", 1.0).toFloat(),
                dockStyle = o.optString("dockStyle", "pill"),
                disableAnimations = o.optBoolean("disableAnimations", false),
                selectedModel = o.optString("selectedModel", ""),
            )
        }.getOrDefault(AppSettings())
    }

    fun save(s: AppSettings) {
        val o = JSONObject()
            .put("theme", s.theme)
            .put("paletteId", s.paletteId)
            .put("appFont", s.appFont)
            .put("fontScale", s.fontScale.toDouble())
            .put("dockStyle", s.dockStyle)
            .put("disableAnimations", s.disableAnimations)
            .put("selectedModel", s.selectedModel)
        val arr = JSONArray()
        s.customPalettes.forEach { c ->
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("primary", c.primary)
                    .put("style", c.style),
            )
        }
        o.put("customPalettes", arr)
        sp.edit().putString("settings", o.toString()).apply()
    }
}
