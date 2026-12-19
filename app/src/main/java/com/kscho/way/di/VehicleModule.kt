package com.kscho.way.di

import android.content.Context
import com.kscho.way.data.device.launcher.ScreenLauncher
import com.kscho.way.data.device.messaging.PleosMessenger
import com.kscho.way.data.device.vehicle.PleosBoardingSensor
import com.kscho.way.data.device.vehicle.PleosNavigator
import com.kscho.way.data.fake.SimulatedNavigator
import com.kscho.way.data.tmap.TmapClient
import com.kscho.way.data.tmap.route.TmapRouteNavigator
import com.kscho.way.domain.gateway.BoardingSensor
import com.kscho.way.domain.gateway.Clock
import com.kscho.way.domain.gateway.Navigator
import com.kscho.way.domain.gateway.PassengerMessenger
import com.kscho.way.pickup.PickupScreenLauncher
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope

@Module
@InstallIn(SingletonComponent::class)
abstract class VehicleModule {
  @Binds
  @Singleton
  abstract fun bindScreenLauncher(impl: PickupScreenLauncher): ScreenLauncher

  companion object {
    /**
     * Pleos 내비. 키가 있으면 경로선, 남은 거리와 시간, 회전 안내를 TMAP 에서 먼저 받고([TmapRouteNavigator]), 없으면 Pleos 내비만 쓴다.
     * 모의 주행은 자기 길을 달리므로 TMAP 으로 감싸지 않는다. 디버그 빌드의 시연 주행(DebugNavigator)은 맨 바깥에 둔다.
     */
    @Provides
    @Singleton
    fun provideNavigator(
      @ApplicationContext context: Context,
      @ApplicationScope scope: CoroutineScope,
      clock: Clock,
      screenLauncher: ScreenLauncher,
      tmap: TmapClient?,
    ): Navigator {
      val real =
        if (WayConfig.SIMULATED_DRIVE) SimulatedNavigator(scope, clock::now)
        else TmapRouteNavigator.wrap(PleosNavigator(context, clock::now, screenLauncher), tmap, scope, clock::now)
      return DebugNavigator.wrap(real, scope, clock::now)
    }

    @Provides
    @Singleton
    fun provideBoardingSensor(@ApplicationContext context: Context, clock: Clock): BoardingSensor =
      PleosBoardingSensor(context, clock::now).also { it.start() }

    @Provides
    @Singleton
    fun providePassengerMessenger(screenLauncher: ScreenLauncher): PassengerMessenger =
      PleosMessenger(screenLauncher, openComposer = WayConfig.TEXTS_VIA_PLEOS)
  }
}
