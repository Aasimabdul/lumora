package com.simbuild.lumora

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simbuild.lumora.core.settings.AppSettings
import com.simbuild.lumora.core.settings.ChargingEndBehavior
import com.simbuild.lumora.core.theme.CustomTheme
import com.simbuild.lumora.core.theme.StyleCycle
import com.simbuild.lumora.core.theme.StyleSwipe
import com.simbuild.lumora.core.theme.SwipeDirection
import com.simbuild.lumora.core.theme.ThemeCatalog
import kotlinx.coroutines.flow.Flow
import com.simbuild.lumora.ui.NotificationPreviewCard
import com.simbuild.lumora.ui.clock.ThemeSurface
import com.simbuild.lumora.ui.clock.rememberBattery
import com.simbuild.lumora.ui.clock.rememberClockFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen standby clock. An app-level screen: it does not replace the system lock screen
 * or a manufacturer Always-On Display.
 *
 * The screen is kept on with FLAG_KEEP_SCREEN_ON (a window flag, not a wake lock) only while
 * this activity is visible. Tap anywhere to reveal the controls (previous / next style and Exit); Back
 * also exits. Swiping left or right across the clock steps to the next / previous style; the controls
 * and a TalkBack custom action do the same for people who cannot or do not want to swipe.
 */
class StandbyActivity : ComponentActivity() {
    private val app get() = application as LumoraApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Display cutouts exist only on API 28+; older devices have nothing to configure.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        setContent { StandbyScreen(onExit = { finish() }) }
    }

    override fun onStart() {
        super.onStart()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()
        app.refreshNotificationAccess()
        app.previewController.setStandbyVisible(true)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onStop() {
        // Leaving standby discards any visible preview and stops showing new ones.
        app.previewController.setStandbyVisible(false)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        showSystemBars()
        super.onStop()
    }

    private fun hideSystemBars() {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun showSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
    }

    @Composable
    private fun StandbyScreen(onExit: () -> Unit) {
        val settingsFlow: Flow<AppSettings?> = app.settingsRepository.settings
        val loaded by settingsFlow.collectAsStateWithLifecycle(initialValue = null)
        val customThemes by app.settingsRepository.customThemes
            .collectAsStateWithLifecycle(initialValue = emptyList<CustomTheme>())
        val preview by app.previewController.state.collectAsStateWithLifecycle()
        val settings = loaded
        if (settings == null) {
            // Wait for the stored settings so the wrong theme is never flashed on a dark room's screen.
            Box(Modifier.fillMaxSize().background(Color.Black))
            return
        }
        StandbyContent(settings, customThemes, preview, onExit)
    }

    @Composable
    private fun StandbyContent(
        settings: AppSettings,
        customThemes: List<CustomTheme>,
        preview: com.simbuild.lumora.core.notifications.PreviewState,
        onExit: () -> Unit,
    ) {
        val frame = rememberClockFrame(settings)
        var showExit by remember { mutableStateOf(false) }
        // Bumped on every style change so the controls stay visible while the user is using them.
        var controlsTick by remember { mutableIntStateOf(0) }
        var styleChanges by remember { mutableIntStateOf(0) }
        var styleLabel by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()

        fun styleName(id: String): String =
            customThemes.firstOrNull { it.id == id }?.name ?: ThemeCatalog.resolveOrDefault(id).displayName

        // The step is computed inside the settings transaction, so quick repeated presses never start from a stale style.
        val styleIds = StyleCycle.ids(customThemes.map { it.id })
        val changeStyle: (Int) -> Unit = { delta ->
            styleChanges++
            controlsTick++
            scope.launch {
                app.settingsRepository.update { s ->
                    StyleCycle.step(styleIds, s.themeId, delta)?.let { s.copy(themeId = it) } ?: s
                }
            }
        }
        val latestChangeStyle by rememberUpdatedState(changeStyle)

        // Name of the style just switched to, shown for a moment (and announced by screen readers).
        LaunchedEffect(styleChanges, settings.themeId) {
            if (styleChanges > 0) {
                styleLabel = styleName(settings.themeId)
                delay(2_500)
                styleLabel = null
            }
        }

        // The controls hide themselves again after a few seconds.
        LaunchedEffect(showExit, controlsTick) {
            if (showExit) {
                delay(5_000)
                showExit = false
            }
        }

        // Optional charging automation: leave standby when the charger is unplugged.
        val battery by rememberBattery()
        val latestSettings by rememberUpdatedState(settings)
        var wasPluggedIn by remember { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(battery.isPluggedIn) {
            val before = wasPluggedIn
            wasPluggedIn = battery.isPluggedIn
            val s = latestSettings
            if (before == true && !battery.isPluggedIn && s.chargingAutomation && s.chargingEnd == ChargingEndBehavior.EXIT) {
                onExit()
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    // Only a long, mostly horizontal drag counts (see StyleSwipe); taps still reach clickable below.
                    var dx = 0f
                    var dy = 0f
                    detectDragGestures(
                        onDragStart = { dx = 0f; dy = 0f },
                        onDrag = { change, amount ->
                            change.consume()
                            dx += amount.x
                            dy += amount.y
                        },
                        onDragEnd = {
                            val min = StyleSwipe.minDistancePx(size.width.toFloat(), density)
                            when (StyleSwipe.direction(dx, dy, min)) {
                                SwipeDirection.NEXT -> latestChangeStyle(1)
                                SwipeDirection.PREVIOUS -> latestChangeStyle(-1)
                                SwipeDirection.NONE -> Unit
                            }
                        },
                    )
                }
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Next clock style") { latestChangeStyle(1); true },
                        CustomAccessibilityAction("Previous clock style") { latestChangeStyle(-1); true },
                    )
                }
                .clickable(onClickLabel = "Show or hide clock controls") { showExit = !showExit },
        ) {
            ThemeSurface(settings.themeId, frame, customThemes, Modifier.fillMaxSize())
            NotificationPreviewCard(
                state = preview,
                modifier = Modifier.align(Alignment.TopCenter).padding(16.dp),
            )
            styleLabel?.let { name ->
                Text(
                    name,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 48.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .background(Color(0x99000000), RoundedCornerShape(50))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (showExit) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(24.dp)
                        .widthIn(max = 480.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        styleName(settings.themeId),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .background(Color(0x99000000), RoundedCornerShape(50))
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { changeStyle(-1) }, modifier = Modifier.weight(1f)) { Text("Previous style") }
                        FilledTonalButton(onClick = { changeStyle(1) }, modifier = Modifier.weight(1f)) { Text("Next style") }
                    }
                    Button(onClick = onExit) { Text("Exit standby") }
                }
            }
        }
    }
}
