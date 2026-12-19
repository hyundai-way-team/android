package com.kscho.way.di

import android.util.Log
import com.kscho.way.BuildConfig
import com.kscho.way.data.tmap.TmapClient
import com.kscho.way.data.tmap.TmapHttp
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object TmapModule {
  /**
   * TMAP REST 클라이언트. 앱 키(tmap.appKey)가 비었으면 null 이고, 그때 장소 검색과 주소는 오프라인 색인만,
   * 경로와 남은 시간은 Pleos 내비(requestTrip)와 직선 어림만 쓴다.
   * TMAP_BASE_URL 은 디버그 빌드에서만 찬다(로컬 스텁). 릴리스는 늘 TMAP 을 부른다.
   */
  @Provides
  @Singleton
  fun provideTmapClient(client: OkHttpClient): TmapClient? =
    TmapClient.createOrNull(BuildConfig.TMAP_APP_KEY, BuildConfig.TMAP_BASE_URL, TmapHttp.client(client), log = { Log.w(TAG, it) })

  private const val TAG = "WayTmap"
}
