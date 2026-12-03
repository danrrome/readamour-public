package com.reimproved.readamour

import android.content.Context
import org.json.JSONObject

object UiText {
    val languages=listOf("en" to "English","ru" to "Русский","uk" to "Українська","de" to "Deutsch","es" to "Español","fr" to "Français","pt" to "Português","it" to "Italiano","zh" to "简体中文","ja" to "日本語","ko" to "한국어","ar" to "العربية","hi" to "हिन्दी","id" to "Bahasa Indonesia","tr" to "Türkçe","vi" to "Tiếng Việt","pl" to "Polski","nl" to "Nederlands","sv" to "Svenska","cs" to "Čeština","th" to "ไทย")
    private var catalog: JSONObject?=null
    @Synchronized fun get(context: Context, language: String, key: String): String {
        if(language=="ru") return key
        val data=catalog ?: context.assets.open("ui.json").bufferedReader().use { JSONObject(it.readText()) }.also { catalog=it }
        return data.optJSONObject(language)?.optString(key)?.takeIf { it.isNotBlank() }
            ?: data.optJSONObject("en")?.optString(key)?.takeIf { it.isNotBlank() } ?: key
    }
}
