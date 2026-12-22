package com.cscec.sitestamp.di

import android.content.Context
import com.cscec.sitestamp.core.data.AppDatabase
import com.cscec.sitestamp.core.data.PhotoRecordRepository
import com.cscec.sitestamp.core.data.PhotoRepository
import com.cscec.sitestamp.core.data.ProjectRepository
import com.cscec.sitestamp.core.data.SettingsStore
import com.cscec.sitestamp.core.data.TemplateRepository
import com.cscec.sitestamp.core.location.LocationRepository
import com.cscec.sitestamp.core.weather.WeatherRepository

/** 手动依赖容器（Application 级单例）。 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val database: AppDatabase = AppDatabase.build(appContext)
    val projectRepository = ProjectRepository(database)
    val templateRepository = TemplateRepository(database)
    val photoRecordRepository = PhotoRecordRepository(database)
    val mediaRepository = PhotoRepository(appContext)
    val locationRepository = LocationRepository(appContext)
    val weatherRepository = WeatherRepository(appContext)
    val settingsStore = SettingsStore(appContext)
}
