package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.cenanaec.ui.components.CenaDestructiveButton
import org.cenanaec.ui.components.CenaPrimaryButton
import org.cenanaec.ui.components.CenaSecondaryButton
import org.cenanaec.ui.theme.CenaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Exercises real Compose semantics and callbacks on Android for each shared button variant. */
class CenaButtonsTest {
    @get:Rule
    val compose = createComposeRule()

    /** Writes a real-device gallery of all enabled/disabled variants for pull-request visual review. */
    @Test
    fun captureButtonGallery() {
        compose.setContent {
            CenaTheme {
                Surface {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Reusable buttons", style = CenaTheme.typography.screenHeader)
                        CenaPrimaryButton("Save changes", {}, Modifier.fillMaxWidth())
                        CenaSecondaryButton("Cancel", {}, Modifier.fillMaxWidth())
                        CenaDestructiveButton("Delete event", {}, Modifier.fillMaxWidth())
                        Text("Disabled", style = CenaTheme.typography.screenHeader)
                        CenaPrimaryButton("Save changes", {}, Modifier.fillMaxWidth(), enabled = false)
                        CenaSecondaryButton("Cancel", {}, Modifier.fillMaxWidth(), enabled = false)
                        CenaDestructiveButton("Delete event", {}, Modifier.fillMaxWidth(), enabled = false)
                    }
                }
            }
        }
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.getExternalFilesDir(null), "chu-25-buttons.png")
        file.outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /** Verifies each enabled button exposes its text and invokes only its own callback once. */
    @Test
    fun enabledActionsInvokeTheirOwnCallbacks() {
        val counts = IntArray(3)
        compose.setContent {
            CenaTheme {
                Column {
                    CenaPrimaryButton("Save", { counts[0]++ })
                    CenaSecondaryButton("Cancel", { counts[1]++ })
                    CenaDestructiveButton("Delete event", { counts[2]++ })
                }
            }
        }
        listOf("Save", "Cancel", "Delete event").forEachIndexed { index, label ->
            compose.onNodeWithText(label).assertIsEnabled().performClick()
            compose.runOnIdle { assertEquals(1, counts[index]) }
        }
        compose.runOnIdle { assertEquals(listOf(1, 1, 1), counts.toList()) }
    }

    /** Verifies all disabled variants suppress activation and respond to hoisted enabled changes. */
    @Test
    fun disabledActionsIgnoreClicksAndCanBeEnabledByCaller() {
        val enabled = mutableStateOf(false)
        var count = 0
        compose.setContent {
            CenaTheme {
                Column {
                    CenaPrimaryButton("Save", { count++ }, enabled = enabled.value)
                    CenaSecondaryButton("Cancel", { count++ }, enabled = enabled.value)
                    CenaDestructiveButton("Delete", { count++ }, enabled = enabled.value)
                }
            }
        }
        listOf("Save", "Cancel", "Delete").forEach {
            compose.onNodeWithText(it).assertIsNotEnabled().performClick()
        }
        compose.runOnIdle {
            assertEquals(0, count)
            enabled.value = true
        }
        listOf("Save", "Cancel", "Delete").forEach {
            compose.onNodeWithText(it).assertIsEnabled().performClick()
        }
        compose.runOnIdle { assertEquals(3, count) }
    }

    /** Verifies long labels at double font scale grow beyond the baseline instead of clipping. */
    @Test
    fun largeLabelsGrowBeyondMinimumHeight() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                CenaTheme {
                    Surface {
                        Column(Modifier.width(240.dp)) {
                            CenaPrimaryButton("Save all event changes", {})
                            CenaSecondaryButton("Discard all event changes", {})
                            CenaDestructiveButton("Permanently delete this event", {})
                        }
                    }
                }
            }
        }
        listOf("Save all event changes", "Discard all event changes", "Permanently delete this event").forEach {
            compose.onNodeWithText(it).assertHeightIsAtLeast(60.dp)
        }
    }
}
