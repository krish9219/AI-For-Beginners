package com.pocketreo.app

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.pocketreo.app.ui.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/**
 * Runs the real app (MainActivity, ViewModel, demo pet) on the JVM and saves a screenshot of every screen to
 * build/shots/. This is the visual check used before release, and it fails if any screen crashes.
 */
class ScreensTest {
    open class Base(private val onboarded: Boolean, private val dark: Int) {
        private val compose = createAndroidComposeRule<MainActivity>()
        @get:Rule val chain: RuleChain = RuleChain.outerRule(object : TestRule {
            override fun apply(base: Statement, d: Description) = object : Statement() {
                override fun evaluate() {
                    ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("reo", Context.MODE_PRIVATE).edit()
                        .clear().putBoolean("onboarded", onboarded).putString("owner", "Aravind").putString("partner", "Mira")
                        .putInt("dark", dark).commit()
                    base.evaluate()
                }
            }
        }).around(compose)

        private fun pump(ms: Long) {
            compose.mainClock.autoAdvance = false
            var left = ms
            while (left > 0) { val step = minOf(left, 50); compose.mainClock.advanceTimeBy(step); ShadowLooper.idleMainLooper(step, TimeUnit.MILLISECONDS); left -= step }
        }
        private fun shot(name: String) { pump(400); com.github.takahirom.roborazzi.captureScreenRoboImage("build/shots/$name.png") }
        private fun tap(text: String, sub: Boolean = false) {
            val byText = compose.onAllNodesWithText(text, substring = sub, useUnmergedTree = true)
            val node = if (byText.fetchSemanticsNodes().isNotEmpty()) byText.onFirst() else compose.onAllNodesWithContentDescription(text, useUnmergedTree = true).onFirst()
            val rootH = compose.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().boundsInRoot.height
            repeat(6) {
                val b = node.fetchSemanticsNode().boundsInRoot
                if (b.center.y > rootH * 0.82f) { compose.onAllNodes(isRoot()).onFirst().performTouchInput { swipeUp(startY = bottom * 0.75f, endY = bottom * 0.35f, durationMillis = 250) }; pump(700) }
                else if (b.center.y < rootH * 0.1f) { compose.onAllNodes(isRoot()).onFirst().performTouchInput { swipeDown(startY = bottom * 0.3f, endY = bottom * 0.7f, durationMillis = 250) }; pump(700) }
            }
            pump(200)
            node.performClick()
            pump(900)
        }
        private fun scrollDown() { compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + bottom * 0.15f, durationMillis = 300) }; pump(800) }

        fun tour(prefix: String) {
            pump(3500)
            shot("${prefix}01_home")
            scrollDown(); shot("${prefix}02_home_scrolled")
            tap("Demo pet"); pump(1200); shot("${prefix}02b_demo_controls")
            compose.onAllNodesWithText("Wanna play?", useUnmergedTree = true).onFirst().performClick(); pump(1500)
            compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; pump(2500)
            shot("${prefix}02c_message_popup")
            tap("Chat"); pump(800); shot("${prefix}03_chat")
            tap("Miss you"); pump(1500); shot("${prefix}03b_chat_sending")
            pump(9000); shot("${prefix}03c_chat_reply")
            tap("Faces"); pump(800); shot("${prefix}04_faces")
            tap("Excited"); pump(1200); shot("${prefix}05_face_sheet")
            compose.onAllNodesWithText("Wear this face", useUnmergedTree = true).onFirst().performClick(); pump(1500)
            shot("${prefix}05b_face_worn")
            tap("My Reo"); pump(800); shot("${prefix}06_my_reo")
            scrollDown(); shot("${prefix}07_my_reo_scrolled")
        }

        private fun vm() = lateinitVm
        private lateinit var lateinitVm: com.pocketreo.app.core.ReoViewModel
        private fun go(route: String) { compose.activityRule.scenario.onActivity { lateinitVm = androidx.lifecycle.ViewModelProvider(it)[com.pocketreo.app.core.ReoViewModel::class.java]; lateinitVm.navigateTo.value = route }; pump(1200) }
        private fun back() { compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; pump(900) }

        fun deep() {
            pump(3500)
            go("power"); shot("10_power")
            back(); go("update"); pump(2500); shot("11_update_offer")
            vm().demo?.controls?.setCharger(true); pump(4500); shot("12_update_ready")
            vm().startUpdate(); pump(6000); shot("13_update_progress")
            pump(40000); shot("14_update_done")
            vm().clearOta()
            back(); go("about"); shot("15_about")
            back(); go("help"); shot("16_help")
            back(); go("dev"); shot("17_developer")
            go("log"); shot("18_protocol_log")
            back(); back(); go("connect"); shot("19_connect")
            back(); go("find"); pump(3500); shot("20_find")
            vm().ring(); pump(2500); shot("21_find_ringing")
            vm().stopRing(); pump(800)
        }

        /** A shorter tour for each translation: finds tabs by their translated labels and opens deep screens by route. */
        fun localeTour(lang: String) {
            val s = { id: Int -> compose.activity.getString(id) }
            val p = "lang_${lang}_"
            pump(3500)
            shot("${p}01_home")
            tap(s(R.string.tab_chat)); pump(800); shot("${p}02_chat")
            tap(s(R.string.chat_info_cd)); pump(1200); shot("${p}03_chat_how"); back()
            tap(s(R.string.tab_faces)); pump(800); shot("${p}04_faces")
            tap(s(R.string.tab_my_reo)); pump(800); shot("${p}05_my_reo")
            scrollDown(); shot("${p}06_my_reo_2")
            scrollDown(); shot("${p}07_my_reo_3")
            go("power"); shot("${p}08_power")
            back(); go("update"); pump(2500); shot("${p}09_update")
            back(); go("help"); shot("${p}10_help")
            back(); go("nfc"); shot("${p}11_nfc")
            back(); go("about"); shot("${p}12_about")
            back(); go("lang"); shot("${p}13_language")
            back(); go("find"); pump(3500); shot("${p}14_find")
        }

        fun onboarding() {
            pump(1500)
            shot("00a_onboard_1")
            tap("Next"); pump(800); shot("00b_onboard_2")
            tap("Next"); pump(800); shot("00c_onboard_3")
            tap("Next"); pump(800); shot("00d_onboard_4")
            tap("Let's set up"); pump(800); shot("00e_setup")
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class MainScreensTest : ScreensTest.Base(true, 1) { @Test fun tourLight() = tour("") }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class DarkScreensTest : ScreensTest.Base(true, 2) { @Test fun tourDark() = tour("dark_") }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class DeepScreensTest : ScreensTest.Base(true, 1) { @Test fun updatesAndMore() = deep() }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class OnboardingScreensTest : ScreensTest.Base(false, 1) { @Test fun onboard() = onboarding() }

// One screen tour per translation (Robolectric locale qualifier → real fonts, line heights and, for Urdu, right-to-left).
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "hi-w393dp-h852dp-xhdpi")
class HindiScreensTest : ScreensTest.Base(true, 1) { @Test fun tour() = localeTour("hi") }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "mr-w393dp-h852dp-xhdpi")
class MarathiScreensTest : ScreensTest.Base(true, 1) { @Test fun tour() = localeTour("mr") }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "bn-w393dp-h852dp-xhdpi")
class BengaliScreensTest : ScreensTest.Base(true, 1) { @Test fun tour() = localeTour("bn") }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "pa-w393dp-h852dp-xhdpi")
class PunjabiScreensTest : ScreensTest.Base(true, 1) { @Test fun tour() = localeTour("pa") }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "gu-w393dp-h852dp-xhdpi")
class GujaratiScreensTest : ScreensTest.Base(true, 1) { @Test fun tour() = localeTour("gu") }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "ta-w393dp-h852dp-xhdpi")
class TamilScreensTest : ScreensTest.Base(true, 1) { @Test fun tour() = localeTour("ta") }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "te-w393dp-h852dp-xhdpi")
class TeluguScreensTest : ScreensTest.Base(true, 1) { @Test fun tour() = localeTour("te") }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "kn-w393dp-h852dp-xhdpi")
class KannadaScreensTest : ScreensTest.Base(true, 1) { @Test fun tour() = localeTour("kn") }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "ml-w393dp-h852dp-xhdpi")
class MalayalamScreensTest : ScreensTest.Base(true, 1) { @Test fun tour() = localeTour("ml") }
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "ur-ldrtl-w393dp-h852dp-xhdpi")
class UrduScreensTest : ScreensTest.Base(true, 1) { @Test fun tour() = localeTour("ur") }
