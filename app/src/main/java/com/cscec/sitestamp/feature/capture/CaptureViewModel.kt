package com.cscec.sitestamp.feature.capture

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cscec.sitestamp.BuildConfig
import com.cscec.sitestamp.core.data.PhotoRecordEntity
import com.cscec.sitestamp.core.location.LocationSnapshot
import com.cscec.sitestamp.core.model.PhotoRecord
import com.cscec.sitestamp.core.model.Project
import com.cscec.sitestamp.core.model.Template
import com.cscec.sitestamp.core.model.TemplateField
import com.cscec.sitestamp.core.model.WatermarkStyle
import com.cscec.sitestamp.core.update.UpdateChecker
import com.cscec.sitestamp.core.update.UpdateInfo
import com.cscec.sitestamp.core.update.UpdateInstaller
import com.cscec.sitestamp.core.watermark.LogoProcessor
import com.cscec.sitestamp.core.watermark.WatermarkRenderer
import com.cscec.sitestamp.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class CaptureUiState(
    val projects: List<Project> = emptyList(),
    val currentProject: Project? = null,
    val templates: List<Template> = emptyList(),
    val currentTemplate: Template? = null,
    val fields: List<TemplateField> = emptyList(),
    val fieldValues: Map<String, String> = emptyMap(),
    val recentValues: Map<String, List<String>> = emptyMap(),
    val style: WatermarkStyle = WatermarkStyle(),
    val location: LocationSnapshot = LocationSnapshot(),
    val weatherText: String = "",
    val captureTime: String = "",
    val recentPhotos: List<PhotoRecord> = emptyList(),
    val isSaving: Boolean = false,
    val banner: String? = null,
    val bannerOk: Boolean = true,
    val lastThumb: String? = null,
    val bannerSeq: Long = 0L,
    val updateInfo: UpdateInfo? = null,
    val updateChecking: Boolean = false,
    val updateProgress: Int? = null
)

class CaptureViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(CaptureUiState())
    val uiState: StateFlow<CaptureUiState> = _uiState.asStateFlow()

    private val projectRepo = container.projectRepository
    private val templateRepo = container.templateRepository
    private val photoRecordRepo = container.photoRecordRepository
    private val mediaRepo = container.mediaRepository
    private val locationRepo = container.locationRepository
    private val weatherRepo = container.weatherRepository
    private val settings = container.settingsStore

    private var sticky: Map<String, String> = emptyMap()
    private var templatesJob: Job? = null
    private var fieldsJob: Job? = null
    private var logoCachePath: String? = null
    private var logoCache: Bitmap? = null
    private var presetLogo: Bitmap? = null
    private var presetLogoLoaded = false

    init {
        viewModelScope.launch {
            projectRepo.observeProjects().collect { list ->
                val cur = _uiState.value.currentProject
                val next = list.firstOrNull { it.id == cur?.id }
                    ?: list.firstOrNull { it.isDefault }
                    ?: list.firstOrNull()
                _uiState.update { it.copy(projects = list, currentProject = next) }
                if (next != null && next.id != cur?.id) onProjectSelected(next)
            }
        }
        viewModelScope.launch {
            val project = projectRepo.ensureDefaultProject()
            templateRepo.ensureTemplates(project.id)
        }
        viewModelScope.launch {
            settings.sticky.collect { map ->
                sticky = map
                applySticky()
            }
        }
        viewModelScope.launch {
            settings.recent.collect { map -> _uiState.update { it.copy(recentValues = map) } }
        }
        viewModelScope.launch {
            locationRepo.location.collect { loc ->
                _uiState.update { it.copy(location = loc) }
                weatherRepo.refresh(loc.latitude, loc.longitude)
            }
        }
        viewModelScope.launch {
            weatherRepo.weatherText.collect { text -> _uiState.update { it.copy(weatherText = text) } }
        }
        viewModelScope.launch {
            photoRecordRepo.observeRecent().collect { list -> _uiState.update { it.copy(recentPhotos = list) } }
        }
        viewModelScope.launch {
            while (true) {
                _uiState.update { it.copy(captureTime = WatermarkRenderer.nowTime()) }
                delay(1000)
            }
        }
        refreshLocation()
        viewModelScope.launch {
            delay(1500)
            checkForUpdate(manual = false)
        }
    }

    // ------------------------------------------------------------ 项目 / 模板

    private fun onProjectSelected(project: Project) {
        viewModelScope.launch {
            templateRepo.ensureTemplates(project.id)
            templatesJob?.cancel()
            templatesJob = viewModelScope.launch {
                templateRepo.observeTemplates(project.id).collect { list ->
                    _uiState.update { it.copy(templates = list) }
                    val cur = _uiState.value.currentTemplate
                    val next = list.firstOrNull { it.id == cur?.id }
                        ?: list.firstOrNull { it.isDefault }
                        ?: list.firstOrNull()
                    if (next != null && next.id != cur?.id) onTemplateSelected(next)
                }
            }
        }
    }

    private fun onTemplateSelected(template: Template) {
        _uiState.update {
            it.copy(
                currentTemplate = template,
                style = WatermarkStyle.fromJson(template.styleConfig)
            )
        }
        viewModelScope.launch {
            templateRepo.ensureFixedFields(template.id)
            fieldsJob?.cancel()
            fieldsJob = viewModelScope.launch {
                templateRepo.observeFields(template.id).collect { fields ->
                    _uiState.update { st ->
                        val values = st.fieldValues.toMutableMap()
                        fields.forEach { f ->
                            if (!values.containsKey(f.fieldKey)) {
                                values[f.fieldKey] = sticky[f.fieldKey]?.takeIf { it.isNotBlank() }
                                    ?: f.defaultValue?.takeIf { it.isNotBlank() }
                                    ?: ""
                            }
                        }
                        st.copy(fields = fields, fieldValues = values)
                    }
                }
            }
        }
    }

    fun selectProject(project: Project) {
        viewModelScope.launch {
            projectRepo.setDefault(project.id)
            _uiState.update { it.copy(currentProject = project) }
            onProjectSelected(project)
        }
    }

    fun createProject(name: String, company: String) {
        if (name.isBlank()) return
        viewModelScope.launch { projectRepo.createProject(name, company) }
    }

    fun deleteProject(project: Project) {
        viewModelScope.launch { projectRepo.deleteProject(project) }
    }

    fun selectTemplate(template: Template) {
        viewModelScope.launch {
            val project = _uiState.value.currentProject ?: return@launch
            templateRepo.setDefault(project.id, template.id)
            onTemplateSelected(template)
        }
    }

    fun addTemplate(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val project = _uiState.value.currentProject ?: return@launch
            templateRepo.addTemplate(project.id, name)
        }
    }

    fun deleteTemplate(template: Template) {
        viewModelScope.launch { templateRepo.deleteTemplate(template) }
    }

    /** 复制模板（样式/开关/字段整体继承），新模板直接切为当前，方便改名后继续调整再保存。 */
    fun copyTemplate(template: Template, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            try {
                val newId = templateRepo.copyTemplate(template.id, newName)
                templateRepo.setDefault(template.projectId, newId)
                val newTpl = templateRepo.getById(newId)
                if (newTpl != null) {
                    _uiState.update { it.copy(currentTemplate = newTpl) }
                    onTemplateSelected(newTpl)
                }
                showBanner("已复制模板：" + newName.trim(), true)
            } catch (t: Throwable) {
                Log.e("SiteStamp", "copyTemplate failed", t)
                showBanner("复制失败：" + (t.message ?: "未知错误"), false)
            }
        }
    }

    /** 复制项目配置（项目 + 全部模板的样式/开关 + 字段），新项目自动设为当前。 */
    fun copyProject(project: Project, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            try {
                val newId = projectRepo.copyProject(project.id, newName)
                // 列表流会优先保留当前项目，复制后需要主动切到新项目
                val newProject = projectRepo.getById(newId)
                if (newProject != null) {
                    _uiState.update { it.copy(currentProject = newProject) }
                    onProjectSelected(newProject)
                }
                showBanner("已复制项目：" + newName.trim(), true)
            } catch (t: Throwable) {
                Log.e("SiteStamp", "copyProject failed", t)
                showBanner("复制失败：" + (t.message ?: "未知错误"), false)
            }
        }
    }

    // ------------------------------------------------------------ 字段 / 样式

    private fun applySticky() {
        _uiState.update { st ->
            if (st.fields.isEmpty()) return@update st
            val values = st.fieldValues.toMutableMap()
            st.fields.forEach { f ->
                if (values[f.fieldKey].isNullOrBlank()) {
                    val s = sticky[f.fieldKey]?.takeIf { it.isNotBlank() }
                        ?: f.defaultValue?.takeIf { it.isNotBlank() }
                    if (!s.isNullOrBlank()) values[f.fieldKey] = s
                }
            }
            st.copy(fieldValues = values)
        }
    }

    fun updateFieldValue(field: TemplateField, value: String) {
        _uiState.update { it.copy(fieldValues = it.fieldValues + (field.fieldKey to value)) }
        viewModelScope.launch {
            settings.setSticky(field.fieldKey, value)
            settings.pushRecent(field.fieldKey, value)
        }
    }

    fun updateStyle(style: WatermarkStyle) {
        val tpl = _uiState.value.currentTemplate
        _uiState.update {
            it.copy(style = style, currentTemplate = tpl?.copy(styleConfig = style.toJson()))
        }
        if (tpl != null) {
            viewModelScope.launch { templateRepo.updateStyle(tpl.id, style.toJson()) }
        }
    }

    fun importLogo(uri: Uri) {
        viewModelScope.launch {
            try {
                val path = withContext(Dispatchers.IO) {
                    val resolver = container.appContext.contentResolver
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                        throw IllegalStateException("无法读取该图片")
                    }
                    var sample = 1
                    while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val src = resolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    } ?: throw IllegalStateException("图片解码失败")

                    val processed = LogoProcessor.process(src)
                    if (processed !== src) src.recycle()

                    val dir = File(container.appContext.filesDir, "logos").apply { mkdirs() }
                    dir.listFiles()?.forEach { it.delete() }
                    val dest = File(dir, "logo_" + System.currentTimeMillis() + ".png")
                    dest.outputStream().use { out ->
                        processed.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    processed.recycle()
                    dest.absolutePath
                }
                logoCachePath = null
                logoCache = null
                updateStyle(_uiState.value.style.copy(logoPath = path))
                showBanner("logo 已更新", true)
            } catch (t: Throwable) {
                Log.e("SiteStamp", "importLogo failed", t)
                showBanner("logo 导入失败：" + (t.message ?: "未知错误"), false)
            }
        }
    }

    fun clearLogo() {
        logoCachePath = null
        logoCache = null
        updateStyle(_uiState.value.style.copy(logoPath = ""))
    }

    // ------------------------------------------------------------ 定位 / 拍摄

    fun refreshLocation() {
        locationRepo.requestUpdate()
    }

    fun createOriginalFile(): File = mediaRepo.createOriginalFile()

    fun capture(originalFile: File) {
        viewModelScope.launch {
            if (_uiState.value.isSaving) return@launch
            _uiState.update { it.copy(isSaving = true) }
            val state = _uiState.value
            val project = state.currentProject
            val template = state.currentTemplate
            val data = currentWatermarkData()
            if (project == null || template == null || data == null) {
                _uiState.update { it.copy(isSaving = false) }
                showBanner("尚未选择项目或模板", false)
                return@launch
            }
            try {
                val result = withContext(Dispatchers.IO) {
                    mediaRepo.saveWatermarked(originalFile, data)
                }
                val snapshot = _uiState.value.location
                photoRecordRepo.insert(
                    PhotoRecordEntity(
                        projectId = project.id,
                        templateId = template.id,
                        originalUri = result.originalUri,
                        watermarkedUri = result.watermarkedUri,
                        capturedAt = System.currentTimeMillis(),
                        latitude = snapshot.latitude,
                        longitude = snapshot.longitude,
                        accuracy = snapshot.accuracy,
                        fieldSnapshot = data.fields.joinToString(";") { it.first + "=" + it.second }
                    )
                )
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        lastThumb = result.watermarkedFile.absolutePath,
                        banner = "已保存到相册",
                        bannerOk = true,
                        bannerSeq = it.bannerSeq + 1
                    )
                }
            } catch (t: Throwable) {
                Log.e("SiteStamp", "capture failed", t)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        banner = "保存失败：" + (t.message ?: "未知错误"),
                        bannerOk = false,
                        bannerSeq = it.bannerSeq + 1
                    )
                }
            }
        }
    }

    fun showBanner(message: String, ok: Boolean) {
        _uiState.update {
            it.copy(banner = message, bannerOk = ok, bannerSeq = it.bannerSeq + 1)
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(banner = null) }
    }

    // ------------------------------------------------------------ 自建更新

    fun checkForUpdate(manual: Boolean = false) {
        if (_uiState.value.updateChecking) return
        _uiState.update { it.copy(updateChecking = true) }
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                UpdateChecker.checkForUpdate(BuildConfig.VERSION_NAME)
            }
            _uiState.update { it.copy(updateChecking = false, updateInfo = info) }
            if (manual && info == null) showBanner("已是最新版本", true)
        }
    }

    fun installUpdate() {
        val info = _uiState.value.updateInfo ?: return
        if (_uiState.value.updateProgress != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(updateProgress = 0) }
            try {
                val apk = UpdateInstaller.download(container.appContext, info.apkUrl) { p ->
                    _uiState.update { it.copy(updateProgress = p) }
                }
                _uiState.update { it.copy(updateProgress = null) }
                if (!UpdateInstaller.canInstallPackages(container.appContext)) {
                    UpdateInstaller.openInstallPermissionSettings(container.appContext)
                    showBanner("请允许「安装未知应用」后重试", false)
                } else {
                    UpdateInstaller.install(container.appContext, apk)
                }
            } catch (t: Throwable) {
                Log.e("SiteStamp", "installUpdate failed", t)
                _uiState.update { it.copy(updateProgress = null) }
                showBanner("更新下载失败：" + (t.message ?: "未知错误"), false)
            }
        }
    }

    fun dismissUpdate() {
        _uiState.update { it.copy(updateInfo = null) }
    }

    suspend fun renderOverlay(width: Int, height: Int): Bitmap? = withContext(Dispatchers.IO) {
        val data = currentWatermarkData() ?: return@withContext null
        try {
            WatermarkRenderer.renderOverlay(width, height, data)
        } catch (_: Throwable) {
            null
        }
    }

    private fun currentLogo(): Bitmap? {
        val path = _uiState.value.style.logoPath
        if (path.isBlank()) {
            // 预设 logo：随包 assets/default_logo.png（中建 CI logo，已去白底）
            if (!presetLogoLoaded) {
                presetLogo = try {
                    container.appContext.assets.open("default_logo.png").use {
                        BitmapFactory.decodeStream(it)
                    }
                } catch (_: Throwable) {
                    null
                }
                presetLogoLoaded = true
            }
            return presetLogo
        }
        if (path == logoCachePath) return logoCache
        val bmp = try {
            BitmapFactory.decodeFile(path)
        } catch (_: Throwable) {
            null
        }
        logoCachePath = path
        logoCache = bmp
        return bmp
    }

    private fun currentWatermarkData(): WatermarkRenderer.WatermarkData? {
        val state = _uiState.value
        val project = state.currentProject ?: return null
        val snapshot = state.location
        return WatermarkRenderer.WatermarkData(
            projectName = project.name,
            company = project.company,
            fields = state.fields
                .filter { it.isVisible && it.fieldType != "auto" }
                .map { it.label to (state.fieldValues[it.fieldKey] ?: "") },
            captureTime = state.captureTime.ifBlank { WatermarkRenderer.nowTime() },
            gpsText = locationRepo.formatGps(snapshot),
            addressText = locationRepo.formatAddress(snapshot),
            latitude = snapshot.latitude,
            longitude = snapshot.longitude,
            weatherText = if (state.style.showWeather) state.weatherText else "",
            style = state.style.styleId,
            logo = currentLogo(),
            logoScale = state.style.logoScale,
            logoAnchor = state.style.logoAnchor,
            logoWhite = state.style.logoWhite,
            watermarkScale = state.style.watermarkScale,
            bgArgb = state.style.bgArgb(),
            primaryColor = state.style.primaryColor,
            // 文字颜色始终跟随背景自动适配（深底浅字 / 浅底深字）
            textColor = null,
            showCoords = state.style.showCoords,
            showGps = state.style.showCoords,
            showProject = state.style.showProject,
            showTime = state.style.showTime,
            showAddress = state.style.showAddress
        )
    }

    override fun onCleared() {
        locationRepo.stopUpdates()
        super.onCleared()
    }
}
