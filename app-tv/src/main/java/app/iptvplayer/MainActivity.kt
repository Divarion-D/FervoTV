package app.iptvplayer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import app.iptvplayer.web.DesignActivity

/** Stable launcher component for upgrades; the packaged WebView owns the UI and back stack. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, DesignActivity::class.java).putExtras(intent))
        finish()
    }
}
