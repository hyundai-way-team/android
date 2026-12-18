package com.kscho.way.auto.phone

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.result.contract.ActivityResultContract
import com.kscho.way.domain.model.contact.Contact

class PickPhoneContact : ActivityResultContract<Unit, Uri?>() {
  override fun createIntent(context: Context, input: Unit): Intent = Intent(Intent.ACTION_PICK).setType(Phone.CONTENT_TYPE)

  override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data?.takeIf { resultCode == Activity.RESULT_OK }

  companion object {
    fun read(resolver: ContentResolver, uri: Uri): Contact? =
      runCatching {
          resolver.query(uri, arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use { c ->
            if (!c.moveToFirst()) return@use null
            val phone = c.getString(c.getColumnIndexOrThrow(Phone.NUMBER)).orEmpty().let(::localNumber)
            if (phone.isEmpty()) return@use null
            Contact(
              id = "c-" + c.getLong(c.getColumnIndexOrThrow(Phone.CONTACT_ID)),
              name = c.getString(c.getColumnIndexOrThrow(Phone.DISPLAY_NAME)).orEmpty().ifBlank { phone },
              phone = phone,
            )
          }
        }
        .getOrNull()

    fun localNumber(raw: String): String {
      val digits = raw.filter { it.isDigit() || it == '+' }
      return if (digits.startsWith("+82")) "0" + digits.removePrefix("+82").trimStart('0') else digits.filter(Char::isDigit)
    }
  }
}
