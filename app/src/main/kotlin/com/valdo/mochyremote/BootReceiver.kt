package com.valdo.mochyremote

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.valdo.mochyremote.link.RemoteStore

// this phone is a dedicated screen: once it has started, the remote opens by itself. Android only lets an app open
// from the background like this when it holds "display over other apps", which is granted over adb at install
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!RemoteStore(context).openOnBoot) return
        val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(open) }
    }
}
