package com.kscho.way.auto.pickup

import com.kscho.way.domain.model.contact.Contact
import com.kscho.way.domain.model.geo.LatLng
import com.kscho.way.domain.model.place.Place
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class PreparedPickupStore(private val file: File) {
  private val json = Json { ignoreUnknownKeys = true }
  private val _current = MutableStateFlow(load())
  val current: StateFlow<PickupCandidate?> = _current.asStateFlow()

  @Synchronized
  fun save(candidate: PickupCandidate) {
    val place = candidate.place ?: return
    file.parentFile?.mkdirs()
    file.writeText(json.encodeToString(StoredPrepared(candidate.passenger.stored(), place.stored(), candidate.destination?.stored())))
    _current.value = PickupCandidate.prepared(candidate.passenger, place, candidate.destination)
  }

  @Synchronized
  fun clear() {
    file.delete()
    _current.value = null
  }

  private fun load(): PickupCandidate? {
    if (!file.exists()) return null
    return runCatching {
      val stored = json.decodeFromString<StoredPrepared>(file.readText())
      PickupCandidate.prepared(stored.passenger.domain(), stored.place.domain(), stored.destination?.domain())
    }.getOrNull()
  }
}

@Serializable
private data class StoredContact(val id: String, val name: String, val phone: String)

@Serializable
private data class StoredPlace(val id: String, val name: String, val address: String, val lat: Double, val lng: Double)

@Serializable
private data class StoredPrepared(val passenger: StoredContact, val place: StoredPlace, val destination: StoredPlace? = null)

private fun Contact.stored() = StoredContact(id, name, phone)

private fun StoredContact.domain() = Contact(id, name, phone)

private fun Place.stored() = StoredPlace(id, name, address, location.latitude, location.longitude)

private fun StoredPlace.domain() = Place(id, name, address, LatLng(lat, lng))
