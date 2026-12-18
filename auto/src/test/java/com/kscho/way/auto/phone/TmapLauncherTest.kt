package com.kscho.way.auto.phone

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import com.kscho.way.auto.Fixtures
import com.kscho.way.auto.pickup.PickupCandidate
import com.kscho.way.data.navigation.TmapLinks
import com.kscho.way.domain.pickup.PickupPhase
import com.kscho.way.domain.pickup.PickupState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TmapLauncherTest {
  private val app = ApplicationProvider.getApplicationContext<Application>()
  private val target = TmapTarget(Fixtures.POINT.description.title, Fixtures.ALLEY)

  private fun install(packageName: String) = shadowOf(app.packageManager).installPackage(PackageInfo().apply { this.packageName = packageName })

  private fun opened(): String? = shadowOf(app).nextStartedActivity?.dataString

  @Test
  fun installed_withoutAKey_opensTheTmapScheme() {
    install("com.skt.tmap.ku")
    val launcher = TmapLauncher(app, appKey = "")

    assertTrue(launcher.installed())
    assertEquals(TmapLauncher.Opened.TMAP, launcher.open(target))
    assertEquals(TmapLinks.unofficialScheme(target.name, target.location), opened())
  }

  @Test
  fun installed_withAKey_opensTheOfficialLinkInTheBrowser() {
    install("com.skt.tmap.ku")
    shadowOf(app).checkActivities(true)
    handle(ComponentName("com.android.chrome", "com.google.android.apps.chrome.Main"), "https")

    assertEquals(TmapLauncher.Opened.TMAP, TmapLauncher(app, appKey = "test-key").open(target))
    assertEquals(TmapLinks.appRoute("test-key", target.name, target.location), opened())
  }

  @Test
  fun whenNothingTakesTheTmapLinks_tmapItselfIsOpened_notTheStore() {
    install("com.skt.tmap.ku")
    shadowOf(app).checkActivities(true)
    handle(vending, "market")
    val tmap = ComponentName("com.skt.tmap.ku", "com.skt.tmap.activity.TmapIntroActivity")
    shadowOf(app.packageManager).addActivityIfNotPresent(tmap)
    shadowOf(app.packageManager).addIntentFilterForActivity(tmap, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })

    assertEquals(TmapLauncher.Opened.APP, TmapLauncher(app, appKey = "").open(target))
    assertEquals(tmap, shadowOf(app).nextStartedActivity?.component)
  }

  @Test
  fun theOldSktPackage_countsAsInstalled() {
    install("com.skt.skaf.l001mtm091")
    assertTrue(TmapLauncher(app, appKey = "").installed())
  }

  @Test
  fun notInstalled_opensThePlayStore() {
    val launcher = TmapLauncher(app, appKey = "")

    assertEquals(false, launcher.installed())
    assertEquals(TmapLauncher.Opened.STORE, launcher.open(target))
    assertEquals("market://details?id=com.skt.tmap.ku", opened())
  }

  @Test
  fun whenTmapCanBeNeitherLinkedNorLaunched_itFallsBackToTheStore() {
    install("com.skt.tmap.ku")
    shadowOf(app).checkActivities(true)
    handle(vending, "market")

    assertEquals(TmapLauncher.Opened.STORE, TmapLauncher(app, appKey = "").open(target))
    assertEquals("market://details?id=com.skt.tmap.ku", opened())
  }

  private val vending = ComponentName("com.android.vending", "com.android.vending.AssetBrowserActivity")

  private fun handle(component: ComponentName, scheme: String) {
    shadowOf(app.packageManager).addActivityIfNotPresent(component)
    shadowOf(app.packageManager).addIntentFilterForActivity(
      component,
      IntentFilter(Intent.ACTION_VIEW).apply {
        addCategory(Intent.CATEGORY_DEFAULT)
        addDataScheme(scheme)
      },
    )
  }

  @Test
  fun target_isThePickupPointBeforeBoarding_andTheDestinationAfter() {
    val driving = PickupState("pk_1", "https://way.example/p/t", Fixtures.plan(), startedAtMillis = 0, arrivalAtMillis = 600_000)
    assertEquals(TmapTarget("신촌 XX 빌라 골목 입구 앞", Fixtures.ALLEY), TmapTarget.of(driving))

    val boarded = driving.copy(phase = PickupPhase.BOARDED)
    assertEquals(TmapTarget(Fixtures.YONSEI.name, Fixtures.YONSEI.location), TmapTarget.of(boarded))
    assertNull(TmapTarget.of(boarded.copy(plan = Fixtures.plan(destination = null))))

    val prepared = PickupCandidate.prepared(Fixtures.SEOYEON, Fixtures.VILLA, null)
    assertEquals(TmapTarget(Fixtures.VILLA.name, Fixtures.VILLA.location), TmapTarget.of(prepared))
  }
}
