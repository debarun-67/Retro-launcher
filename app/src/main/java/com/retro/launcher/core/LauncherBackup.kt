package com.retro.launcher.core

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest

/** Portable settings only. Permissions, health data, history, location and focus code stay on device. */
object LauncherBackup {
    private const val MAGIC = "GDRetro/2"
    private const val SETTINGS_LIMIT = 4 * 1024 * 1024
    private const val PHOTO_LIMIT = 16 * 1024 * 1024
    private val strings = setOf(
        "theme", "home_style", "icon_style", "home_design", "colors", "essentials", "renamed_apps",
        "icon_overrides", "extra_zones", "temp_unit", "home_widgets", "widget_note", "lib_logo_style",
        "lib_custom_folders", "lib_folder_names", "lib_app_folder_map", "lib_folder_order",
        "draw_shortcuts_map", "draw_custom_templates", "palette_1", "palette_2", "palette_3",
    ) + (1..4).map { "home_apps_p_$it" }
    private val integers = mapOf(
        "gesture_sensitivity" to 0..2,
        "home_style_strength" to 0..2, "tint" to 0..10, "contrast" to 0..10, "home_page_count" to 2..5,
        "w_def_bg" to 0..2, "w_def_border" to 0..2, "w_def_vis" to 0..2, "lib_cols" to 2..3,
    )
    private val flags = setOf(
        "notification_bar", "essentials_init", "pager_enabled", "pager_show_text", "pager_countdown",
        "show_phone_temp", "home_search", "drawer_search", "multi_page_home", "home_apps_bottom",
        "app_drawer_enabled", "lib_show_titles", "draw_pad_enabled", "draw_pad_hint", "draw_shortcuts_init",
        "motion_v2", "precise_gestures",
    )
    private val sets = setOf("hidden_apps", "lib_hidden_folders")
    val keys = strings + integers.keys + flags + sets
    data class Snapshot(val values: Map<String, Any>, val photo: ByteArray?)

    fun write(output: OutputStream, preferences: Map<String, *>, photo: ByteArray?) {
        val values = preferences.filterKeys { it in keys }
        require(values.isNotEmpty() && (photo != null) == (values["home_style"] == "photo"))
        val digest = MessageDigest.getInstance("SHA-256")
        val data = DataOutputStream(DigestOutputStream(output, digest))
        data.writeUTF(MAGIC)
        data.writeInt(values.size)
        var remaining = SETTINGS_LIMIT
        fun text(s: String) {
            val bytes = s.toByteArray()
            remaining -= bytes.size
            require(remaining >= 0)
            data.writeInt(bytes.size)
            data.write(bytes)
        }
        for ((key, value) in values) {
            data.writeUTF(key)
            when (key) {
                in strings -> text(value as String)
                in integers -> data.writeInt(value as Int)
                in flags -> data.writeBoolean(value as Boolean)
                in sets -> {
                    val items = value as Set<*>
                    require(items.size <= 10000)
                    data.writeInt(items.size)
                    for (item in items) text(item as String)
                }
            }
        }
        require((photo?.size ?: 0) <= PHOTO_LIMIT)
        data.writeInt(photo?.size ?: 0)
        if (photo != null) data.write(photo)
        data.flush()
        output.write(digest.digest())
        output.flush()
    }

    fun read(input: InputStream): Snapshot {
        val digest = MessageDigest.getInstance("SHA-256")
        val data = DataInputStream(DigestInputStream(input, digest))
        require(data.readUTF() == MAGIC)
        val values = mutableMapOf<String, Any>()
        var remaining = SETTINGS_LIMIT
        fun text(): String {
            val size = data.readInt()
            require(size in 0..remaining)
            remaining -= size
            return ByteArray(size).also { data.readFully(it) }.decodeToString(throwOnInvalidSequence = true)
        }
        val count = data.readInt()
        require(count in 1..keys.size)
        repeat(count) {
            val key = data.readUTF()
            require(key !in values)
            values[key] = when (key) {
                in strings -> text()
                in integers -> data.readInt().also { require(it in integers.getValue(key)) }
                in flags -> data.readBoolean()
                in sets -> {
                    val length = data.readInt()
                    require(length in 0..10000)
                    List(length) { text() }.toSet()
                }
                else -> error("Unknown setting")
            }
        }
        val size = data.readInt()
        require(size in 0..PHOTO_LIMIT && (size > 0) == (values["home_style"] == "photo"))
        val photo = if (size == 0) null else ByteArray(size).also { data.readFully(it) }
        val actual = digest.digest()
        val expected = ByteArray(32).also { data.readFully(it) }
        require(MessageDigest.isEqual(actual, expected) && data.read() == -1)
        return Snapshot(values, photo)
    }
}
