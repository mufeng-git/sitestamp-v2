package com.cscec.sitestamp.feature.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cscec.sitestamp.core.model.WatermarkStyle
import com.cscec.sitestamp.ui.theme.BrandColors
import com.cscec.sitestamp.ui.theme.SsSectionTitle
import com.cscec.sitestamp.ui.theme.SsSheetHandle
import kotlin.math.roundToInt

private val BG_COLORS = listOf(0xF4F5F7, 0xFFFFFF, 0x080B0F, 0x0A0E14, 0x1B2027, 0xC0C0C0)
private val PRIMARY_COLORS = listOf(0x00A0E9, 0x1B5BD0, 0xFFF000, 0xE50011, 0x0EA5A4)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatermarkSettingsSheet(
    style: WatermarkStyle,
    onStyleChange: (WatermarkStyle) -> Unit,
    onLogoPicked: (Uri) -> Unit,
    onClearLogo: () -> Unit,
    versionName: String = "",
    checkingUpdate: Boolean = false,
    updateVersion: String? = null,
    onCheckUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onLogoPicked(uri)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BrandColors.SurfaceElevated,
        dragHandle = null
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp, end = 20.dp, top = 18.dp, bottom = 28.dp
            )
        ) {
            item {
                SsSheetHandle(Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(10.dp))
                Text(
                    "水印设置",
                    color = BrandColors.TextPrimary,
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(Modifier.height(14.dp))
            }

            item {
                SsSectionTitle("样式")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    STYLE_ITEMS.forEach { (id, name) ->
                        StyleCard(
                            id = id,
                            name = name,
                            selected = style.styleId == id,
                            onClick = {
                                // 切样式时底色 / 透明度 / 文字颜色一起回到该样式的安全默认，避免「浅底 + 白字」这类错搭
                                onStyleChange(
                                    style.copy(
                                        styleId = id,
                                        bgColor = WatermarkStyle.defaultBgFor(id),
                                        bgAlpha = WatermarkStyle.defaultAlphaFor(id),
                                        textColor = 0
                                    )
                                )
                            }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            item {
                SsSectionTitle("水印大小")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Slider(
                        value = style.watermarkScale,
                        onValueChange = { onStyleChange(style.copy(watermarkScale = it)) },
                        valueRange = 0.6f..1.4f,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${(style.watermarkScale * 100).roundToInt()}%",
                        color = BrandColors.TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.width(44.dp),
                        textAlign = TextAlign.End
                    )
                }
                Spacer(Modifier.height(14.dp))
            }

            item {
                SsSectionTitle("底色")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    BG_COLORS.forEach { rgb ->
                        ColorDot(
                            color = Color(0xFF000000 or rgb.toLong()),
                            selected = style.bgColor == rgb,
                            onClick = { onStyleChange(style.copy(bgColor = rgb)) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("透明度", color = BrandColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.width(52.dp))
                    Slider(
                        value = style.bgAlpha / 255f,
                        onValueChange = { onStyleChange(style.copy(bgAlpha = (it * 255).roundToInt())) },
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${(style.bgAlpha * 100f / 255f).roundToInt()}%",
                        color = BrandColors.TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.width(44.dp),
                        textAlign = TextAlign.End
                    )
                }
                Spacer(Modifier.height(14.dp))
            }

            item {
                SsSectionTitle("主色（标题条 / 落款）")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PRIMARY_COLORS.forEach { rgb ->
                        ColorDot(
                            color = Color(0xFF000000 or rgb.toLong()),
                            selected = style.primaryColor == rgb,
                            onClick = { onStyleChange(style.copy(primaryColor = rgb)) }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            item {
                SsSectionTitle("显示内容")
                ToggleRow("项目名称", style.showProject) { onStyleChange(style.copy(showProject = it)) }
                ToggleRow("拍摄时间", style.showTime) { onStyleChange(style.copy(showTime = it)) }
                ToggleRow("天气", style.showWeather) { onStyleChange(style.copy(showWeather = it)) }
                ToggleRow("地址", style.showAddress) { onStyleChange(style.copy(showAddress = it)) }
                ToggleRow("经纬度", style.showCoords) { onStyleChange(style.copy(showCoords = it)) }
                Spacer(Modifier.height(14.dp))
            }

            item {
                SsSectionTitle("Logo")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (style.logoPath.isBlank()) "预设：中建 logo（可导入自定义图片）" else "当前：自定义图片",
                        color = BrandColors.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { pickImage.launch("image/*") }) { Text("选择图片") }
                    if (style.logoPath.isNotBlank()) {
                            TextButton(onClick = onClearLogo) { Text("恢复预设") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("大小", color = BrandColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.width(52.dp))
                    Slider(
                        value = style.logoScale,
                        onValueChange = { onStyleChange(style.copy(logoScale = it)) },
                        valueRange = 0.5f..1.5f,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${(style.logoScale * 100).roundToInt()}%",
                        color = BrandColors.TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.width(44.dp),
                        textAlign = TextAlign.End
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("位置", color = BrandColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.width(52.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "左", 1 to "中", 2 to "右").forEach { (anchor, label) ->
                            TextChip(label, style.logoAnchor == anchor) {
                                onStyleChange(style.copy(logoAnchor = anchor))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            item {
                SsSectionTitle("应用更新")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "当前版本 $versionName",
                        color = BrandColors.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (updateVersion != null) {
                        TextButton(onClick = onInstallUpdate) { Text("更新到 v$updateVersion") }
                    } else {
                        TextButton(onClick = onCheckUpdate, enabled = !checkingUpdate) {
                            Text(if (checkingUpdate) "检查中…" else "检查更新")
                        }
                    }
                }
            }
        }
    }
}

private val STYLE_ITEMS = listOf(
    WatermarkStyle.STYLE_BLOCK to "三段式",
    WatermarkStyle.STYLE_CARD to "极简时间",
    WatermarkStyle.STYLE_WHITE to "白卡"
)

@Composable
private fun StyleCard(id: Int, name: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) BrandColors.Primary.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f))
            .border(
                1.dp,
                if (selected) BrandColors.Primary else Color.White.copy(alpha = 0.07f),
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Box(
            Modifier
                .width(64.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(
                    when (id) {
                        WatermarkStyle.STYLE_BLOCK -> Color(0xFFF4F5F7)
                        WatermarkStyle.STYLE_CARD -> Color(0xFF12161D)
                        else -> Color(0xFFFBFCFD)
                    }
                )
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .background(BrandColors.Primary)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            name,
            color = if (selected) Color.White else BrandColors.TextPrimary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun ColorDot(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                2.dp,
                if (selected) BrandColors.Primary else Color.White.copy(alpha = 0.18f),
                CircleShape
            )
            .clickable(onClick = onClick)
    )
}

@Composable
private fun TextChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) Color.White else BrandColors.TextPrimary,
        fontSize = 12.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) BrandColors.Primary else Color.White.copy(alpha = 0.06f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = BrandColors.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
