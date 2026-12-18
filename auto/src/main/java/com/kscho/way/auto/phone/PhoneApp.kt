package com.kscho.way.auto.phone

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kscho.way.auto.car.PickupCards
import com.kscho.way.auto.pickup.PickupCandidate
import com.kscho.way.auto.pickup.WayFormat
import com.kscho.way.data.phone.messaging.PendingText
import com.kscho.way.domain.model.place.Place
import com.kscho.way.domain.model.restriction.StopRestriction
import com.kscho.way.domain.model.vehicle.MyVehicle
import com.kscho.way.domain.pickup.PickupPhase
import com.kscho.way.domain.pickup.PickupState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneApp(viewModel: PhoneViewModel, granted: (String) -> Boolean, sendText: (PendingText) -> Unit, openTmap: (TmapTarget) -> Unit) {
  MaterialTheme {
    Scaffold(topBar = { TopAppBar(title = { Text("WAY 픽업") }) }) { padding ->
      Column(
        Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Permissions(granted)
        val state by viewModel.coordinator.state.collectAsStateWithLifecycle()
        val pending by viewModel.pendingText.collectAsStateWithLifecycle()
        state?.let { ActivePickup(it, pending, sendText, openTmap, viewModel::cancelPickup) }
        val prepared by viewModel.prepared.collectAsStateWithLifecycle()
        prepared?.let { Prepared(it, openTmap, viewModel::clearPrepared) }
        if (state == null) Prepare(viewModel)
        val vehicle by viewModel.vehicle.collectAsStateWithLifecycle()
        Vehicle(vehicle, viewModel::saveVehicle)
      }
    }
  }
}

@Composable
private fun Permissions(granted: (String) -> Boolean) {
  fun hasLocation() = granted(Manifest.permission.ACCESS_FINE_LOCATION)
  var location by remember { mutableStateOf(hasLocation()) }
  var notifications by remember { mutableStateOf(granted(Manifest.permission.POST_NOTIFICATIONS)) }
  val ask =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      location = hasLocation()
      notifications = granted(Manifest.permission.POST_NOTIFICATIONS)
    }
  if (location && notifications) return
  Section("권한") {
    if (!location) {
      if (granted(Manifest.permission.ACCESS_COARSE_LOCATION)) {
        Text("정확한 위치: 대략적인 위치로는 픽업 위치에 도착한 것을 알 수 없어요. '정확한 위치'를 켜 주세요.")
      } else {
        Text("위치: 픽업 위치까지 남은 시간과 도착을 휴대폰 위치로 계산해요. 픽업 중에만 써요.")
      }
      Button(onClick = { ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }) { Text("정확한 위치 허용") }
    }
    if (!notifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      Text("알림: 출발할 때 동승자에게 보낼 링크 문자를 알림으로 띄워요.")
      Button(onClick = { ask.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) }) { Text("알림 허용") }
    }
  }
}

@Composable
private fun ActivePickup(state: PickupState, pending: PendingText?, sendText: (PendingText) -> Unit, openTmap: (TmapTarget) -> Unit, cancel: () -> Unit) {
  val name = state.plan.passenger.callName
  Section("$name 님 픽업 중") {
    Text(
      when (state.phase) {
        PickupPhase.DRIVING -> "픽업 위치로 가는 중 · ${WayFormat.clock(state.arrivalAtMillis)} 도착 예정"
        PickupPhase.WAITING -> "픽업 위치에서 기다리는 중"
        PickupPhase.BOARDED -> "탑승 완료"
      }
    )
    Text(state.plan.pickupPoint.description.title)
    Text(PickupCards.passengerLine(state.passenger), style = MaterialTheme.typography.bodySmall)
    if (pending != null) {
      Text("동승자에게 아직 링크 문자를 보내지 않았다면, 차를 세운 뒤 보내 주세요.", style = MaterialTheme.typography.bodySmall)
      Button(onClick = { sendText(pending) }, modifier = Modifier.fillMaxWidth()) { Text("링크 문자 보내기") }
    }
    TmapTarget.of(state)?.let { target -> OutlinedButton(onClick = { openTmap(target) }, modifier = Modifier.fillMaxWidth()) { Text("TMAP으로 안내") } }
    var asking by remember { mutableStateOf(false) }
    if (!state.isBoarded) OutlinedButton(onClick = { asking = true }, modifier = Modifier.fillMaxWidth()) { Text("픽업 취소") }
    if (asking) {
      AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("$name 님 픽업을 취소할까요?") },
        text = { Text("동승자에게 보낸 링크도 닫혀요.") },
        confirmButton = {
          TextButton(
            onClick = {
              asking = false
              cancel()
            }
          ) {
            Text("취소하기")
          }
        },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("계속 픽업") } },
      )
    }
  }
}

