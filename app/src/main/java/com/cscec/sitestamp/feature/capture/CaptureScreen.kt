package com.cscec.sitestamp.feature.capture

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.cscec.sitestamp.BuildConfig
import com.cscec.sitestamp.core.model.TemplateField
import com.cscec.sitestamp.core.update.UpdateInfo
import com.cscec.sitestamp.feature.settings.WatermarkSettingsSheet
import com.cscec.sitestamp.ui.theme.BrandColors
import com.cscec.sitestamp.ui.theme.SsIconButton
import com.cscec.sitestamp.ui.theme.SsPill
import kotlinx.coroutines.delay

@Composable
fun CaptureScreen(state: CaptureUiState, vm: CaptureViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current

    var hasCameraPermission by remember {
        mutableStateOf(hasPermission(context, Manifest.permission.CAMERA))
    }
    var hasLocationPermission by remember {
        mutableStateOf(
            hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
                hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasCameraPermission = hasPermission(context, Manifest.permission.CAMERA)
        hasLocationPermission = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
            hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (hasLocationPermission) vm.refreshLocation()
    }
    LaunchedEffect(Unit) {
        val need = buildList {
            if (!hasCameraPermission) add(Manifest.permission.CAMERA)
            if (!hasLocationPermission) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
        if (need.isNotEmpty()) permissionLauncher.launch(need.toTypedArray())
    }

    val cameraController = remember { CameraController(context) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var flashOn by remember { mutableStateOf(false) }
    var lensTick by remember { mutableIntStateOf(0) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(focusTick) {
        if (focusTick > 0) {
            delay(900)
            focusPoint = null
        }
    }
    LaunchedEffect(previewView, hasCameraPermission, lensTick) {
        val pv = previewView
        if (pv != null && hasCameraPermission) cameraController.bind(pv, lifecycleOwner)
    }
    DisposableEffect(Unit) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshLocation()
                val pv = previewView
                if (pv != null && hasCameraPermission) cameraController.bind(pv, lifecycleOwner)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            cameraController.unbind()
        }
    }

    var showProjectSheet by remember { mutableStateOf(false) }
    var showTemplateSheet by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var pickingField by remember { mutableStateOf<TemplateField?>(null) }

    var flashTick by remember { mutableIntStateOf(0) }
    val flashAlpha = remember { Animatable(0f) }
    LaunchedEffect(flashTick) {
        if (flashTick > 0) {
            flashAlpha.snapTo(0.85f)
            flashAlpha.animateTo(0f, tween(320))
        }
    }

    LaunchedEffect(state.bannerSeq) {
        if (state.banner != null) {
            delay(2600)
            vm.dismissBanner()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val portrait = maxWidth <= maxHeight
            Column(Modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                    val previewModifier = if (portrait) {
                        Modifier.fillMaxHeight().aspectRatio(3f / 4f)
                    } else {
                        Modifier.fillMaxHeight().aspectRatio(4f / 3f)
                    }
                    BoxWithConstraints(previewModifier.align(Alignment.Center)) {
                        val density = LocalDensity.current
                        val previewW = with(density) { maxWidth.toPx() }.toInt().coerceAtLeast(1)
                        val previewH = with(density) { maxHeight.toPx() }.toInt().coerceAtLeast(1)
                        val overlayW = previewW.coerceIn(240, 900)
                        val overlayH = (overlayW.toFloat() * previewH / previewW).toInt().coerceAtLeast(180)

                        if (hasCameraPermission) {
                            AndroidView(
                                factory = { ctx ->
                                    PreviewView(ctx).apply {
                                        scaleType = PreviewView.ScaleType.FILL_CENTER
                                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                        previewView = this
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            GridLines()
                        } else {
                            PermissionPlaceholder {
                                permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                            }
                        }

                        WatermarkOverlay(
                            width = overlayW,
                            height = overlayH,
                            state = state,
                            render = { w, h -> vm.renderOverlay(w, h) },
                            modifier = Modifier.fillMaxSize()
                        )

                        if (hasCameraPermission) {
                            // 点按取景区：手动对焦 + 测光
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .pointerInput(previewView, hasCameraPermission) {
                                        detectTapGestures { offset ->
                                            val pv = previewView ?: return@detectTapGestures
                                            cameraController.focus(pv, offset.x, offset.y)
                                            focusPoint = offset
                                            focusTick++
                                        }
                                    }
                            )
                            focusPoint?.let { p ->
                                val ringPx = with(LocalDensity.current) { 72.dp.toPx() }
                                Box(
                                    Modifier
                                        .offset {
                                            IntOffset(
                                                (p.x - ringPx / 2f).toInt(),
                                                (p.y - ringPx / 2f).toInt()
                                            )
                                        }
                                        .size(72.dp)
                                        .border(2.dp, BrandColors.Accent, CircleShape)
                                )
                            }
                        }

                        TopBar(
                            projectName = state.currentProject?.name ?: "未选择项目",
                            company = state.currentProject?.company.orEmpty(),
                            flashOn = flashOn,
                            onProjectClick = { showProjectSheet = true },
                            onToggleFlash = { flashOn = cameraController.toggleFlash() },
                            onSwitchLens = {
                                lensTick++
                                cameraController.switchLens(previewView, lifecycleOwner)
                            },
                            modifier = Modifier.align(Alignment.TopStart)
                        )
                    }
                }
                if (hasCameraPermission) {
                    BottomPanel(
                        state = state,
                        onOpenTemplates = { showTemplateSheet = true },
                        onPickField = { pickingField = it },
                        onShutter = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            flashTick++
                            val file = vm.createOriginalFile()
                            cameraController.takePhoto(
                                file = file,
                                onSaved = { vm.capture(file) },
                                onError = { msg -> vm.showBanner(msg, false) }
                            )
                        },
                        onThumbClick = {
                            openGallery(
                                context,
                                state.lastThumb ?: state.recentPhotos.firstOrNull()?.watermarkedUri
                            )
                        },
                        onSettings = { showSettings = true }
                    )
                }
            }
        }

        if (flashAlpha.value > 0f) {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flashAlpha.value)))
        }

        if (state.isSaving) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = BrandColors.Primary
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("正在生成水印…", color = Color.White, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        AnimatedVisibility(
            visible = state.banner != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp)
        ) {
            state.banner?.let { text ->
                Surface(shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.78f)) {
                    Text(
                        text,
                        color = if (state.bannerOk) Color.White else BrandColors.Danger,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }

    if (showProjectSheet) {
        ProjectSheet(
            projects = state.projects,
            current = state.currentProject,
            onSelect = { vm.selectProject(it); showProjectSheet = false },
            onDelete = { vm.deleteProject(it) },
            onCreate = { name, company -> vm.createProject(name, company) },
            onCopy = { p, name ->
                vm.copyProject(p, name)
                showProjectSheet = false
            },
            onDismiss = { showProjectSheet = false }
        )
    }
    if (showTemplateSheet) {
        TemplateSheet(
            templates = state.templates,
            current = state.currentTemplate,
            onSelect = { vm.selectTemplate(it); showTemplateSheet = false },
            onDelete = { vm.deleteTemplate(it) },
            onCreate = { name -> vm.addTemplate(name) },
            onCopy = { t, name ->
                vm.copyTemplate(t, name)
                showTemplateSheet = false
            },
            onDismiss = { showTemplateSheet = false }
        )
    }
    pickingField?.let { field ->
        ValuePickerSheet(
            field = field,
            current = state.fieldValues[field.fieldKey].orEmpty(),
            recent = state.recentValues[field.fieldKey].orEmpty(),
            onPick = { value ->
                vm.updateFieldValue(field, value)
                pickingField = null
            },
            onDismiss = { pickingField = null }
        )
    }
    if (showSettings) {
        WatermarkSettingsSheet(
            style = state.style,
            onStyleChange = vm::updateStyle,
            onLogoPicked = vm::importLogo,
            onClearLogo = vm::clearLogo,
            versionName = BuildConfig.VERSION_NAME,
            checkingUpdate = state.updateChecking,
            updateVersion = state.updateInfo?.versionName,
            onCheckUpdate = { vm.checkForUpdate(manual = true) },
            onInstallUpdate = { vm.installUpdate() },
            onDismiss = { showSettings = false }
        )
    }
    state.updateInfo?.let { info ->
        UpdateDialog(
            info = info,
            progress = state.updateProgress,
            onInstall = { vm.installUpdate() },
            onDismiss = { vm.dismissUpdate() }
        )
    }
}

private fun hasPermission(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/** 点「照片记录」进入系统图库：优先打开最新一张水印照片，没有记录则打开图库应用。 */
private fun openGallery(context: Context, uri: String?) {
    val pm = context.packageManager
    // 先解析系统图库应用（CATEGORY_APP_GALLERY），避免被文件管理器接走
    val galleryMain = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY)
    val galleryPkg = galleryMain.resolveActivity(pm)?.packageName
    if (!uri.isNullOrBlank() && galleryPkg != null) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(Uri.parse(uri), "image/*")
                    setPackage(galleryPkg)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            return
        } catch (_: Throwable) {
            // 图库打不开单张就退回图库首页
        }
    }
    try {
        context.startActivity(galleryMain.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return
    } catch (_: Throwable) {
        // 没有图库应用时，最后再尝试通用查看
    }
    if (!uri.isNullOrBlank()) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(Uri.parse(uri), "image/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (_: Throwable) {
            // 忽略
        }
    }
}

