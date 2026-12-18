package com.kscho.way.auto.phone

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.test.core.app.ApplicationProvider
import com.kscho.way.domain.model.contact.Contact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class PickPhoneContactTest {
  private val picked = Uri.parse("content://$AUTHORITY/data/42")

  @Test
  fun localNumber_keepsDigitsOnly_andTurnsTheKoreanCountryCodeIntoZero() {
    assertEquals("01012345678", PickPhoneContact.localNumber("010-1234-5678"))
    assertEquals("01012345678", PickPhoneContact.localNumber("+82 10-1234-5678"))
    assertEquals("01012345678", PickPhoneContact.localNumber("+82 010 1234 5678"))
    assertEquals("0212345678", PickPhoneContact.localNumber("02) 1234-5678"))
  }

  @Test
  fun aFreshContract_stillHandsBackThePickedRow() {
    PickPhoneContact().createIntent(ApplicationProvider.getApplicationContext(), Unit)

    assertEquals(picked, PickPhoneContact().parseResult(Activity.RESULT_OK, Intent().setData(picked)))
    assertNull(PickPhoneContact().parseResult(Activity.RESULT_CANCELED, Intent().setData(picked)))
  }

  @Test
  fun read_turnsThePickedRowIntoAContact() {
    Robolectric.setupContentProvider(OnePhone::class.java, AUTHORITY)
    val resolver = ApplicationProvider.getApplicationContext<android.app.Application>().contentResolver

    assertEquals(Contact("c-7", "이서연", "01000001234"), PickPhoneContact.read(resolver, picked))
  }

  class OnePhone : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor =
      MatrixCursor(arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER)).apply { addRow(arrayOf<Any>(7L, "이서연", "+82 10-0000-1234")) }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
  }

  private companion object {
    const val AUTHORITY = "com.kscho.way.auto.test.contacts"
  }
}