@Composable
private fun Prepared(candidate: PickupCandidate, openTmap: (TmapTarget) -> Unit, clear: () -> Unit) {
  Section("차 화면에 올려 둔 픽업") {
    Text("${candidate.passenger.callName} 님 · ${candidate.pointTitle}")
    candidate.destination?.let { Text("목적지 · ${it.name}", style = MaterialTheme.typography.bodySmall) }
    Text("Android Auto 화면의 WAY 첫 줄에서 고르면 출발 확인 화면이 열려요.", style = MaterialTheme.typography.bodySmall)
    Text("차 화면에서 TMAP을 한 번 열어 두면 TMAP으로 안내해요.", style = MaterialTheme.typography.bodySmall)
    OutlinedButton(onClick = { openTmap(TmapTarget.of(candidate)) }, modifier = Modifier.fillMaxWidth()) { Text("TMAP으로 안내") }
    TextButton(onClick = clear) { Text("지우기") }
  }
}

@Composable
private fun Prepare(viewModel: PhoneViewModel) {
  val state by viewModel.prepare.collectAsStateWithLifecycle()
  val pick = rememberLauncherForActivityResult(PickPhoneContact()) { viewModel.pickPassenger(it) }
  Section("픽업 준비") {
    Text("누구를", style = MaterialTheme.typography.labelLarge)
    val passenger = state.passenger
    OutlinedButton(onClick = { pick.launch(Unit) }, modifier = Modifier.fillMaxWidth()) {
      Text(passenger?.let { "${it.name} · ${it.displayMaskedPhone}" } ?: "연락처에서 고르기")
    }
    Text("어디서", style = MaterialTheme.typography.labelLarge)
    OutlinedTextField(state.query, viewModel::searchPlace, Modifier.fillMaxWidth(), label = { Text("장소 이름 · 역 · 건물") }, singleLine = true)
    Places(state.results, viewModel::choosePlace)
    Verdict(state)
    Text("목적지 (선택)", style = MaterialTheme.typography.labelLarge)
    OutlinedTextField(state.destinationQuery, viewModel::searchDestination, Modifier.fillMaxWidth(), label = { Text("탑승 뒤 갈 곳") }, singleLine = true)
    Places(state.destinationResults, viewModel::chooseDestination)
    Button(onClick = { viewModel.saveForCar() }, enabled = state.canSave, modifier = Modifier.fillMaxWidth()) { Text("차 화면에 올려두기") }
  }
}

@Composable
private fun Verdict(state: PrepareState) {
  val check = state.check
  when {
    state.checking -> Text("정차 규제를 확인하는 중…", style = MaterialTheme.typography.bodySmall)
    state.checkError != null -> Text("정차 규제를 확인하지 못했어요. 출발 전에 차 화면에서 다시 확인해요.", style = MaterialTheme.typography.bodySmall)
    check != null ->
      when (val restriction = check.restriction) {
        StopRestriction.NotFound ->
          Text("${check.point.description.title} · 지금 출발하면 ${WayFormat.clock(check.arrivalAtMillis)} 도착, 정차 금지 구간이 아니에요.", style = MaterialTheme.typography.bodySmall)
        is StopRestriction.NoStopping ->
          Text("정차 금지 구간이에요(${restriction.zone.name} · ${restriction.zone.rule}). 출발 시각에 따라 차 화면에서 출발이 막힐 수 있어요.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
      }
  }
}

@Composable
private fun Places(places: List<Place>, choose: (Place) -> Unit) {
  places.forEach { place ->
    Column(Modifier.fillMaxWidth().clickable { choose(place) }.padding(vertical = 8.dp)) {
      Text(place.name)
      Text(place.address, style = MaterialTheme.typography.bodySmall)
    }
    HorizontalDivider()
  }
}

@Composable
private fun Vehicle(vehicle: MyVehicle?, save: (MyVehicle) -> Unit) {
  var description by rememberSaveable(vehicle) { mutableStateOf(vehicle?.description.orEmpty()) }
  var plate by rememberSaveable(vehicle) { mutableStateOf(vehicle?.plateNumber.orEmpty()) }
  var driver by rememberSaveable(vehicle) { mutableStateOf(vehicle?.driverName.orEmpty()) }
  Section("내 차") {
    Text("동승자 링크와 출발 문자에 보여요. 차를 찾기 쉽게 적어 주세요.", style = MaterialTheme.typography.bodySmall)
    if (vehicle == null) Text("저장해야 차 화면에서 출발할 수 있어요.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text("색과 차종") }, singleLine = true)
    OutlinedTextField(plate, { plate = it }, Modifier.fillMaxWidth(), label = { Text("차 번호") }, singleLine = true)
    OutlinedTextField(driver, { driver = it }, Modifier.fillMaxWidth(), label = { Text("운전자 이름") }, singleLine = true)
    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
      Button(onClick = { save(MyVehicle(description.trim(), plate.trim(), driver.trim())) }, enabled = description.isNotBlank() && plate.isNotBlank() && driver.isNotBlank()) { Text("저장") }
    }
  }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
  Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(title, style = MaterialTheme.typography.titleMedium)
      content()
    }
  }
}
