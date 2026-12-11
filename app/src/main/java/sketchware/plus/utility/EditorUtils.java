package sketchware.plus.utility;

import static sketchware.plus.utility.ThemeUtils.isDarkThemeEnabled;

import android.content.Context;
import android.graphics.Typeface;
import android.view.View;

import androidx.annotation.NonNull;

import com.google.android.material.color.MaterialColors;

import io.github.rosemoe.sora.lang.Language;
import io.github.rosemoe.sora.langs.java.JavaLanguage;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.component.EditorAutoCompletion;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula;
import mod.jbk.code.CodeEditorColorSchemes;
import mod.jbk.code.CodeEditorLanguages;
import sketchware.plus.R;

public class EditorUtils {
    EditorUtils() {
    }

    public static void applyMaterialStyleToScheme(@NonNull View contextView, @NonNull EditorColorScheme scheme) {
        var primary = MaterialColors.getColor(contextView, R.attr.colorPrimary);
        var surface = MaterialColors.getColor(contextView, R.attr.colorSurface);
        var surfaceContainer = MaterialColors.getColor(contextView, R.attr.colorSurfaceContainer);
        var surfaceContainerLow = MaterialColors.getColor(contextView, R.attr.colorSurfaceContainerLow);
        var surfaceContainerHighest = MaterialColors.getColor(contextView, R.attr.colorSurfaceContainerHighest);
        var onSurface = MaterialColors.getColor(contextView, R.attr.colorOnSurface);
        var onSurfaceVariant = MaterialColors.getColor(contextView, R.attr.colorOnSurfaceVariant);

        scheme.setColor(EditorColorScheme.KEYWORD, primary);
        scheme.setColor(EditorColorScheme.FUNCTION_NAME, primary);
        scheme.setColor(EditorColorScheme.WHOLE_BACKGROUND, surface);
        scheme.setColor(EditorColorScheme.CURRENT_LINE, surfaceContainerLow);
        scheme.setColor(EditorColorScheme.LINE_NUMBER_PANEL, surfaceContainer);
        scheme.setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, surfaceContainer);
        scheme.setColor(EditorColorScheme.LINE_DIVIDER, surfaceContainerHighest);
        scheme.setColor(EditorColorScheme.TEXT_NORMAL, onSurface);
        scheme.setColor(EditorColorScheme.SELECTION_INSERT, onSurfaceVariant);
    }

    @NonNull
    public static EditorColorScheme getMaterialStyledScheme(CodeEditor editor) {
        var scheme = editor.getColorScheme();
        applyMaterialStyleToScheme(editor, scheme);
        return scheme;
    }

    @NonNull
    public static Typeface getTypeface(Context context) {
        return Typeface.createFromAsset(context.getAssets(), "fonts/jetbrainsmono-regular.ttf");
    }

    public static void loadJavaConfig(CodeEditor editor) {
        loadConfigByLanguage(editor, new JavaLanguage(), false);
    }

    public static void loadXmlConfig(CodeEditor editor) {
        loadConfigByLanguage(editor, CodeEditorLanguages.loadTextMateLanguage(CodeEditorLanguages.SCOPE_NAME_XML), true);
    }

    public static void beginSearchModeWithFocus(CodeEditor editor) {
        editor.getSearcher().stopSearch();
        editor.beginSearchMode();
        editor.postDelayed(() -> {
            var decor = editor.getRootView();
            View searchSrcText = null;
            int resId = editor.getResources().getIdentifier("search_src_text", "id", "android");
            if (resId != 0) {
                searchSrcText = decor.findViewById(resId);
            }
            if (searchSrcText == null) {
                int appcompatResId = androidx.appcompat.R.id.search_src_text;
                searchSrcText = decor.findViewById(appcompatResId);
            }
            if (searchSrcText != null) {
                searchSrcText.requestFocus();
            }
        }, 100);
    }

    private static void loadConfigByLanguage(CodeEditor editor, Language language, boolean isTextMate) {
        if (editor == null) return;
        editor.setEditorLanguage(language);
        EditorColorScheme scheme;
        if (isDarkThemeEnabled(editor.getContext())) {
            scheme = isTextMate ?
                    CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_DRACULA) : new SchemeDarcula();
        } else {
            scheme = isTextMate ?
                    CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_GITHUB) : new EditorColorScheme();
        }
        applyMaterialStyleToScheme(editor, scheme);
        editor.setColorScheme(scheme);
        editor.setPinLineNumber(true);
        if (!(editor.getComponent(EditorAutoCompletion.class) instanceof SmartEditorAutoCompletion)) {
            editor.replaceComponent(EditorAutoCompletion.class, new SmartEditorAutoCompletion(editor));
        }
        editor.getComponent(EditorAutoCompletion.class).setMaxHeight((int) (130 * editor.getDpUnit()));
    }
}
