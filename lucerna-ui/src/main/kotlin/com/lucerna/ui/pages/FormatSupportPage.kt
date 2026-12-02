package com.lucerna.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucerna.core.media.MediaFormats
import com.lucerna.ui.components.GlassCard
import com.lucerna.ui.i18n.LocalStrings
import com.lucerna.ui.state.LucernaState
import com.lucerna.ui.theme.LucernaColors

/**
 * 「格式支持」子页面：图片和视频分别支持哪些扩展名。
 *
 * 列表直接读 [MediaFormats]（导入时判定的也是这一份），
 * 所以不会出现「这里说支持、导入却提示不支持」。
 */
@Composable
internal fun FormatSupportPage(
    state: LucernaState,
) {
    val strings = LocalStrings.current
    Column(Modifier.fillMaxSize()) {
        SettingsSubpageHeader(
            title = strings.formatSupport,
            onBack = state::closeSubpage,
        )
        Spacer(Modifier.height(8.dp))
        // 两组的格式数量是固定的，用普通 LazyColumn 就够；换语言后文案变长也不会撑出面板
        LazyColumn(Modifier.fillMaxSize()) {
            item(key = "image") {
                FormatGroupCard(
                    title = strings.formatImageTitle,
                    extensions = MediaFormats.IMAGE_EXTENSIONS,
                )
            }
            item(key = "video") {
                Spacer(Modifier.height(8.dp))
                FormatGroupCard(
                    title = strings.formatVideoTitle,
                    extensions = MediaFormats.VIDEO_EXTENSIONS,
                )
            }
        }
    }
}

/** 一组格式：标题 + 数量，下面是把扩展名铺满一行的胶囊。 */
@Composable
private fun FormatGroupCard(
    title: String,
    extensions: Collection<String>,
) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = LucernaColors.TextPrimary,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = extensions.size.toString(),
                fontSize = 9.sp,
                color = LucernaColors.TextTertiary,
            )
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            extensions.forEach { extension ->
                FormatChip(extension)
            }
        }
    }
}

/** 单个扩展名：小圆角胶囊，统一大写显示（jpg → JPG）。 */
@Composable
private fun FormatChip(extension: String) {
    val shape = RoundedCornerShape(7.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(LucernaColors.SurfaceMuted)
            .border(1.dp, LucernaColors.Border, shape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = extension.uppercase(),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.4.sp,
            color = LucernaColors.TextSecondary,
        )
    }
}
