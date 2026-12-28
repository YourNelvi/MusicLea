package com.musiclea.app.platform

import android.content.Context
import android.os.BatteryManager
import com.musiclea.app.domain.power.PowerPolicy

/** Reads the battery state from Android's [BatteryManager]. */
class AndroidPowerPolicy(context: Context) : PowerPolicy {

    private val battery =
        context.applicationContext.getSystemService(BatteryManager::class.java)

    override fun isCharging(): Boolean = battery?.isCharging ?: true
}
