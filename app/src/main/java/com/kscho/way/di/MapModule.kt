package com.kscho.way.di

import android.util.Log
import com.kscho.way.BuildConfig
import com.kscho.way.presentation.map.MapEngineChoice
import com.kscho.way.presentation.map.WayMapEngine
import com.kscho.way.presentation.map.WayMapEngineFactory
import com.kscho.way.presentation.map.chooseMapEngine
import dagger.BindsOptionalOf
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.Optional
import javax.inject.Singleton

/**
 * 지도 엔진. TMAP 지도 SDK 를 넣은 빌드(:presentation:map-tmap 이 [WayMapEngineFactory] 를 줌)이고 앱 키(tmap.appKey)가 있으면 TMAP 지도,
 * 아니면 null 이라 앱 안 지도(MapLibre)를 그린다. TMAP 지도가 실행 중에 실패하면 WayMap 이 알아서 앱 안 지도로 돌아간다.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class MapModule {
  @BindsOptionalOf abstract fun mapEngineFactory(): WayMapEngineFactory

  companion object {
    @Provides
    @Singleton
    fun provideMapEngine(factory: Optional<WayMapEngineFactory>): Optional<WayMapEngine> {
      val choice = chooseMapEngine(BuildConfig.TMAP_MAP_SDK, factory.isPresent, BuildConfig.TMAP_APP_KEY)
      Log.i(TAG, "지도 엔진: ${choice.kind} (${choice.reason})")
      return if (choice.kind == MapEngineChoice.Kind.TMAP) Optional.of(factory.get().create(BuildConfig.TMAP_APP_KEY)) else Optional.empty()
    }

    private const val TAG = "WayMap"
  }
}
