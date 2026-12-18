package com.kscho.way.auto.phone

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.kscho.way.auto.pickup.PickupLocationService
import com.kscho.way.data.phone.messaging.PendingText
import com.kscho.way.data.phone.messaging.PhoneMessenger
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  private val viewModel: PhoneViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        viewModel.coordinator.state.map { it != null }.distinctUntilChanged().collect { active ->
          if (active && granted(Manifest.permission.ACCESS_FINE_LOCATION)) PickupLocationService.start(this@MainActivity)
        }
      }
    }
    setContent { PhoneApp(viewModel, ::granted, ::sendText) }
  }

  private fun granted(permission: String): Boolean =
    if (permission == Manifest.permission.POST_NOTIFICATIONS && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
      true
    } else {
      ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

  private fun sendText(text: PendingText) {
    try {
      startActivity(PhoneMessenger.composeIntent(text))
    } catch (e: ActivityNotFoundException) {
      Toast.makeText(this, "문자 앱을 찾지 못했어요", Toast.LENGTH_LONG).show()
    }
  }
}
