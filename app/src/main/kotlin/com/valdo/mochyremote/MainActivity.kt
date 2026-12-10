package com.valdo.mochyremote

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.valdo.mochyremote.ui.PairScreen
import com.valdo.mochyremote.ui.PlayerScreen
import com.valdo.mochyremote.ui.RemoteTheme

class MainActivity : ComponentActivity() {
    private val remote get() = (application as RemoteApp).remote

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // a dedicated screen on a stand: never dims, and nothing of android's own chrome shows unless swiped in
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setShowWhenLocked(true)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent {
            RemoteTheme {
                val state by remote.state.collectAsState()
                if (state.pcs.isEmpty() || state.adding) {
                    // adding one more computer can be called off; the very first one can't
                    PairScreen(remote, onCancel = if (state.pcs.isEmpty()) null else remote::stopAdding)
                } else {
                    PlayerScreen(remote, state)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        remote.resume()
    }

    override fun onStop() {
        remote.pause()
        super.onStop()
    }

    // the play, pause and skip keys of a tv remote, a keyboard or headphones steer the music without moving the focus
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val paired = remote.state.value.pc != null && !remote.state.value.adding
        if (paired && event.repeatCount == 0) {
            when (keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> remote.toggle()
                KeyEvent.KEYCODE_MEDIA_PLAY -> if (remote.state.value.now?.playing != true) remote.toggle()
                KeyEvent.KEYCODE_MEDIA_PAUSE -> if (remote.state.value.now?.playing == true) remote.toggle()
                KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> remote.next()
                KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_REWIND -> remote.previous()
                else -> return super.onKeyDown(keyCode, event)
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // the bars come back after a dialog or the keyboard, so they're tucked away again each time the remote has focus
        if (hasFocus) WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
    }
}
