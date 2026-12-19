package com.kscho.way.presentation.map.tmap

import com.kscho.way.presentation.map.WayMapEngineFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** TMAP 지도 SDK 를 넣은 빌드에서만 앱에 묶인다. 앱은 이것이 있고 앱 키가 있을 때 TMAP 지도를 쓴다. */
@Module
@InstallIn(SingletonComponent::class)
object TmapMapModule {
  @Provides fun mapEngineFactory(): WayMapEngineFactory = WayMapEngineFactory { appKey -> TmapMapEngine(appKey) }
}
