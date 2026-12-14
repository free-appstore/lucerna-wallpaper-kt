package com.lucerna.db

import com.lucerna.core.model.Appearance
import com.lucerna.core.model.ColorFill
import com.lucerna.core.model.ColorKind
import com.lucerna.core.model.CustomLanguage
import com.lucerna.core.model.Language
import com.lucerna.core.model.LibraryData
import com.lucerna.core.model.Rgb
import com.lucerna.core.model.Settings
import com.lucerna.core.model.TrayIconStyle
import com.lucerna.core.model.WallpaperItem
import com.lucerna.core.model.WallpaperType
import com.lucerna.core.paths.AppPaths
import kotlinx.serialization.json.Json
import java.nio.file.Files
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/** 数据库持久化：设置、色彩、图库元数据，以及旧版 JSON 的首次迁移。 */
class LucernaDbTest : FunSpec({
    fun tempPaths(): AppPaths =
        AppPaths.at(Files.createTempDirectory("lucerna-db").toFile()).also { it.ensure() }

    fun item(id: String = "a", addedAt: Long = 1) = WallpaperItem(
        id = id,
        name = "$id.png",
        type = WallpaperType.IMAGE,
        path = "/tmp/$id.png",
        addedAt = addedAt,
        width = 1920,
        height = 1080,
    )

    test("设置与色彩写入数据库并读回") {
        val db = LucernaDb.inMemory()
        try {
            val solid = ColorFill(kind = ColorKind.SOLID, colors = listOf(Rgb(0.2f, 0.4f, 0.8f)))
            val steps = ColorFill(kind = ColorKind.STEPS, steps = 7)
            val settings = Settings(
                volume = 0.35f,
                audioEnabled = true,
                videoSpeed = 2f,
                launchAtLogin = true,
                colorFill = steps,
                savedColors = listOf(solid, steps),
                trayIconStyle = TrayIconStyle.MONO,
                appearance = Appearance.LIGHT,
            )

            db.settingsStore.save(settings)
            val loaded = db.settingsStore.load()

            (loaded.volume) shouldBe (0.35f)
            (loaded.audioEnabled).shouldBe(true)
            (loaded.videoSpeed) shouldBe (2f)
            (loaded.launchAtLogin).shouldBe(true)
            (loaded.colorFill.kind) shouldBe (ColorKind.STEPS)
            (loaded.colorFill.steps) shouldBe (7)
            (loaded.savedColors) shouldBe (listOf(solid, steps))
            (loaded.trayIconStyle) shouldBe (TrayIconStyle.MONO)
            (loaded.appearance) shouldBe (Appearance.LIGHT)
        } finally {
            db.close()
        }
    }

    test("图库增删") {
        val db = LucernaDb.inMemory()
        try {
            db.libraryStore.add(listOf(item("a")))
            (db.libraryStore.load().items.size) shouldBe (1)

            db.libraryStore.add(listOf(item("b", addedAt = 2)))
            (db.libraryStore.load().items.map { it.id }) shouldBe (listOf("b", "a"))

            db.libraryStore.remove("a")
            (db.libraryStore.load().items.map { it.id }) shouldBe (listOf("b"))
        } finally {
            db.close()
        }
    }

    test("视频缩略图帧时间会持久化") {
        val db = LucernaDb.inMemory()
        try {
            val video = WallpaperItem(
                id = "v",
                name = "v.mp4",
                type = WallpaperType.VIDEO,
                path = "/tmp/v.mp4",
                thumbnail = "/tmp/v.png",
                thumbnailFrameMs = 3_000L,
            )
            db.libraryStore.add(listOf(video))
            val loaded = db.libraryStore.load().items.single()
            (loaded.thumbnail) shouldBe ("/tmp/v.png")
            (loaded.thumbnailFrameMs) shouldBe (3_000L)
        } finally {
            db.close()
        }
    }

    test("色彩列表不变时重复保存不会丢数据") {
        val db = LucernaDb.inMemory()
        try {
            val solid = ColorFill(kind = ColorKind.SOLID, colors = listOf(Rgb(0.2f, 0.4f, 0.8f)))
            val steps = ColorFill(kind = ColorKind.STEPS, steps = 7)
            val settings = Settings(volume = 0.35f, savedColors = listOf(solid, steps))

            db.settingsStore.save(settings)
            // 只改音量：色彩表没变，保存时走「跳过重写色彩表」的快捷路径
            db.settingsStore.save(settings.copy(volume = 0.7f))

            val loaded = db.settingsStore.load()
            (loaded.volume) shouldBe (0.7f)
            (loaded.savedColors) shouldBe (listOf(solid, steps))
        } finally {
            db.close()
        }
    }

    test("重新打开数据库后数据仍在") {
        val paths = tempPaths()
        LucernaDb.open(paths).use { db ->
            db.settingsStore.save(Settings(volume = 0.5f))
            db.libraryStore.add(listOf(item()))
        }

        LucernaDb.open(paths).use { db ->
            (db.settingsStore.load().volume) shouldBe (0.5f)
            (db.libraryStore.load().items.size) shouldBe (1)
        }
    }

    test("自定义语言与当前激活语言会持久化") {
        val paths = tempPaths()
        val custom = CustomLanguage(
            id = "custom-1",
            name = "测试语言",
            base = Language.EN,
            translations = mapOf("TAB_MINE" to "Home"),
        )
        LucernaDb.open(paths).use { db ->
            db.settingsStore.save(
                Settings(
                    language = Language.EN,
                    activeLanguageId = custom.id,
                    customLanguages = listOf(custom),
                ),
            )
        }

        LucernaDb.open(paths).use { db ->
            val loaded = db.settingsStore.load()
            (loaded.language) shouldBe (Language.EN)
            (loaded.activeLanguageId) shouldBe (custom.id)
            (loaded.customLanguages) shouldBe (listOf(custom))
            (loaded.activeCustomLanguage()?.translations?.get("TAB_MINE")) shouldBe ("Home")
        }
    }

    test("首次打开会导入旧版JSON") {
        val paths = tempPaths()
        val fill = ColorFill(kind = ColorKind.STEPS, steps = 9)
        val legacySettings = Settings(volume = 0.2f, colorFill = fill, savedColors = listOf(fill))
        val json = Json { encodeDefaults = true }
        Files.writeString(paths.settingsFile, json.encodeToString(Settings.serializer(), legacySettings))
        Files.writeString(
            paths.libraryFile,
            json.encodeToString(LibraryData.serializer(), LibraryData(listOf(item()))),
        )

        LucernaDb.open(paths).use { db ->
            val settings = db.settingsStore.load()
            (settings.volume) shouldBe (0.2f)
            (settings.colorFill) shouldBe (fill)
            (settings.savedColors) shouldBe (listOf(fill))
            (db.libraryStore.load().items.size) shouldBe (1)
        }
    }
})
