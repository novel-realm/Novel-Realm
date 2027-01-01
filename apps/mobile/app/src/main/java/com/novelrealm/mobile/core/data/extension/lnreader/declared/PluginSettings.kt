package com.novelrealm.mobile.core.data.extension.lnreader.declared

import com.novelrealm.mobile.core.data.extension.lnreader.host.PluginStorage
import com.novelrealm.mobile.core.data.source.setting.SourceSetting
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** The settings a program declares, each stored under its own key where the program reads it, as in LNReader. */
internal class PluginSettings(private val declared: Map<String, DeclaredInput>, private val storage: PluginStorage) {

    fun all(): List<SourceSetting> = declared.map { (key, input) -> settingOf(key, input) }

    fun keep(setting: SourceSetting) {
        storage.put(setting.key, valueOf(setting))
        storage.save()
    }

    private fun settingOf(key: String, input: DeclaredInput): SourceSetting {
        val value = storage.value(key) ?: input.value
        val options = input.options.map { SourceSetting.Option(it.value, it.label) }

        return when (input.type) {
            "Switch" -> SourceSetting.Toggle(key, input.label, (value as? JsonPrimitive)?.booleanOrNull == true)
            "Select" -> SourceSetting.Choice(key, input.label, value.text(), options)
            "CheckboxGroup" -> SourceSetting.Choices(key, input.label, value.texts().toSet(), options)
            else -> SourceSetting.Text(key, input.label, value.text())
        }
    }
}

private fun valueOf(setting: SourceSetting): JsonElement = when (setting) {
    is SourceSetting.Toggle -> JsonPrimitive(setting.on)
    is SourceSetting.Text -> JsonPrimitive(setting.value)
    is SourceSetting.Choice -> JsonPrimitive(setting.value)
    is SourceSetting.Choices -> JsonArray(setting.values.map(::JsonPrimitive))
}
