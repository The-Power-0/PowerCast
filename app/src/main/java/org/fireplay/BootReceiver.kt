package org.fireplay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!ReceiverPreferences.autoStart(context)) return
        // Start even before DHCP completes; the service waits for a LAN.
        ReceiverPreferences.schedule(context)
        ReceiverPreferences.requestStart(context)
    }
}
