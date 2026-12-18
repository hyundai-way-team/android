package com.kscho.way.auto.phone

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kscho.way.auto.WayAutoApp
import com.kscho.way.auto.pickup.PickupCandidate
import com.kscho.way.domain.model.contact.Contact
import com.kscho.way.domain.model.pickup.PickupPointCheck
import com.kscho.way.domain.model.place.Place
import com.kscho.way.domain.model.vehicle.MyVehicle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PrepareState(
  val passenger: Contact? = null,
  val query: String = "",
  val results: List<Place> = emptyList(),
  val place: Place? = null,
  val check: PickupPointCheck? = null,
  val checkError: String? = null,
  val checking: Boolean = false,
  val destinationQuery: String = "",
  val destinationResults: List<Place> = emptyList(),
  val destination: Place? = null,
) {
  val canSave: Boolean
    get() = passenger != null && place != null

  fun typing(query: String): PrepareState =
    if (place != null && query == place.name) copy(query = query) else copy(query = query, place = null, check = null, checkError = null, checking = false)

  fun typingDestination(query: String): PrepareState = copy(destinationQuery = query, destination = destination?.takeIf { it.name == query })
}

class PhoneViewModel(app: Application) : AndroidViewModel(app) {
  private val graph = (app as WayAutoApp).graph
  val coordinator = graph.coordinator
  val pendingText = graph.messenger.pending
  val prepared = graph.prepared.current
  val tmap = graph.tmap

  private val _prepare = MutableStateFlow(PrepareState())
  val prepare: StateFlow<PrepareState> = _prepare.asStateFlow()

  val vehicle: StateFlow<MyVehicle?> = graph.vehicles.current

  private var search: Job? = null
  private var destinationSearch: Job? = null
  private var checking: Job? = null

  fun pickPassenger(picked: Uri?) {
    picked ?: return
    viewModelScope.launch {
      val contact = withContext(Dispatchers.IO) { PickPhoneContact.read(getApplication<Application>().contentResolver, picked) } ?: return@launch
      _prepare.update { it.copy(passenger = contact) }
    }
  }

  fun searchPlace(query: String) {
    _prepare.update { it.typing(query) }
    if (_prepare.value.place == null) checking?.cancel()
    search?.cancel()
    search = viewModelScope.launch {
      delay(SEARCH_DEBOUNCE_MILLIS)
      val found = places(query)
      _prepare.update { it.copy(results = found) }
    }
  }

  fun choosePlace(place: Place) {
    _prepare.update { it.copy(place = place, query = place.name, results = emptyList(), check = null, checkError = null, checking = true) }
    checking?.cancel()
    checking = viewModelScope.launch {
      try {
        val check = graph.checkPickupPoint(place.location, place)
        _prepare.update { if (it.place == place) it.copy(check = check, checking = false) else it }
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        _prepare.update { if (it.place == place) it.copy(checkError = e.message ?: "정차 규제를 확인하지 못했어요", checking = false) else it }
      }
    }
  }

  fun searchDestination(query: String) {
    _prepare.update { it.typingDestination(query) }
    destinationSearch?.cancel()
    destinationSearch = viewModelScope.launch {
      delay(SEARCH_DEBOUNCE_MILLIS)
      val found = places(query)
      _prepare.update { it.copy(destinationResults = found) }
    }
  }

  fun chooseDestination(place: Place) {
    _prepare.update { it.copy(destination = place, destinationQuery = place.name, destinationResults = emptyList()) }
  }

  fun saveForCar(): Boolean {
    val s = _prepare.value
    val passenger = s.passenger ?: return false
    val place = s.place ?: return false
    graph.prepared.save(PickupCandidate.prepared(passenger, place, s.destination))
    _prepare.value = PrepareState()
    return true
  }

  fun clearPrepared() = graph.prepared.clear()

  fun cancelPickup() = coordinator.cancel()

  fun saveVehicle(vehicle: MyVehicle) = graph.vehicles.save(vehicle)

  private suspend fun places(query: String): List<Place> {
    if (query.isBlank()) return emptyList()
    return try {
      graph.searchPlaces(query).take(MAX_RESULTS)
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      emptyList()
    }
  }

  private companion object {
    const val SEARCH_DEBOUNCE_MILLIS = 250L
    const val MAX_RESULTS = 6
  }
}
