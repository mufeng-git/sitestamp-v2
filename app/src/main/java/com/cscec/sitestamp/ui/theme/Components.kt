package com.cscec.sitestamp.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 圆形玻璃图标按钮：顶栏 / 相机操作统一使用。 */
@Composable
fun SsIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(BrandColors.Glass)
            .border(1.dp, BrandColors.Hairline, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** 胶囊 chip：字段快捷值 / 模板切换 / 状态标签统一使用。 */
@Composable
fun SsPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    emphasis: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs),
    content: @Composable RowScope.() -> Unit
) {
    val bg = when {
        selected -> BrandColors.Primary
        emphasis -> Color.White.copy(alpha = 0.20f)
        else -> Color.White.copy(alpha = 0.06f)
    }
    val border = if (selected) Color.Transparent else Color.White.copy(alpha = 0.07f)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** 面板小节标题。 */
@Composable
fun SsSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
        color = Color.White.copy(alpha = 0.48f)
    )
}

/** 底部抽屉的拖拽把手。 */
@Composable
fun SsSheetHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(38.dp)
            .height(Spacing.xxs)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.22f))
    )
}
