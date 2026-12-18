package com.kscho.way.data.phone.boarding

import com.kscho.way.domain.gateway.BoardingSensor
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

class ManualBoardingSensor : BoardingSensor {
  override val available: StateFlow<Boolean?> = MutableStateFlow(false)

  override val boardings: SharedFlow<Long> = MutableSharedFlow()
}
