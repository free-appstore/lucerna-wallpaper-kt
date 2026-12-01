package com.lucerna.core

/**
 * 应用名称与版本号。
 *
 * 版本号用于设置页顶部展示；安装包元数据里的 `packageVersion` 在
 * `lucerna-app/build.gradle.kts`，发版时两处一起改。
 */
object AppInfo {
    const val NAME = "Lucerna"

    const val VERSION = "1.0.0"

    /** 界面上显示的版本号，带 v 前缀。 */
    const val VERSION_LABEL = "v" + VERSION
}