@Composable
private fun UpdateDialog(
    info: UpdateInfo,
    progress: Int?,
    onInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val sizeMb = if (info.sizeBytes > 0) {
        String.format(java.util.Locale.US, "%.1f MB", info.sizeBytes / 1024f / 1024f)
    } else {
        ""
    }
    AlertDialog(
        onDismissRequest = { if (progress == null) onDismiss() },
        title = { Text("发现新版本 v${info.versionName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (info.notes.isNotBlank()) {
                    Text(
                        info.notes,
                        color = BrandColors.TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (sizeMb.isNotEmpty()) {
                    Text("安装包 $sizeMb", color = BrandColors.TextSecondary, fontSize = 12.sp)
                }
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("下载中 $progress%", color = BrandColors.TextSecondary, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onInstall, enabled = progress == null) {
                Text(if (progress != null) "下载中…" else "立即更新")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = progress == null) { Text("稍后") }
        }
    )
}

// ---------------------------------------------------------------------- 顶栏

@Composable
private fun TopBar(
    projectName: String,
    company: String,
    flashOn: Boolean,
    onProjectClick: () -> Unit,
    onToggleFlash: () -> Unit,
    onSwitchLens: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = BrandColors.Glass,
            modifier = Modifier
                .border(1.dp, BrandColors.Hairline, RoundedCornerShape(50))
                .clickable(onClick = onProjectClick)
        ) {
            Row(
                Modifier.padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Place,
                    contentDescription = null,
                    tint = BrandColors.Primary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
                Column {
                    Text(
                        projectName,
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 150.dp)
                    )
                    if (company.isNotBlank()) {
                        Text(
                            company,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 150.dp)
                        )
                    }
                }
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = "切换项目",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.weight(1f))
        SsIconButton(onClick = onToggleFlash) {
            Icon(
                if (flashOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                contentDescription = "闪光灯",
                tint = if (flashOn) BrandColors.Accent else Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        SsIconButton(onClick = onSwitchLens) {
            Icon(
                Icons.Default.Cameraswitch,
                contentDescription = "切换镜头",
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

// ---------------------------------------------------------------------- 取景辅助

@Composable
private fun GridLines() {
    Row(Modifier.fillMaxSize()) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.width(0.6.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.10f)))
        Spacer(Modifier.weight(1f))
        Box(Modifier.width(0.6.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.10f)))
        Spacer(Modifier.weight(1f))
    }
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.height(0.6.dp).fillMaxWidth().background(Color.White.copy(alpha = 0.10f)))
        Spacer(Modifier.weight(1f))
        Box(Modifier.height(0.6.dp).fillMaxWidth().background(Color.White.copy(alpha = 0.10f)))
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun WatermarkOverlay(
    width: Int,
    height: Int,
    state: CaptureUiState,
    render: suspend (Int, Int) -> Bitmap?,
    modifier: Modifier = Modifier
) {
    val key = listOf(
        state.captureTime,
        state.currentProject?.id,
        state.currentTemplate?.id,
        state.style,
        state.fieldValues,
        state.weatherText,
        state.location
    )
    val bitmap by produceState<Bitmap?>(null, width, height, key) {
        value = render(width, height)
    }
    val bmp = bitmap ?: return
    Image(
        bitmap = bmp.asImageBitmap(),
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Fit,
        alignment = Alignment.BottomStart
    )
}

@Composable
private fun PermissionPlaceholder(onRequest: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(BrandColors.Background),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Default.PhotoCamera,
            contentDescription = null,
            tint = BrandColors.TextSecondary,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text("需要相机权限才能拍摄", color = BrandColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRequest) { Text("授权相机") }
    }
}

// ---------------------------------------------------------------------- 底部面板

@Composable
private fun BottomPanel(
    state: CaptureUiState,
    onOpenTemplates: () -> Unit,
    onPickField: (TemplateField) -> Unit,
    onShutter: () -> Unit,
    onThumbClick: () -> Unit,
    onSettings: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(BrandColors.Surface)
            .navigationBarsPadding()
            .padding(top = 14.dp, bottom = 12.dp)
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "template") {
                SsPill(
                    onClick = onOpenTemplates,
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp)
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(BrandColors.Primary)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        state.currentTemplate?.name ?: "模板",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = "切换模板",
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            items(state.fields.filter { it.isVisible }, key = { it.fieldKey }) { field ->
                val value = state.fieldValues[field.fieldKey].orEmpty()
                val filled = value.isNotBlank()
                SsPill(
                    onClick = { onPickField(field) },
                    emphasis = filled,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        field.label,
                        color = Color.White.copy(alpha = 0.70f),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (filled) value else "请选择",
                        color = if (filled) Color.White else BrandColors.Accent,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 30.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onThumbClick),
                contentAlignment = Alignment.Center
            ) {
                val thumb = state.lastThumb ?: state.recentPhotos.firstOrNull()?.watermarkedUri
                if (!thumb.isNullOrBlank()) {
                    AsyncImage(
                        model = thumb,
                        contentDescription = "照片记录",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        Icons.Default.PhotoLibrary,
                        contentDescription = "照片记录",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            ShutterButton(isSaving = state.isSaving, onClick = onShutter)

            Box(
                Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Tune,
                    contentDescription = "水印设置",
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
private fun ShutterButton(isSaving: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = tween(90),
        label = "shutterScale"
    )
    Box(
        Modifier
            .size(76.dp)
            .clip(CircleShape)
            .border(3.dp, Color.White.copy(alpha = 0.92f), CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !isSaving,
                onClick = onClick
            )
            .padding(7.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(60.dp * scale)
                .clip(CircleShape)
                .background(if (isSaving) Color.White.copy(alpha = 0.35f) else Color.White)
        )
        if (isSaving) {
            CircularProgressIndicator(
                modifier = Modifier.size(60.dp),
                strokeWidth = 3.dp,
                color = BrandColors.Primary
            )
        }
    }
}
