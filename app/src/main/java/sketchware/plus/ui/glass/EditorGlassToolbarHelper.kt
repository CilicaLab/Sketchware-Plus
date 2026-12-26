package sketchware.plus.ui.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import sketchware.plus.R
import sketchware.plus.ui.glass.components.GlassIconButton

object EditorGlassToolbarHelper {

    @JvmStatic
    fun setupEditorToolbar(
        composeView: ComposeView,
        onUndo: Runnable,
        onRedo: Runnable,
        onSave: Runnable
    ) {
        composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        composeView.setContent {
            MaterialTheme {
                SketchwareGlassScope(modifier = Modifier.fillMaxSize()) {
                    LiveScreenBackdrop {
                        val group = rememberGlassGroup(mergeRadius = 16.dp)

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = 24.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GlassIconButton(
                                    onClick = { onUndo.run() },
                                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    tintAlpha = 0f,
                                    group = group
                                ) {
                                    Icon(painterResource(R.drawable.ic_mtrl_undo), contentDescription = "Undo")
                                }

                                GlassIconButton(
                                    onClick = { onRedo.run() },
                                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    tintAlpha = 0f,
                                    group = group
                                ) {
                                    Icon(painterResource(R.drawable.ic_mtrl_redo), contentDescription = "Redo")
                                }

                                GlassIconButton(
                                    onClick = { onSave.run() },
                                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    tintAlpha = 0f,
                                    group = group
                                ) {
                                    Icon(painterResource(R.drawable.ic_mtrl_save), contentDescription = "Save")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
