package sketchware.plus.activities.editor.view;

import android.os.Bundle;

import androidx.annotation.Nullable;

import com.besome.sketch.lib.base.BaseAppCompatActivity;

import a.a.a.Lx;
import mod.hey.studios.code.SrcCodeEditor;
import mod.hey.studios.util.Helper;
import sketchware.plus.databinding.ActivityCodeViewerBinding;
import sketchware.plus.utility.EditorUtils;
import sketchware.plus.utility.UI;

public class CodeViewerActivity extends BaseAppCompatActivity {

    public static final String SCHEME_XML = "xml";
    public static final String SCHEME_JAVA = "java";

    private ActivityCodeViewerBinding binding;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        enableEdgeToEdgeNoContrast();
        super.onCreate(savedInstanceState);

        binding = ActivityCodeViewerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        var rawCode = getIntent().getStringExtra("code");
        var scheme = getIntent().getStringExtra("scheme");
        var scId = getIntent().getStringExtra("sc_id");

        String code = rawCode;
        if (SCHEME_XML.equals(scheme) && code != null && !code.trim().isEmpty()) {
            String formatted = SrcCodeEditor.prettifyXml(code, 4, getIntent());
            if (formatted != null && !formatted.trim().isEmpty()) {
                code = formatted;
            }
        }

        binding.toolbar.setNavigationOnClickListener(Helper.getBackPressedClickListener(this));
        binding.toolbar.setSubtitle(scId);

        binding.editor.setTypefaceText(EditorUtils.getTypeface(this));
        binding.editor.setTextSize(14);
        binding.editor.setText(Lx.j(code, false));
        binding.editor.setEditable(false);
        binding.editor.setWordwrap(false);
        loadColorScheme(scheme);

        if (SCHEME_JAVA.equals(scheme) && scId != null && !scId.isEmpty()) {
            boolean directJavaEnabled = getSharedPreferences("P12", MODE_PRIVATE)
                    .getBoolean("PREF_DIRECT_JAVA_EDITING_ENABLED", false);
            if (directJavaEnabled) {
                binding.toolbar.getMenu().add(android.view.Menu.NONE, 1, android.view.Menu.NONE, "Edit Code")
                        .setIcon(androidx.appcompat.content.res.AppCompatResources.getDrawable(this, sketchware.plus.R.drawable.ic_mtrl_edit))
                        .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);
                binding.toolbar.setOnMenuItemClickListener(item -> {
                    if (item.getItemId() == 1) {
                        var editIntent = new android.content.Intent(this, SrcCodeEditor.class);
                        editIntent.putExtra("title", getIntent().hasExtra("title") ? getIntent().getStringExtra("title") : "Event Code");
                        editIntent.putExtra("sc_id", scId);
                        editIntent.putExtra(SrcCodeEditor.FLAG_DIRECT_JAVA_EVENT, true);
                        editIntent.putExtra(SrcCodeEditor.EXTRA_INITIAL_CONTENT, rawCode != null ? rawCode : "");
                        if (getIntent().hasExtra(SrcCodeEditor.EXTRA_EVENT_KEY)) {
                            editIntent.putExtra(SrcCodeEditor.EXTRA_EVENT_KEY, getIntent().getStringExtra(SrcCodeEditor.EXTRA_EVENT_KEY));
                        }
                        if (getIntent().hasExtra(SrcCodeEditor.EXTRA_JAVA_NAME)) {
                            editIntent.putExtra(SrcCodeEditor.EXTRA_JAVA_NAME, getIntent().getStringExtra(SrcCodeEditor.EXTRA_JAVA_NAME));
                        }
                        if (getIntent().hasExtra("activity_name")) {
                            editIntent.putExtra("activity_name", getIntent().getStringExtra("activity_name"));
                        }
                        startActivity(editIntent);
                        finish();
                        return true;
                    }
                    return false;
                });
            }
        }

        UI.addSystemWindowInsetToPadding(binding.appBarLayout, true, true, true, false);
        UI.addSystemWindowInsetToMargin(binding.editor, true, false, true, true);
    }

    private void loadColorScheme(String scheme) {
        if (scheme.equals(SCHEME_XML)) {
            EditorUtils.loadXmlConfig(binding.editor);
        } else {
            EditorUtils.loadJavaConfig(binding.editor);
        }
    }
}