package com.example.jalanterus.data.fake

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** DEMO/TEST ONLY. Controllable time shared by the fake backend and stand-in room (SOS-06: no TTL exists, advancing time must change nothing). */
class FakeClock(startMs: Long = 0L) {
    private val _nowMs = MutableStateFlow(startMs)
    val nowMs: StateFlow<Long> = _nowMs.asStateFlow()

    fun now(): Long = _nowMs.value
    fun advanceBy(ms: Long) { _nowMs.value += ms }
    fun advance10Min() = advanceBy(10 * 60_000L)
    fun advance3h() = advanceBy(3 * 60 * 60_000L)
}
