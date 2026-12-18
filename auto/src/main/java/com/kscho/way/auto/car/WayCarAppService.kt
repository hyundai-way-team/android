package com.kscho.way.auto.car

import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import com.kscho.way.auto.R
import com.kscho.way.auto.WayAutoApp

class WayCarAppService : CarAppService() {
  override fun createHostValidator(): HostValidator =
    if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
      HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    } else {
      HostValidator.Builder(applicationContext).addAllowedHosts(R.array.hosts_allowlist).build()
    }

  override fun onCreateSession(): Session = WayCarSession((application as WayAutoApp).graph.car)
}
