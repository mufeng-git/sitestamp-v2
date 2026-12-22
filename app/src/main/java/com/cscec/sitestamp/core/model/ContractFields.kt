package com.cscec.sitestamp.core.model

/**
 * 契约固定字段注册表（WatermarkCameraEngine 1.0.0）。
 * 7 个字段里，f_logo / f_location / f_weather_time 由资源与自动数据提供；
 * f_company / f_project 取项目表；用户需输入的是 f_matter / f_content。
 */
object ContractFields {
    const val LOGO = "f_logo"
    const val COMPANY = "f_company"
    const val PROJECT = "f_project"
    const val MATTER = "f_matter"
    const val CONTENT = "f_content"
    const val LOCATION = "f_location"
    const val WEATHER_TIME = "f_weather_time"

    val MATTER_OPTIONS = listOf("安全巡检", "质量验收", "工序交接", "节前排查", "物资进场", "日常施工")
    val CONTENT_CHIPS = listOf("基坑支护", "梁板钢筋绑扎", "混凝土浇筑", "模板支撑体系", "临电巡查")

    data class Def(
        val key: String,
        val label: String,
        val type: String,
        val order: Int,
        val default: String? = null,
        val options: List<String> = emptyList(),
        val quickChips: List<String> = emptyList()
    )

    val ALL: List<Def> = listOf(
        Def(LOGO, "Logo", "image", 0),
        Def(COMPANY, "公司", "text", 1),
        Def(PROJECT, "项目", "text", 2),
        Def(MATTER, "检查类型", "select", 3, default = "质量验收", options = MATTER_OPTIONS),
        Def(CONTENT, "施工内容", "text", 4, quickChips = CONTENT_CHIPS),
        Def(LOCATION, "地点", "auto", 5),
        Def(WEATHER_TIME, "时间天气", "auto", 6)
    )

    /** 需要用户输入的固定字段（其余由项目 / Logo / 定位 / 时间天气自动提供）。 */
    val INPUT_FIELDS: List<Def> = ALL.filter { it.key == MATTER || it.key == CONTENT }

    fun def(key: String?): Def? = ALL.firstOrNull { it.key == key }

    fun optionsFor(field: TemplateField): List<String> {
        val d = def(field.contractKey) ?: return emptyList()
        return (d.options + d.quickChips).distinct()
    }
}
