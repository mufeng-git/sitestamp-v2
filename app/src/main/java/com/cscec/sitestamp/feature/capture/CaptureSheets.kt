package com.cscec.sitestamp.feature.capture

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cscec.sitestamp.core.model.ContractFields
import com.cscec.sitestamp.core.model.PhotoRecord
import com.cscec.sitestamp.core.model.Project
import com.cscec.sitestamp.core.model.Template
import com.cscec.sitestamp.core.model.TemplateField
import com.cscec.sitestamp.ui.theme.BrandColors
import com.cscec.sitestamp.ui.theme.SsPill
import com.cscec.sitestamp.ui.theme.SsSectionTitle
import com.cscec.sitestamp.ui.theme.SsSheetHandle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectSheet(
    projects: List<Project>,
    current: Project?,
    onSelect: (Project) -> Unit,
    onDelete: (Project) -> Unit,
    onCreate: (String, String) -> Unit,
    onCopy: (Project, String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showCreate by remember { mutableStateOf(false) }
    var copyTarget by remember { mutableStateOf<Project?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BrandColors.SurfaceElevated,
        dragHandle = null
    ) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 18.dp)) {
            SsSheetHandle(Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "选择项目",
                    color = BrandColors.TextPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { showCreate = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("新建")
                }
            }
            if (projects.isEmpty()) {
                Text("还没有项目，先新建一个。", color = BrandColors.TextSecondary, fontSize = 13.sp)
            } else {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(projects, key = { it.id }) { p ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(p) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    p.name,
                                    color = BrandColors.TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (p.company.isNotBlank()) {
                                    Text(p.company, color = BrandColors.TextSecondary, fontSize = 12.sp)
                                }
                            }
                            if (p.id == current?.id) {
                                Text("使用中", color = BrandColors.Primary, fontSize = 12.sp)
                            }
                            IconButton(onClick = { copyTarget = p }) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "复制项目",
                                    tint = BrandColors.TextSecondary
                                )
                            }
                            IconButton(onClick = { onDelete(p) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "删除项目",
                                    tint = BrandColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (showCreate) {
        CreateProjectDialog(
            onCreate = { n, c ->
                onCreate(n, c)
                showCreate = false
            },
            onDismiss = { showCreate = false }
        )
    }
    copyTarget?.let { p ->
        RenameCopyDialog(
            title = "复制项目配置",
            initialName = p.name + " 副本",
            onConfirm = { name ->
                onCopy(p, name)
                copyTarget = null
            },
            onDismiss = { copyTarget = null }
        )
    }
}

@Composable
private fun CreateProjectDialog(onCreate: (String, String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var company by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建项目") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("项目名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = company,
                    onValueChange = { company = it },
                    label = { Text("单位名称（可留空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onCreate(name, company) },
                enabled = name.isNotBlank()
            ) { Text("创建") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateSheet(
    templates: List<Template>,
    current: Template?,
    onSelect: (Template) -> Unit,
    onDelete: (Template) -> Unit,
    onCreate: (String) -> Unit,
    onCopy: (Template, String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showCreate by remember { mutableStateOf(false) }
    var copyTarget by remember { mutableStateOf<Template?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BrandColors.SurfaceElevated,
        dragHandle = null
    ) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 18.dp)) {
            SsSheetHandle(Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "模板管理",
                    color = BrandColors.TextPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { showCreate = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("新建")
                }
            }
            if (templates.isEmpty()) {
                Text("当前项目还没有模板。", color = BrandColors.TextSecondary, fontSize = 13.sp)
            } else {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(templates, key = { it.id }) { tpl ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(tpl) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                tpl.name,
                                color = BrandColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            if (tpl.id == current?.id) {
                                Text("使用中", color = BrandColors.Primary, fontSize = 12.sp)
                            }
                            IconButton(onClick = { copyTarget = tpl }) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "复制模板",
                                    tint = BrandColors.TextSecondary
                                )
                            }
                            IconButton(onClick = { onDelete(tpl) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "删除模板",
                                    tint = BrandColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (showCreate) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("新建模板") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("模板名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreate(name)
                            showCreate = false
                        }
                    },
                    enabled = name.isNotBlank()
                ) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("取消") } }
        )
    }
    copyTarget?.let { tpl ->
        RenameCopyDialog(
            title = "复制模板",
            initialName = tpl.name + " 副本",
            onConfirm = { name ->
                onCopy(tpl, name)
                copyTarget = null
            },
            onDismiss = { copyTarget = null }
        )
    }
}

@Composable
private fun RenameCopyDialog(
    title: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("名称（可修改后保存）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim()) },
                enabled = name.isNotBlank()
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ValuePickerSheet(
    field: TemplateField,
    current: String,
    recent: List<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val presets = remember(field.contractKey) { ContractFields.optionsFor(field) }
    val allOptions = remember(presets, recent) { (recent + presets).distinct() }
    var custom by remember { mutableStateOf(if (current.isNotBlank() && current !in presets) current else "") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BrandColors.SurfaceElevated,
        dragHandle = null
    ) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 18.dp)) {
            SsSheetHandle(Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(10.dp))
            Text(
                field.label,
                color = BrandColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(12.dp))
            if (allOptions.isNotEmpty()) {
                SsSectionTitle("快捷选项")
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(allOptions) { v ->
                        SsPill(onClick = { onPick(v) }, selected = v == current) {
                            Text(
                                v,
                                color = if (v == current) Color.White else BrandColors.TextPrimary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
            OutlinedTextField(
                value = custom,
                onValueChange = { custom = it },
                label = { Text("自定义值") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { if (custom.isNotBlank()) onPick(custom.trim()) },
                enabled = custom.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("使用该值") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GallerySheet(records: List<PhotoRecord>, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BrandColors.SurfaceElevated,
        dragHandle = null
    ) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 18.dp)) {
            SsSheetHandle(Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(10.dp))
            Text(
                "照片记录（${records.size}）",
                color = BrandColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            if (records.isEmpty()) {
                Text("还没有拍摄记录。", color = BrandColors.TextSecondary, fontSize = 13.sp)
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(records, key = { it.id }) { r ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(
                                model = r.watermarkedUri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(formatTime(r.capturedAt), color = BrandColors.TextPrimary, fontSize = 13.sp)
                                Text(
                                    r.fieldSnapshot,
                                    color = BrandColors.TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatTime(millis: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
