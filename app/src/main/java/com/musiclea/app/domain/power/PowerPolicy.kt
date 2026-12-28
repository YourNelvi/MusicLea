package com.musiclea.app.domain.power

/**
 * Tells whether the phone is charging, for the "only while charging" setting.
 */
fun interface PowerPolicy {
    /** Returns true when the phone is plugged in and charging. */
    fun isCharging(): Boolean
}
