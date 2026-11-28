package com.leefly.lyricbridge.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenSyncSnapshot(
    val enabled: Boolean = false,
    val status: String? = null,
)

object ScreenSyncState {
    private val mutableSnapshot = MutableStateFlow(ScreenSyncSnapshot())
    val snapshot = mutableSnapshot.asStateFlow()

    internal fun publish(enabled: Boolean, status: String?) {
        val next = ScreenSyncSnapshot(enabled, status)
        if (mutableSnapshot.value != next) mutableSnapshot.value = next
    }
}
