package com.cscec.sitestamp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.cscec.sitestamp.ui.theme.BrandColors
import com.cscec.sitestamp.ui.theme.Spacing

/**
 * 2.0 重建骨架（Phase 0）。
 * 后续阶段用 Navigation 替换为真正的拍摄 / 设置 / 模板 / 相册页面。
 */
@Composable
fun AppShell() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandColors.Background)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "SiteStamp",
                style = MaterialTheme.typography.displaySmall,
                color = BrandColors.TextPrimary
            )
            Text(
                text = "现场水印相机 · 2.0 重建骨架",
                style = MaterialTheme.typography.bodyMedium,
                color = BrandColors.TextSecondary
            )
            Box(
                modifier = Modifier
                    .padding(top = Spacing.md)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(BrandColors.Surface)
                    .padding(Spacing.md)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        "设计系统已接入",
                        style = MaterialTheme.typography.titleMedium,
                        color = BrandColors.TextPrimary
                    )
                    Text(
                        "Compose · Material 3 · 版本目录 · Room · DataStore · CameraX",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandColors.TextSecondary
                    )
                }
            }
        }
    }
}
