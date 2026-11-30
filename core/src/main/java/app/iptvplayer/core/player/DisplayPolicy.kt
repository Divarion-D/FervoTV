package app.iptvplayer.core.player

import android.os.Build
import android.view.Display
import android.view.Window

/** Persist dimensions/rate, never the mode ID which may change after reboot or hotplug. */
data class DisplayChoice(val id: Int, val width: Int, val height: Int, val hz: Float) {
    val key: String get() = "${width}x${height}@$hz"
}

object DisplayPolicy {
    @Suppress("DEPRECATION")
    fun supported(window: Window?): List<DisplayChoice> =
        if (Build.VERSION.SDK_INT < 23 || window == null) emptyList()
        else modes(window.decorView.display ?: window.windowManager.defaultDisplay)

    private fun modes(display: Display): List<DisplayChoice> =
        if (Build.VERSION.SDK_INT < 23) emptyList()
        else display.supportedModes.map { DisplayChoice(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate) }
            .distinctBy { it.key }

    fun select(choices: List<DisplayChoice>, key: String): DisplayChoice? =
        choices.takeIf { it.size > 1 }?.firstOrNull { it.key == key }
}

/** Own only this window's preference; never overwrite a newer owner's preference on detach. */
internal class DisplayModeRequest(private val window: Window?) {
    private var previous: Int? = null
    private var applied: Int? = null

    fun apply(key: String): Boolean {
        val target = DisplayPolicy.select(DisplayPolicy.supported(window), key) ?: return false
        if (Build.VERSION.SDK_INT < 23 || window == null) return false
        val attrs = window.attributes
        if (attrs.preferredDisplayModeId == target.id) return false
        if (previous == null) previous = attrs.preferredDisplayModeId
        attrs.preferredDisplayModeId = target.id
        window.attributes = attrs
        applied = target.id
        return true
    }

    fun restore() {
        if (Build.VERSION.SDK_INT >= 23 && window != null && previous != null) {
            val attrs = window.attributes
            if (attrs.preferredDisplayModeId == applied) {
                attrs.preferredDisplayModeId = previous!!
                window.attributes = attrs
            }
        }
        previous = null
        applied = null
    }
}
