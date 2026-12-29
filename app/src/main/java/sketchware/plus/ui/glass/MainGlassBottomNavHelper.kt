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
import sketchware.plus.ui.glass.components.GlassFloatingToolbarDefaults
import sketchware.plus.ui.glass.components.GlassHorizontalFloatingToolbar
import sketchware.plus.ui.glass.components.GlassToolbarItem

fun interface OnGlassTabSelectedListener {
    fun onTabSelected(tabIndex: Int)
}

object MainGlassBottomNavHelper {

    @JvmStatic
    @JvmOverloads
    fun setupMainGlassUi(
        composeView: ComposeView,
        selectedTab: Int,
        listener: OnGlassTabSelectedListener,
        onFabPrimaryClick: Runnable,
        onFabSecondaryClick: Runnable? = null
    ) {
        composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        composeView.setContent {
            MaterialTheme {
                SketchwareGlassScope(modifier = Modifier.fillMaxSize()) {
                    LiveScreenBackdrop {
                        var expanded by remember { mutableStateOf(false) }

                        // 1. Bottom Navigation Bar at BottomCenter
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = 16.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            GlassHorizontalFloatingToolbar(
                                showFab = false,
                                onFabClick = {},
                                colors = GlassFloatingToolbarDefaults.colors(
                                    toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    toolbarContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fabContainerColor = MaterialTheme.colorScheme.primary,
                                    fabContentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                tintAlpha = 0.35f,
                                recenter = true
                            ) {
                                GlassToolbarItem(
                                    selected = selectedTab == 0,
                                    onClick = { listener.onTabSelected(0) },
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedContentColor = MaterialTheme.colorScheme.onPrimary
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_mtrl_list),
                                        contentDescription = "Projects"
                                    )
                                }

                                GlassToolbarItem(
                                    selected = selectedTab == 1,
                                    onClick = { listener.onTabSelected(1) },
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedContentColor = MaterialTheme.colorScheme.onPrimary
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_mtrl_search),
                                        contentDescription = "Explore"
                                    )
                                }
                            }
                        }

                        // 2. Glass FAB Menu at BottomEnd
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = 96.dp, end = 16.dp),
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            GlassFabMenu(
                                expanded = expanded,
                                onExpandedChange = { expanded = it },
                                colors = GlassFabMenuDefaults.clearColors(),
                                tintAlpha = 0f
                            ) {
                                if (selectedTab == 0) {
                                    GlassFabMenuItem(
                                        onClick = {
                                            expanded = false
                                            onFabPrimaryClick.run()
                                        },
                                        text = { Text("New Project") },
                                        icon = { Icon(painterResource(R.drawable.ic_mtrl_add), contentDescription = null) }
                                    )
                                    if (onFabSecondaryClick != null) {
                                        GlassFabMenuItem(
                                            onClick = {
                                                expanded = false
                                                onFabSecondaryClick.run()
                                            },
                                            text = { Text("App Settings") },
                                            icon = { Icon(painterResource(R.drawable.ic_mtrl_settings), contentDescription = null) }
                                        )
                                    }
                                } else {
                                    GlassFabMenuItem(
                                        onClick = {
                                            expanded = false
                                            onFabPrimaryClick.run()
                                        },
                                        text = { Text("Upload Pack") },
                                        icon = { Icon(painterResource(R.drawable.ic_add_white_24dp), contentDescription = null) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
