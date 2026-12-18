package com.kscho.way.auto.car

import androidx.car.app.Screen
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.testing.TestAppManager
import androidx.car.app.testing.TestCarContext

class HostQuota {
  private class Entry(val screen: Screen, var used: Int, var last: Template)

  private val stack = mutableListOf<Entry>()

  var peak = 0
    private set

  val used: Int
    get() = stack.sumOf { it.used }

  fun replay(sent: List<Pair<Screen, Template>>): HostQuota {
    sent.forEach { (screen, template) -> send(screen, template) }
    return this
  }

  private fun send(screen: Screen, template: Template) {
    val at = stack.indexOfFirst { it.screen === screen }
    when {
      at == -1 -> stack += Entry(screen, 1, template)
      at < stack.lastIndex -> {
        while (stack.lastIndex > at) stack.removeAt(stack.lastIndex)
        check(stack[at].last::class == template::class) { "뒤로 돌아간 화면이 다른 종류의 템플릿을 보냄: $template" }
        stack[at].last = template
      }
      else -> {
        val entry = stack[at]
        if (!isRefresh(entry.last, template)) entry.used++
        entry.last = template
      }
    }
    peak = maxOf(peak, used)
  }

  companion object {
    const val LIMIT = 5

    fun of(car: TestCarContext): HostQuota = HostQuota().replay(car.getCarService(TestAppManager::class.java).templatesReturned.map { it.first to it.second })

    @Suppress("DEPRECATION")
    fun isRefresh(previous: Template, next: Template): Boolean =
      when {
        previous is PaneTemplate && next is PaneTemplate ->
          previous.pane.isLoading || (previous.title.toString() == next.title.toString() && rowTitles(previous.pane.rows) == rowTitles(next.pane.rows))
        previous is ListTemplate && next is ListTemplate ->
          previous.isLoading ||
            (previous.title.toString() == next.title.toString() && rowTitles(previous.singleList?.items.orEmpty()) == rowTitles(next.singleList?.items.orEmpty()))
        previous is MessageTemplate && next is MessageTemplate -> previous.title.toString() == next.title.toString() && previous.message.toString() == next.message.toString()
        else -> false
      }

    private fun rowTitles(items: List<Any>): List<String> = items.map { (it as Row).title.toString() }
  }
}
