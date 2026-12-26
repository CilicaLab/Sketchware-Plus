package sketchware.plus.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import sketchware.plus.R
import sketchware.plus.ui.glass.components.GlassFabMenu
import sketchware.plus.ui.glass.components.GlassFabMenuDefaults
import sketchware.plus.ui.glass.components.GlassFabMenuItem

object EventComponentGlassFabHelper {

    @JvmStatic
    fun setupGlassFab(
        composeView: ComposeView,
        onAddClick: Runnable,
        onSettingsClick: Runnable,
        actionLabel: String = "Add New"
    ) {
        composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        composeView.setContent {
            MaterialTheme {
                SketchwareGlassScope(modifier = Modifier.fillMaxSize()) {
                    LiveScreenBackdrop {
                        var expanded by remember { mutableStateOf(false) }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = 24.dp, end = 16.dp),
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            GlassFabMenu(
                                expanded = expanded,
                                onExpandedChange = { expanded = it },
                                colors = GlassFabMenuDefaults.clearColors(),
                                tintAlpha = 0f
                            ) {
                                GlassFabMenuItem(
                                    onClick = {
                                        expanded = false
                                        onAddClick.run()
                                    },
                                    text = { Text(actionLabel) },
                                    icon = { Icon(painterResource(R.drawable.ic_add_white_36dp), contentDescription = null) }
                                )

                                GlassFabMenuItem(
                                    onClick = {
                                        expanded = false
                                        onSettingsClick.run()
                                    },
                                    text = { Text("App Settings") },
                                    icon = { Icon(painterResource(R.drawable.ic_mtrl_settings), contentDescription = null) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
