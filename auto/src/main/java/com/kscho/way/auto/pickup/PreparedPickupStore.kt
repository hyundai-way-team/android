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

/**
 * 휴대폰에서 준비해 둔 픽업 하나를 파일에 둔다. TMAP 검색으로 고른 장소는 저장한 지 [Place.TMAP_KEEP_MILLIS] 가 지나면
 * 앱을 켤 때 쓰지 않는다(TMAP 약관: 받은 데이터를 저장한 뒤 24시간 넘게 쓰지 못함). 픽업 장소가 TMAP 장소면 준비한 픽업을 지우고,
 * 목적지만 TMAP 장소면 목적지만 뺀다.
 */
class PreparedPickupStore(private val file: File, private val clock: () -> Long = System::currentTimeMillis) {
  private val json = Json { ignoreUnknownKeys = true }
  private val _current = MutableStateFlow(load())
  val current: StateFlow<PickupCandidate?> = _current.asStateFlow()

  @Synchronized
  fun save(candidate: PickupCandidate) {
    val place = candidate.place ?: return
    write(StoredPrepared(candidate.passenger.stored(), place.stored(), candidate.destination?.stored(), savedAtMillis = clock()))
    _current.value = PickupCandidate.prepared(candidate.passenger, place, candidate.destination)
  }

  @Synchronized
  fun clear() {
    file.delete()
    _current.value = null
  }

  private fun load(): PickupCandidate? {
    if (!file.exists()) return null
    val stored = runCatching { json.decodeFromString<StoredPrepared>(file.readText()) }.getOrNull() ?: return null
    // 저장한 때가 없는 파일(이 규칙 전에 쓴 것)은 지난 것으로 본다
    val expired = stored.savedAtMillis.let { it == null || clock() - it >= Place.TMAP_KEEP_MILLIS }
    val place = stored.place.domain()
    if (expired && place.fromTmap) {
      file.delete()
      return null
    }
    val destination = stored.destination?.domain()?.takeUnless { expired && it.fromTmap }
    if (destination == null && stored.destination != null) runCatching { write(stored.copy(destination = null)) }
    return PickupCandidate.prepared(stored.passenger.domain(), place, destination)
  }

  private fun write(stored: StoredPrepared) {
    file.parentFile?.mkdirs()
    file.writeText(json.encodeToString(stored))
  }
}

@Serializable
private data class StoredContact(val id: String, val name: String, val phone: String)

@Serializable
private data class StoredPlace(val id: String, val name: String, val address: String, val lat: Double, val lng: Double)

@Serializable
private data class StoredPrepared(val passenger: StoredContact, val place: StoredPlace, val destination: StoredPlace? = null, val savedAtMillis: Long? = null)

private fun Contact.stored() = StoredContact(id, name, phone)

private fun StoredContact.domain() = Contact(id, name, phone)

private fun Place.stored() = StoredPlace(id, name, address, location.latitude, location.longitude)

private fun StoredPlace.domain() = Place(id, name, address, LatLng(lat, lng))
