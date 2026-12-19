package com.kscho.way.di

import android.content.Context
import com.kscho.way.data.dataSource.local.place.PlaceIndexReader
import com.kscho.way.data.device.repository.VehicleProfileRepositoryImpl
import com.kscho.way.data.repository.contact.ContactRepositoryImpl
import com.kscho.way.data.repository.history.PickupHistoryRepositoryImpl
import com.kscho.way.data.repository.pickup.PickupRepositoryImpl
import com.kscho.way.data.repository.place.PlaceRepositoryImpl
import com.kscho.way.data.repository.restriction.StopRestrictionRepositoryImpl
import com.kscho.way.data.tmap.TmapClient
import com.kscho.way.data.tmap.place.TmapPlaceRepository
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.pickup.PickupDraft
import com.kscho.way.domain.repository.contact.ContactRepository
import com.kscho.way.domain.repository.history.PickupHistoryRepository
import com.kscho.way.domain.repository.pickup.PickupRepository
import com.kscho.way.domain.repository.place.PlaceRepository
import com.kscho.way.domain.repository.restriction.StopRestrictionRepository
import com.kscho.way.domain.repository.vehicle.VehicleProfileRepository
import com.kscho.way.vehicle.CarLocationTracker
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
  @Binds
  @Singleton
  abstract fun bindContactRepository(impl: ContactRepositoryImpl): ContactRepository

  @Binds
  @Singleton
  abstract fun bindPickupHistoryRepository(impl: PickupHistoryRepositoryImpl): PickupHistoryRepository

  @Binds
  @Singleton
  abstract fun bindStopRestrictionRepository(impl: StopRestrictionRepositoryImpl): StopRestrictionRepository

  @Binds
  @Singleton
  abstract fun bindPickupRepository(impl: PickupRepositoryImpl): PickupRepository

  companion object {
    @Provides
    @Singleton
    fun providePlaceRepositoryImpl(
      @ApplicationContext context: Context,
      draft: PickupDraft,
      carLocation: CarLocationTracker,
    ): PlaceRepositoryImpl =
      PlaceRepositoryImpl(
        open = { context.assets.open(PlaceIndexReader.ASSET_PATH) },
        origin = placeOrigin(draft, carLocation),
      )

    /** 키가 있으면 TMAP 을 먼저 보고, 없거나 TMAP 이 답하지 못하면 오프라인 색인으로 답한다. */
    @Provides
    @Singleton
    fun providePlaceRepository(
      offline: PlaceRepositoryImpl,
      tmap: TmapClient?,
      draft: PickupDraft,
      carLocation: CarLocationTracker,
    ): PlaceRepository = TmapPlaceRepository.wrap(offline, tmap, placeOrigin(draft, carLocation))

    /** 검색 중심. 핀을 맞춘 자리, 고른 장소, 차 위치 순서로 본다. */
    private fun placeOrigin(draft: PickupDraft, carLocation: CarLocationTracker): suspend () -> LatLng? =
      { draft.check.value?.point?.location ?: draft.place.value?.location ?: carLocation.last }

    @Provides
    @Singleton
    fun provideVehicleProfileRepository(@ApplicationContext context: Context): VehicleProfileRepository =
      VehicleProfileRepositoryImpl(context)
  }
}
