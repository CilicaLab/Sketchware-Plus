package sketchware.plus.ui.glass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import sketchware.plus.ui.glass.components.GlassButtonSize
import sketchware.plus.ui.glass.components.GlassMenuItem
import sketchware.plus.ui.glass.components.GlassSplitButton
import sketchware.plus.ui.glass.components.GlassSplitButtonDefaults

object DesignRunGlassSplitButtonHelper {

    @JvmStatic
    @JvmOverloads
    fun setupRunGlassSplitButton(
        composeView: ComposeView,
        onRunClick: Runnable,
        onBuildSettingsClick: Runnable,
        onCleanTempClick: Runnable,
        onShowCompileErrorClick: Runnable,
        onShowSrcCodeClick: Runnable,
        onInstallApkClick: Runnable? = null,
        onShowSignaturesClick: Runnable? = null,
        label: String = "Run",
        iconRes: Int = R.drawable.ic_mtrl_run
    ) {
        composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        composeView.setContent {
            MaterialTheme {
                SketchwareGlassScope(modifier = Modifier.wrapContentSize()) {
                    LiveScreenBackdrop(modifier = Modifier.wrapContentSize()) {
                        var expanded by remember { mutableStateOf(false) }

                        Box(
                            modifier = Modifier.wrapContentSize(),
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AnimatedVisibility(
                                    visible = expanded,
                                    enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                                    exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .wrapContentSize()
                                            .padding(bottom = 4.dp),
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        GlassMenuItem(
                                            onClick = {
                                                expanded = false
                                                onBuildSettingsClick.run()
                                            },
                                            text = { Text("Build Settings") },
                                            icon = { Icon(painterResource(R.drawable.ic_mtrl_settings), contentDescription = null) }
                                        )

                                        GlassMenuItem(
                                            onClick = {
                                                expanded = false
                                                onShowSrcCodeClick.run()
                                            },
                                            text = { Text("Show source code") },
                                            icon = { Icon(painterResource(R.drawable.ic_mtrl_code), contentDescription = null) }
                                        )

                                        GlassMenuItem(
                                            onClick = {
                                                expanded = false
                                                onShowCompileErrorClick.run()
                                            },
                                            text = { Text("Show last compile error") },
                                            icon = { Icon(painterResource(R.drawable.ic_mtrl_bug_report), contentDescription = null) }
                                        )

                                        GlassMenuItem(
                                            onClick = {
                                                expanded = false
                                                onCleanTempClick.run()
                                            },
                                            text = { Text("Clean temporary files") },
                                            icon = { Icon(painterResource(R.drawable.ic_mtrl_delete), contentDescription = null) }
                                        )

                                        if (onInstallApkClick != null) {
                                            GlassMenuItem(
                                                onClick = {
                                                    expanded = false
                                                    onInstallApkClick.run()
                                                },
                                                text = { Text("Install last built APK") },
                                                icon = { Icon(painterResource(R.drawable.ic_mtrl_apk_install), contentDescription = null) }
                                            )
                                        }

                                        if (onShowSignaturesClick != null) {
                                            GlassMenuItem(
                                                onClick = {
                                                    expanded = false
                                                    onShowSignaturesClick.run()
                                                },
                                                text = { Text("Show Apk signatures") },
                                                icon = { Icon(painterResource(R.drawable.ic_mtrl_key), contentDescription = null) }
                                            )
                                        }
                                    }
                                }

                                GlassSplitButton(
                                    onLeadingClick = {
                                        expanded = false
                                        onRunClick.run()
                                    },
                                    checked = expanded,
                                    onCheckedChange = { expanded = it },
                                    size = GlassButtonSize.Small,
                                    colors = GlassSplitButtonDefaults.primaryColors(),
                                    tintAlpha = 0.35f,
                                    leadingContent = {
                                        Icon(
                                            painter = painterResource(iconRes),
                                            contentDescription = label
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(label)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
