package com.valdo.mochyremote

import android.app.Application
import com.valdo.mochyremote.link.Remote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

// one remote for the whole app, alive as long as the process is
class RemoteApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val remote: Remote by lazy { Remote(this, scope) }
}
