package app.iptvplayer

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.shadows.ShadowWindowManagerGlobal

/** Native-graphics Robolectric starts in touch mode, including television qualifiers. */
class RemoteInputModeRule(private val remote: (Description) -> Boolean = { true }) : TestRule {
    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val previous = ShadowWindowManagerGlobal.getInTouchMode()
            val keyboard = remote(description)
            val log = File("build/f30-checkpoints/input-mode.txt").apply { parentFile.mkdirs() }
            try {
                // Configure the window before Activity launch; never assign focus to a target.
                if (keyboard) instrumentation.setInTouchMode(false)
                log.appendText("${description.methodName} previousTouch=$previous keyboard=$keyboard configuredTouch=${ShadowWindowManagerGlobal.getInTouchMode()}\n")
                base.evaluate()
            } finally {
                instrumentation.setInTouchMode(previous)
                log.appendText("${description.methodName} restoredTouch=${ShadowWindowManagerGlobal.getInTouchMode()}\n")
            }
        }
    }
}
