package com.kscho.way.presentation.map.tmap

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import com.skt.tmap.TMapView

/**
 * 손가락이 지도에 닿아 있는지 알려 주는 TMapView. 핀 맞추기 화면은 손을 뗀 뒤 지도가 멈췄을 때 가운데를 읽고,
 * 주행 화면은 마지막으로 만진 때부터 잠시 뒤 다시 차를 따라간다. [interactive] 가 false 면 손길을 받지 않고 뒤로 넘긴다.
 */
@SuppressLint("ViewConstructor")
internal class WayTmapView(context: Context) : TMapView(context) {
  var interactive = true

  /** 손가락이 닿아 있는 동안 true */
  var touching = false
    private set

  /** 손가락이 닿거나 떨어질 때 부른다(화면 스레드) */
  var onTouchChanged: ((Boolean) -> Unit)? = null

  @SuppressLint("ClickableViewAccessibility")
  override fun dispatchTouchEvent(event: MotionEvent): Boolean {
    if (!interactive) return false
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> setTouching(true)
      MotionEvent.ACTION_UP,
      MotionEvent.ACTION_CANCEL -> setTouching(false)
    }
    return super.dispatchTouchEvent(event)
  }

  private fun setTouching(down: Boolean) {
    touching = down
    onTouchChanged?.invoke(down)
  }
}
