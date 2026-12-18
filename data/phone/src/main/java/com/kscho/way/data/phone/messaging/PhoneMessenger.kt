package com.kscho.way.data.phone.messaging

import android.content.Intent
import android.net.Uri
import com.kscho.way.data.sms.PickupTexts
import com.kscho.way.domain.gateway.PassengerMessenger
import com.kscho.way.domain.model.contact.Contact
import com.kscho.way.domain.model.message.PassengerText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PendingText(val to: Contact, val body: String)

interface TextNotifier {
  fun show(text: PendingText)

  fun clear()
}

class PhoneMessenger(
  private val notifier: TextNotifier,
  private val log: (String) -> Unit = {},
) : PassengerMessenger {
  private val _pending = MutableStateFlow<PendingText?>(null)
  val pending: StateFlow<PendingText?> = _pending.asStateFlow()

  override suspend fun send(to: Contact, text: PassengerText) {
    val body = PickupTexts.of(text)
    when (text) {
      is PassengerText.Departure -> {
        val pending = PendingText(to, body)
        _pending.value = pending
        notifier.show(pending)
      }
      is PassengerText.EtaChanged,
      is PassengerText.ArrivingSoon -> log("문자 대신 동승자 웹 알림 → ${to.callName}(${to.maskedPhone})\n$body")
    }
  }

  fun clear() {
    _pending.value = null
    notifier.clear()
  }

  companion object {
    private const val SMS_SCHEME = "smsto"
    private const val SMS_BODY = "sms_body"

    fun composeIntent(text: PendingText): Intent =
      Intent(Intent.ACTION_SENDTO, Uri.fromParts(SMS_SCHEME, text.to.phone.filter { it.isDigit() || it == '+' }, null))
        .putExtra(SMS_BODY, text.body)
        .putExtra(Intent.EXTRA_TEXT, text.body)
  }
}
