package com.lucerna.db

import com.lucerna.core.model.Appearance
import com.lucerna.core.model.ColorFill
import com.lucerna.core.model.CustomLanguage
import com.lucerna.core.model.Language
import com.lucerna.core.model.Settings
import com.lucerna.core.model.TrayIconStyle
import com.lucerna.core.model.WallpaperItem
import com.lucerna.core.model.WallpaperSource
import com.lucerna.core.model.WallpaperType
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** 数据库里存 ColorFill 用的 JSON：字段少、扩展时忽略未知字段即可。 */
internal val dbJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    isLenient = true
}

private val customLanguagesSerializer = ListSerializer(CustomLanguage.serializer())

internal fun ColorFill.toJson(): String = dbJson.encodeToString(ColorFill.serializer(), this)

internal fun String.toColorFillOrNull(): ColorFill? =
    runCatching { dbJson.decodeFromString(ColorFill.serializer(), this) }.getOrNull()

private fun List<CustomLanguage>.toJson(): String =
    dbJson.encodeToString(customLanguagesSerializer, this)

private fun String.toCustomLanguages(): List<CustomLanguage> =
    runCatching { dbJson.decodeFromString(customLanguagesSerializer, this) }.getOrDefault(emptyList())

internal fun Settings.toEntity(): SettingsEntity = SettingsEntity(
    version = version,
    currentWallpaperId = currentWallpaperId,
    currentSource = currentSource.name,
    colorFill = colorFill.toJson(),
    volume = volume,
    audioEnabled = audioEnabled,
    videoSpeed = videoSpeed,
    disabled = disabled,
    launchAtLogin = launchAtLogin,
    screensaverWallpaper = screensaverWallpaper,
    allSpacesShared = allSpacesShared,
    trayIconStyle = trayIconStyle.name,
    language = language.name,
    activeLanguageId = activeLanguageId,
    customLanguages = customLanguages.toJson(),
    appearance = appearance.name,
    importDir = importDir,
)

internal fun SettingsEntity.toModel(savedColors: List<ColorFill>): Settings = Settings(
    version = version,
    currentWallpaperId = currentWallpaperId,
    currentSource = enumValueOrDefault(currentSource, WallpaperSource.LIBRARY),
    colorFill = colorFill.toColorFillOrNull() ?: ColorFill.default(),
    savedColors = savedColors,
    volume = volume,
    audioEnabled = audioEnabled,
    videoSpeed = videoSpeed,
    disabled = disabled,
    launchAtLogin = launchAtLogin,
    screensaverWallpaper = screensaverWallpaper,
    allSpacesShared = allSpacesShared,
    trayIconStyle = enumValueOrDefault(trayIconStyle, TrayIconStyle.COLOR),
    language = enumValueOrDefault(language, Language.ZH),
    activeLanguageId = activeLanguageId,
    customLanguages = customLanguages.toCustomLanguages(),
    appearance = enumValueOrDefault(appearance, Appearance.DARK),
    importDir = importDir,
).normalized()

internal fun WallpaperItem.toEntity(): WallpaperEntity = WallpaperEntity(
    id = id,
    name = name,
    type = type.name,
    path = path,
    addedAt = addedAt,
    width = width,
    height = height,
    thumbnail = thumbnail,
    thumbnailFrameMs = thumbnailFrameMs,
    durationSeconds = durationSeconds,
)

internal fun WallpaperEntity.toModel(): WallpaperItem = WallpaperItem(
    id = id,
    name = name,
    type = enumValueOrDefault(type, WallpaperType.IMAGE),
    path = path,
    addedAt = addedAt,
    width = width,
    height = height,
    thumbnail = thumbnail,
    thumbnailFrameMs = thumbnailFrameMs,
    durationSeconds = durationSeconds,
)

private inline fun <reified T : Enum<T>> enumValueOrDefault(value: String, default: T): T =
    runCatching { enumValueOf<T>(value) }.getOrDefault(default)
