package mod.hey.studios.code;

import static sketchware.plus.utility.GsonUtils.getGson;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Pair;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.content.res.AppCompatResources;

import com.besome.sketch.lib.base.BaseAppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import io.github.rosemoe.sora.event.ContentChangeEvent;
import sketchware.plus.editor.SyntaxCheckingManager;

import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;

import a.a.a.Lx;
import a.a.a.Fx;
import a.a.a.jC;
import a.a.a.yq;
import sketchware.plus.xml.ManifestEdits;
import sketchware.plus.xml.ManifestMerge;
import com.besome.sketch.beans.ProjectFileBean;
import io.github.rosemoe.sora.langs.java.JavaLanguage;
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.component.EditorAutoCompletion;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula;
import io.github.rosemoe.sora.widget.schemes.SchemeEclipse;
import io.github.rosemoe.sora.widget.schemes.SchemeGitHub;
import io.github.rosemoe.sora.widget.schemes.SchemeNotepadXX;
import io.github.rosemoe.sora.widget.schemes.SchemeVS2019;
import mod.hey.studios.project.ProjectSettings;
import mod.hey.studios.util.Helper;
import mod.jbk.code.CodeEditorColorSchemes;
import mod.jbk.code.CodeEditorLanguages;
import sketchware.plus.ai.DirectJavaClassManager;
import sketchware.plus.ai.EventBlockCodeMerger;
import sketchware.plus.R;
import sketchware.plus.activities.preview.LayoutPreviewActivity;
import sketchware.plus.ai.SkAssistantDialog;
import sketchware.plus.databinding.CodeEditorHsBinding;
import sketchware.plus.utility.EditorUtils;
import sketchware.plus.utility.FileUtil;
import sketchware.plus.utility.SketchwareUtil;
import sketchware.plus.utility.ThemeUtils;
import sketchware.plus.utility.UI;

public class SrcCodeEditor extends BaseAppCompatActivity implements SkAssistantDialog.CodeEditorProvider {
    @Override
    public String getCodeText() {
        return binding.editor.getText().toString();
    }

    @Override
    public void setCodeText(String code) {
        if (editProjectManifest) {
            binding.editor.setText(code);
            return;
        }
        String newCodeText = code;
        String currentText = getCodeText();
        if (currentText != null && !currentText.isEmpty()) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\s*package\\s+[\\w.]+;?)", java.util.regex.Pattern.MULTILINE).matcher(currentText);
            if (m.find()) {
                String matchedGroup = m.group(1);
                String pkgHeader = matchedGroup != null ? matchedGroup.trim() : "";
                if (!pkgHeader.isEmpty() && newCodeText != null && !java.util.regex.Pattern.compile("^\\s*package\\s+[\\w.]+;?", java.util.regex.Pattern.MULTILINE).matcher(newCodeText).find()) {
                    newCodeText = pkgHeader + "\n\n" + newCodeText.trim();
                }
            }
        }
        beforeContent = newCodeText;
        binding.editor.setText(newCodeText);
        if (directJavaClass) {
            save();
        } else if (fromAndroidManifest) {
            save();
        } else {
            String contentPath = getIntent().getStringExtra("content");
            if (contentPath != null) {
                FileUtil.writeFile(contentPath, newCodeText);
            }
        }
        SketchwareUtil.toast("Applied changes to code editor");
    }

    @Override
    public String getFileName() {
        return getIntent().getStringExtra("title");
    }

    public static final String FLAG_FROM_ANDROID_MANIFEST = "from_android_manifest";
    public static final String FLAG_EDIT_PROJECT_MANIFEST = "edit_project_manifest";
    public static final String FLAG_DIRECT_JAVA_CLASS = "direct_java_class";
    public static final String FLAG_DIRECT_JAVA_EVENT = "direct_java_event";
    public static final String EXTRA_INITIAL_CONTENT = "initial_content";
    public static final String EXTRA_AUTO_BASE_CONTENT = "auto_base_content";
    public static final String EXTRA_EVENT_KEY = "event_key";
    public static final String EXTRA_JAVA_NAME = "java_name";
    public static final String EXTRA_RESULT_CODE = "result_code";
    public static final List<Pair<String, Class<? extends EditorColorScheme>>> KNOWN_COLOR_SCHEMES = List.of(
            new Pair<>("Default", EditorColorScheme.class),
            new Pair<>("GitHub (Sora)", SchemeGitHub.class),
            new Pair<>("Eclipse", SchemeEclipse.class),
            new Pair<>("Darcula (Sora)", SchemeDarcula.class),
            new Pair<>("VS2019", SchemeVS2019.class),
            new Pair<>("NotepadXX", SchemeNotepadXX.class),
            new Pair<>("Dracula", TextMateColorScheme.class),
            new Pair<>("Monokai", TextMateColorScheme.class),
            new Pair<>("Solarized Dark", TextMateColorScheme.class),
            new Pair<>("One Dark", TextMateColorScheme.class),
            new Pair<>("Nord", TextMateColorScheme.class)
    );
    public static SharedPreferences pref;
    public static int languageId;
    private String beforeContent = "";
    private CodeEditorHsBinding binding;
    private boolean fromAndroidManifest;
    private boolean editProjectManifest;
    private boolean directJavaClass;
    private boolean directJavaEvent;
    private SyntaxCheckingManager diagnosticsManager;
    private List<SyntaxCheckingManager.Issue> currentIssues = new ArrayList<>();
    private String manifestBaseline;
    private String manifestSnapshot;
    private String generatedManifest;
    private String scId;
    private String activityName;

    public static void loadCESettings(Context c, CodeEditor ed, String prefix) {
        loadCESettings(c, ed, prefix, false);
    }

    public static void loadCESettings(Context c, CodeEditor ed, String prefix, boolean loadTheme) {
        pref = c.getSharedPreferences("hsce", Activity.MODE_PRIVATE);

        int text_size = pref.getInt(prefix + "_ts", 12);
        int theme = pref.getInt(prefix + "_theme", 3);
        boolean word_wrap = pref.getBoolean(prefix + "_ww", false);
        boolean auto_c = pref.getBoolean(prefix + "_ac", true);
        boolean auto_complete_symbol_pairs = pref.getBoolean(prefix + "_acsp", true);

        if (loadTheme) selectTheme(ed, theme);
        ed.setTextSize(text_size);
        ed.setWordwrap(word_wrap);
        ed.getProps().symbolPairAutoCompletion = auto_complete_symbol_pairs;
        if (!(ed.getComponent(EditorAutoCompletion.class) instanceof sketchware.plus.utility.SmartEditorAutoCompletion)) {
            ed.replaceComponent(EditorAutoCompletion.class, new sketchware.plus.utility.SmartEditorAutoCompletion(ed));
        }
        EditorAutoCompletion ac = ed.getComponent(EditorAutoCompletion.class);
        ac.setEnabled(auto_c);
        ac.setMaxHeight((int) (130 * ed.getDpUnit()));
    }

    public static void selectTheme(CodeEditor ed, int which) {
        boolean isTextMate = ed.getEditorLanguage() instanceof TextMateLanguage;
        EditorColorScheme scheme;
        if (isTextMate) {
            scheme = switch (which) {
                case 1 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_GITHUB);
                case 2 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_GITHUB);
                case 3 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_DRACULA);
                case 4 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_ONE_DARK);
                case 5 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_GITHUB);
                case 6 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_DRACULA);
                case 7 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_MONOKAI);
                case 8 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_SOLARIZED_DARK);
                case 9 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_ONE_DARK);
                case 10 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_NORD);
                default -> ThemeUtils.isDarkThemeEnabled(ed.getContext()) ?
                        CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_DRACULA) :
                        CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_GITHUB);
            };
        } else {
            scheme = switch (which) {
                case 0 -> new EditorColorScheme();
                case 1 -> new SchemeGitHub();
                case 2 -> new SchemeEclipse();
                case 3 -> new SchemeDarcula();
                case 4 -> new SchemeVS2019();
                case 5 -> new SchemeNotepadXX();
                case 6 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_DRACULA);
                case 7 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_MONOKAI);
                case 8 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_SOLARIZED_DARK);
                case 9 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_ONE_DARK);
                case 10 -> CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_NORD);
                default -> which >= 6 ?
                        CodeEditorColorSchemes.loadTextMateColorScheme(CodeEditorColorSchemes.THEME_DRACULA) :
                        new SchemeDarcula();
            };
        }
        ed.setColorScheme(scheme);
    }

    public static void selectLanguage(CodeEditor ed, int which) {
        int theme = pref != null ? pref.getInt("act_theme", 3) : 3;
        switch (which) {
            default:
            case 0:
                ed.setEditorLanguage(new JavaLanguage());
                languageId = 0;
                selectTheme(ed, theme);
                break;

            case 1:
                ed.setEditorLanguage(CodeEditorLanguages.loadTextMateLanguage(CodeEditorLanguages.SCOPE_NAME_KOTLIN));
                languageId = 1;
                selectTheme(ed, theme);
                break;

            case 2:
                ed.setEditorLanguage(CodeEditorLanguages.loadTextMateLanguage(CodeEditorLanguages.SCOPE_NAME_XML));
                languageId = 2;
                selectTheme(ed, theme);
                break;
        }
    }

    public static String prettifyXml(String xml, int indentAmount, Intent extras) {
        if (xml == null || xml.trim().isEmpty()) return xml;

        try {
            if (xml.contains("<!DOCTYPE")) return null;
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document document = builder.parse(new InputSource(
                    new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))));
            document.normalize();

            XPath xPath = XPathFactory.newInstance().newXPath();
            NodeList nodeList = (NodeList) xPath.evaluate(
                    "//text()[normalize-space()='']", document, XPathConstants.NODESET);
            for (int i = 0; i < nodeList.getLength(); ++i) {
                Node node = nodeList.item(i);
                node.getParentNode().removeChild(node);
            }

            Transformer transformer = TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount",
                    String.valueOf(indentAmount));

            boolean omitXmlDecl = extras != null && extras.hasExtra("disableHeader");
            if (omitXmlDecl) {
                transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            }

            StringWriter writer = new StringWriter();
            transformer.transform(new DOMSource(document), new StreamResult(writer));
            String result = writer.toString();

            if (!omitXmlDecl && result.startsWith("<?xml")) {
                int endOfDecl = result.indexOf("?>");
                if (endOfDecl != -1 && endOfDecl + 2 < result.length()
                        && result.charAt(endOfDecl + 2) != '\n') {
                    result = result.substring(0, endOfDecl + 2) + "\n"
                            + result.substring(endOfDecl + 2);
                }
            }

            String[] lines = result.split("\n");
            StringBuilder formatted = new StringBuilder();
            for (String line : lines) {
                String trimmed = line.trim();

                if (trimmed.startsWith("<") && !trimmed.startsWith("<?")
                        && !trimmed.startsWith("<!") && trimmed.contains(" ")
                        && !trimmed.startsWith("</")) {

                    int indentBase = line.indexOf('<');
                    String baseIndent = " ".repeat(Math.max(0, indentBase));
                    String attrIndent = baseIndent + "    "; // 4-space attribute indent

                    boolean selfClosing = trimmed.endsWith("/>");
                    int tagEnd = trimmed.indexOf(' ');

                    if (tagEnd > 0) {
                        String tagName = trimmed.substring(1, tagEnd);
                        String attrPart = trimmed.substring(tagEnd + 1)
                                .replaceAll("/?>$", "").trim();
                        String[] attrs = attrPart.split("\\s+(?=[^=]+\\=)");

                        formatted.append(baseIndent).append("<").append(tagName).append("\n");
                        for (String attr : attrs) {
                            formatted.append(attrIndent).append(attr.trim()).append("\n");
                        }

                        int lastNewline = formatted.lastIndexOf("\n");
                        if (lastNewline != -1) {
                            formatted.delete(lastNewline, formatted.length());
                        }

                        formatted.append(selfClosing ? " />" : ">").append("\n");
                    } else {
                        formatted.append(line).append("\n");
                    }
                } else {
                    formatted.append(line).append("\n");
                }
            }

            return formatted.toString().trim();

        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Adds a specified amount of tabs.
     */
    public static void a(StringBuilder code, int tabAmount) {
        for (int i = 0; i < tabAmount; ++i) {
            code.append('\t');
        }
    }

    public static void showSwitchThemeDialog(Activity activity, CodeEditor codeEditor, DialogInterface.OnClickListener listener) {
        int selectedThemeIndex = pref != null ? pref.getInt("act_theme", 3) : 3;
        String[] themeItems = KNOWN_COLOR_SCHEMES.stream()
                .map(pair -> pair.first)
                .toArray(String[]::new);
        new MaterialAlertDialogBuilder(activity)
                .setTitle("Select Theme")
                .setSingleChoiceItems(themeItems, selectedThemeIndex, listener)
                .setNegativeButton(R.string.common_word_cancel, null)
                .show();
    }

    public static void showSwitchLanguageDialog(Activity activity, CodeEditor codeEditor, DialogInterface.OnClickListener listener) {
        CharSequence[] languagesList = {
                "Java",
                "Kotlin",
                "XML"
        };

        new MaterialAlertDialogBuilder(activity)
                .setTitle("Select Language")
                .setSingleChoiceItems(languagesList, languageId, listener)
                .setNegativeButton(R.string.common_word_cancel, null)
                .show();
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        enableEdgeToEdgeNoContrast();
        super.onCreate(savedInstanceState);

        binding = CodeEditorHsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (beforeContent.equals(binding.editor.getText().toString())) {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                } else {
                    MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(SrcCodeEditor.this);
                    dialog.setIcon(R.drawable.ic_warning_96dp);
                    dialog.setTitle(Helper.getResString(R.string.common_word_warning));
                    dialog.setMessage(Helper.getResString(R.string.src_code_editor_unsaved_changes_dialog_warning_message));

                    dialog.setPositiveButton(Helper.getResString(R.string.common_word_exit), (v, which) -> {
                        v.dismiss();
                        finish();
                    });
                    dialog.setNegativeButton(Helper.getResString(R.string.common_word_cancel), null);
                    dialog.show();
                }
            }
        });

        fromAndroidManifest = getIntent().getBooleanExtra(FLAG_FROM_ANDROID_MANIFEST, false);
        editProjectManifest = getIntent().getBooleanExtra(FLAG_EDIT_PROJECT_MANIFEST, false);
        directJavaClass = getIntent().getBooleanExtra(FLAG_DIRECT_JAVA_CLASS, false);
        directJavaEvent = getIntent().getBooleanExtra(FLAG_DIRECT_JAVA_EVENT, false);
        String title = getIntent().getStringExtra("title");
        scId = getIntent().getStringExtra("sc_id");
        activityName = getIntent().getStringExtra("activity_name");

        binding.editor.setTypefaceText(EditorUtils.getTypeface(this));
        binding.editor.setTextSize(16);

        if (directJavaClass || directJavaEvent) {
            String initFilePath = getIntent().getStringExtra("initial_content_file");
            String initial;
            if (initFilePath != null && FileUtil.isExistFile(initFilePath)) {
                initial = FileUtil.readFile(initFilePath);
                FileUtil.deleteFile(initFilePath);
            } else {
                initial = getIntent().getStringExtra(EXTRA_INITIAL_CONTENT);
            }
            beforeContent = initial != null ? initial : "";
        } else if (fromAndroidManifest) {
            String filePath = FileUtil.getExternalStorageDir() + "/.sketchware/data/" + scId + "/Injection/androidmanifest/activities_components.json";
            if (FileUtil.isExistFile(filePath)) {
                ArrayList<HashMap<String, Object>> arrayList = getGson()
                        .fromJson(FileUtil.readFile(filePath), Helper.TYPE_MAP_LIST);
                for (int i = 0; i < arrayList.size(); i++) {
                    if (arrayList.get(i).get("name").equals(activityName)) {
                        beforeContent = (String) arrayList.get(i).get("value");
                    }
                }
            }
        }

        if (!fromAndroidManifest && !editProjectManifest && !directJavaClass && !directJavaEvent)
            beforeContent = FileUtil.readFile(getIntent().getStringExtra("content"));
        binding.editor.setText(beforeContent);

        loadCESettings(this, binding.editor, "act", false);

        String lowerTitle = title != null ? title.toLowerCase() : "";
        if (directJavaClass || directJavaEvent || lowerTitle.endsWith(".java")) {
            selectLanguage(binding.editor, 0);
        } else if (lowerTitle.endsWith(".kt") || lowerTitle.endsWith(".kotlin")) {
            selectLanguage(binding.editor, 1);
        } else if (lowerTitle.endsWith(".xml") || lowerTitle.contains("manifest") || editProjectManifest || fromAndroidManifest) {
            selectLanguage(binding.editor, 2);
        } else {
            selectLanguage(binding.editor, 0);
        }

        if (languageId >= 0) {
            diagnosticsManager = new SyntaxCheckingManager(
                    binding.editor,
                    languageId,
                    directJavaEvent,
                    (issues, errorCount, warningCount) -> {
                        currentIssues = issues;
                        String langLabel = languageId == 1 ? "Kotlin" : (languageId == 2 ? "XML" : "Java");
                        if (errorCount == 0 && warningCount == 0) {
                            binding.diagnosticsText.setText(langLabel + " • No syntax errors");
                            binding.diagnosticsText.setTextColor(ThemeUtils.getColor(this, R.attr.colorPrimary));
                        } else {
                            StringBuilder sb = new StringBuilder(langLabel).append(" • ");
                            if (errorCount > 0) sb.append(errorCount).append(errorCount == 1 ? " error" : " errors");
                            if (errorCount > 0 && warningCount > 0) sb.append(", ");
                            if (warningCount > 0) sb.append(warningCount).append(warningCount == 1 ? " warning" : " warnings");
                            sb.append(" • Tap to view");
                            binding.diagnosticsText.setText(sb.toString());
                            binding.diagnosticsText.setTextColor(ThemeUtils.getColor(this,
                                    errorCount > 0 ? R.attr.colorError : R.attr.colorPrimary));
                        }
                    }
            );
            binding.diagnosticsBar.setVisibility(View.VISIBLE);
            binding.diagnosticsBar.setOnClickListener(v -> showDiagnosticsDialog());
            binding.editor.subscribeAlways(ContentChangeEvent.class, event -> {
                binding.editor.setDiagnostics(null);
                if (diagnosticsManager != null) diagnosticsManager.scheduleCheck(400);
            });
            diagnosticsManager.scheduleCheck(150);
        } else {
            binding.diagnosticsBar.setVisibility(View.GONE);
        }

        loadToolbar();

        UI.addSystemWindowInsetToPadding(binding.getRoot(), true, true, true, true);
        if (editProjectManifest) openProjectManifest();
    }

    private void openProjectManifest() {
        binding.editor.setEditable(false);
        k();
        new Thread(() -> {
            try {
                String generated = new yq(getApplicationContext(), scId).getGeneratedManifest();
                ManifestMerge.validate(generated);
                String snapshot = ManifestEdits.read(scId);
                String source;
                try {
                    source = ManifestEdits.apply(snapshot, generated);
                } catch (Exception conflict) {
                    ManifestEdits saved = ManifestEdits.decode(snapshot);
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        displayManifest(snapshot, saved.baseline, generated, saved.edited);
                        new MaterialAlertDialogBuilder(this).setTitle("Review saved manifest edits")
                                .setMessage(conflict.getMessage() + "\n\nYou are viewing the last saved XML. Undo the conflicting edit and save to merge again.")
                                .setPositiveButton(android.R.string.ok, null).show();
                    });
                    return;
                }
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) displayManifest(snapshot, generated, generated, source);
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    h();
                    new MaterialAlertDialogBuilder(this).setTitle("Could not open manifest")
                            .setMessage(error.getMessage()).setPositiveButton(android.R.string.ok, null)
                            .setOnDismissListener(d -> finish()).show();
                });
            }
        }).start();
    }

    private void displayManifest(String snapshot, String baseline, String generated, String source) {
        manifestSnapshot = snapshot;
        manifestBaseline = baseline;
        generatedManifest = generated;
        String contentToDisplay = source;
        String formatted = prettifyXml(source, 4, getIntent());
        if (formatted != null && !formatted.trim().isEmpty()) {
            contentToDisplay = formatted;
        }
        beforeContent = contentToDisplay;
        binding.editor.setText(contentToDisplay);
        binding.editor.setEditable(true);
        h();
    }

    public boolean isProjectManifest(String project) {
        return editProjectManifest && project != null && project.equals(scId);
    }

    public void saveProjectManifestText(String edited) throws Exception {
        if (manifestBaseline == null) throw new IllegalStateException("The project manifest is still loading.");
        String merged = ManifestMerge.merge(manifestBaseline, edited, generatedManifest);
        String formattedMerged = prettifyXml(merged, 4, getIntent());
        if (formattedMerged != null && !formattedMerged.trim().isEmpty()) {
            merged = formattedMerged;
        }
        manifestSnapshot = ManifestEdits.save(scId, manifestSnapshot, generatedManifest, merged);
        manifestBaseline = generatedManifest;
        beforeContent = merged;
        if (!getCodeText().equals(merged)) binding.editor.setText(merged);
    }

    private void showDiagnosticsDialog() {
        if (currentIssues == null || currentIssues.isEmpty()) {
            SketchwareUtil.toast("No syntax errors found");
            return;
        }

        android.widget.ScrollView scrollView = new android.widget.ScrollView(this);
        android.widget.LinearLayout listContainer = new android.widget.LinearLayout(this);
        listContainer.setOrientation(android.widget.LinearLayout.VERTICAL);
        int paddingPx = (int) (16 * getResources().getDisplayMetrics().density);
        int gapPx = (int) (8 * getResources().getDisplayMetrics().density);
        listContainer.setPadding(paddingPx, gapPx, paddingPx, paddingPx);
        scrollView.addView(listContainer);

        final androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Syntax Diagnostics (" + currentIssues.size() + ")")
                .setView(scrollView)
                .setPositiveButton(android.R.string.ok, null)
                .create();

        for (SyntaxCheckingManager.Issue issue : currentIssues) {
            com.google.android.material.card.MaterialCardView card = new com.google.android.material.card.MaterialCardView(this);
            card.setCardElevation(0);
            card.setStrokeWidth((int) (1 * getResources().getDisplayMetrics().density));
            card.setStrokeColor(ThemeUtils.getColor(this, R.attr.colorOutlineVariant));
            card.setRadius(12 * getResources().getDisplayMetrics().density);
            card.setClickable(true);
            card.setFocusable(true);

            android.widget.LinearLayout itemLayout = new android.widget.LinearLayout(this);
            itemLayout.setOrientation(android.widget.LinearLayout.VERTICAL);
            itemLayout.setPadding(paddingPx, (int) (12 * getResources().getDisplayMetrics().density), paddingPx, (int) (12 * getResources().getDisplayMetrics().density));

            android.widget.LinearLayout headerLayout = new android.widget.LinearLayout(this);
            headerLayout.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            headerLayout.setGravity(android.view.Gravity.CENTER_VERTICAL);

            android.widget.TextView badge = new android.widget.TextView(this);
            badge.setText(issue.isError ? "ERROR" : "WARNING");
            badge.setTextSize(11);
            badge.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            badge.setTextColor(ThemeUtils.getColor(this, issue.isError ? R.attr.colorOnError : R.attr.colorOnTertiaryContainer));
            badge.setBackgroundColor(ThemeUtils.getColor(this, issue.isError ? R.attr.colorError : R.attr.colorTertiaryContainer));
            badge.setPadding((int) (6 * getResources().getDisplayMetrics().density), (int) (2 * getResources().getDisplayMetrics().density), (int) (6 * getResources().getDisplayMetrics().density), (int) (2 * getResources().getDisplayMetrics().density));

            android.widget.TextView locationText = new android.widget.TextView(this);
            locationText.setText("  Line " + issue.line + ", Col " + issue.column);
            locationText.setTextSize(13);
            locationText.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            locationText.setTextColor(ThemeUtils.getColor(this, R.attr.colorOnSurface));

            headerLayout.addView(badge);
            headerLayout.addView(locationText);

            android.widget.TextView messageText = new android.widget.TextView(this);
            messageText.setText(issue.message);
            messageText.setTextSize(14);
            messageText.setTextColor(ThemeUtils.getColor(this, R.attr.colorOnSurfaceVariant));
            messageText.setPadding(0, (int) (6 * getResources().getDisplayMetrics().density), 0, 0);

            android.widget.TextView hintText = new android.widget.TextView(this);
            hintText.setText("Tap to jump to line " + issue.line);
            hintText.setTextSize(11);
            hintText.setTextColor(ThemeUtils.getColor(this, R.attr.colorPrimary));
            hintText.setPadding(0, (int) (4 * getResources().getDisplayMetrics().density), 0, 0);

            itemLayout.addView(headerLayout);
            itemLayout.addView(messageText);
            itemLayout.addView(hintText);
            card.addView(itemLayout);

            card.setOnClickListener(v -> {
                dialog.dismiss();
                int targetLine = Math.max(0, issue.line - 1);
                int targetCol = Math.max(0, issue.column - 1);
                try {
                    binding.editor.setSelection(targetLine, targetCol, true);
                } catch (Exception ignored) {
                }
                SketchwareUtil.toast("Jumped to Line " + issue.line);
            });

            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(0, 0, 0, gapPx);
            listContainer.addView(card, lp);
        }

        dialog.show();
    }

    @Override
    public void onDestroy() {
        if (diagnosticsManager != null) {
            diagnosticsManager.destroy();
        }
        super.onDestroy();
    }

    public void save() {
        if (directJavaEvent) {
            beforeContent = binding.editor.getText().toString();
            Intent resultIntent = new Intent();
            resultIntent.putExtra(EXTRA_RESULT_CODE, beforeContent);
            setResult(Activity.RESULT_OK, resultIntent);
            SketchwareUtil.toast("Saved");
            finish();
            return;
        }
        if (directJavaClass) {
            beforeContent = binding.editor.getText().toString();
            String className = getIntent().getStringExtra("title");
            if (scId != null && className != null) {
                String baseFilePath = getIntent().getStringExtra("auto_base_content_file");
                String autoBase;
                if (baseFilePath != null && FileUtil.isExistFile(baseFilePath)) {
                    autoBase = FileUtil.readFile(baseFilePath);
                    FileUtil.deleteFile(baseFilePath);
                } else {
                    autoBase = getIntent().getStringExtra(EXTRA_AUTO_BASE_CONTENT);
                }
                DirectJavaClassManager.setCustomClass(scId, className, beforeContent, autoBase);
                DirectJavaClassManager.syncInitializeLogicBlocks(this, scId, className, beforeContent);
            }
            SketchwareUtil.toast("Saved");
            return;
        }
        if (editProjectManifest) {
            if (manifestBaseline == null) return;
            try {
                String edited = getCodeText();
                saveProjectManifestText(edited);
                SketchwareUtil.toast("Saved");
            } catch (Exception error) {
                new MaterialAlertDialogBuilder(this).setTitle("Manifest edits could not be saved")
                        .setMessage(error.getMessage()).setPositiveButton(android.R.string.ok, null).show();
            }
            return;
        }
        beforeContent = binding.editor.getText().toString();

        if (fromAndroidManifest) {
            String filePath = FileUtil.getExternalStorageDir() + "/.sketchware/data/" + scId + "/Injection/androidmanifest/activities_components.json";
            if (FileUtil.isExistFile(filePath)) {
                ArrayList<HashMap<String, Object>> activitiesComponents = getGson()
                        .fromJson(FileUtil.readFile(filePath), Helper.TYPE_MAP_LIST);
                for (int i = 0; i < activitiesComponents.size(); i++) {
                    if (activitiesComponents.get(i).get("name").equals(activityName)) {
                        activitiesComponents.get(i).put("value", beforeContent);
                        FileUtil.writeFile(filePath, getGson().toJson(activitiesComponents));
                        SketchwareUtil.toast("Saved");
                        return;
                    }
                }
                HashMap<String, Object> map = new HashMap<>();
                map.put("name", activityName);
                map.put("value", beforeContent);
                activitiesComponents.add(map);
                FileUtil.writeFile(filePath, getGson().toJson(activitiesComponents));
            } else {
                ArrayList<HashMap<String, Object>> arrayList = new ArrayList<>();
                HashMap<String, Object> map = new HashMap<>();
                map.put("name", activityName);
                map.put("value", beforeContent);
                arrayList.add(map);
                FileUtil.writeFile(filePath, getGson().toJson(arrayList));
            }
        } else FileUtil.writeFile(getIntent().getStringExtra("content"), beforeContent);

        SketchwareUtil.toast("Saved");
    }

    public static String normalizeEventKey(String javaName, String eventKey) {
        if (eventKey == null) return "";
        String key = eventKey;
        if (javaName != null && !javaName.isEmpty()) {
            if (key.startsWith(javaName + "_")) {
                key = key.substring(javaName.length() + 1);
            } else if (javaName.endsWith(".java")) {
                String prefix = javaName.substring(0, javaName.length() - 5) + "_";
                if (key.startsWith(prefix)) {
                    key = key.substring(prefix.length());
                }
            }
        }
        return key;
    }

    private void saveEventJavaCode(String scId, String javaName, String rawEventKey, String newJavaCode) {
        String tag = "SketchwarePlus_EventMerge";
        String normalizedKey = normalizeEventKey(javaName, rawEventKey);
        String eventId = getIntent().getStringExtra("event_id");
        String eventName = getIntent().getStringExtra("event_name");
        String fallbackKey = (eventId != null && eventName != null) ? (eventId + "_" + eventName) : null;

        android.util.Log.d(tag, "saveEventJavaCode START: scId=" + scId + ", javaName=" + javaName + ", rawEventKey=" + rawEventKey + ", normalizedKey=" + normalizedKey + ", fallbackKey=" + fallbackKey + ", codeLength=" + (newJavaCode != null ? newJavaCode.length() : 0));
        try {
            ArrayList<com.besome.sketch.beans.BlockBean> currentBlocks = a.a.a.jC.a(scId).a(javaName, normalizedKey);
            if ((currentBlocks == null || currentBlocks.isEmpty()) && fallbackKey != null && !fallbackKey.equals(normalizedKey)) {
                currentBlocks = a.a.a.jC.a(scId).a(javaName, fallbackKey);
            }
            if ((currentBlocks == null || currentBlocks.isEmpty()) && rawEventKey != null && !rawEventKey.equals(normalizedKey)) {
                currentBlocks = a.a.a.jC.a(scId).a(javaName, rawEventKey);
            }
            if (currentBlocks == null) currentBlocks = new ArrayList<>();

            android.util.Log.d(tag, "saveEventJavaCode: currentBlocks count=" + currentBlocks.size());

            a.a.a.yq yq = new a.a.a.yq(getApplicationContext(), scId);
            yq.a(a.a.a.jC.c(scId), a.a.a.jC.b(scId), a.a.a.jC.a(scId));

            String actName = javaName.endsWith(".java") ? javaName.substring(0, javaName.length() - 5) : javaName;
            boolean isFragment = actName.toLowerCase().endsWith("fragment") || (actName.toLowerCase().contains("fragment") && !actName.toLowerCase().endsWith("activity"));
            mod.hey.studios.project.ProjectSettings ps = new mod.hey.studios.project.ProjectSettings(scId);
            boolean isVb = mod.hey.studios.project.ProjectSettings.SETTING_GENERIC_VALUE_TRUE.equals(
                    ps.getValue(mod.hey.studios.project.ProjectSettings.SETTING_ENABLE_VIEWBINDING, "false")
            );

            List<EventBlockCodeMerger.BlockSegment> segments = EventBlockCodeMerger.extractSegments(
                    currentBlocks, actName, yq.N, isVb, isFragment
            );
            String previousEventCode = new Fx(actName, yq.N, currentBlocks, isVb).a();
            android.util.Log.d(tag, "saveEventJavaCode: extracted segments count=" + segments.size());

            ArrayList<com.besome.sketch.beans.BlockBean> mergedBlocks = EventBlockCodeMerger.mergeEditedJavaWithBlocks(
                    segments, newJavaCode, 10, scId, javaName, null
            );
            android.util.Log.d(tag, "saveEventJavaCode: mergedBlocks count=" + mergedBlocks.size());

            if (normalizedKey != null && !normalizedKey.isEmpty()) {
                a.a.a.jC.a(scId).a(javaName, normalizedKey, mergedBlocks);
            }
            if (rawEventKey != null && !rawEventKey.equals(normalizedKey)) {
                a.a.a.jC.a(scId).a(javaName, rawEventKey, mergedBlocks);
            }
            if (fallbackKey != null && !fallbackKey.equals(normalizedKey) && !fallbackKey.equals(rawEventKey)) {
                a.a.a.jC.a(scId).a(javaName, fallbackKey, mergedBlocks);
            }
            a.a.a.jC.a(scId).f();
            String updatedEventCode = new Fx(actName, yq.N, mergedBlocks, isVb).a();
            DirectJavaClassManager.syncEventInCustomClass(
                    this, scId, javaName,
                    getIntent().getStringExtra("event_id"),
                    getIntent().getStringExtra("event_name"),
                    previousEventCode, updatedEventCode
            );
            android.util.Log.d(tag, "saveEventJavaCode SUCCESS: saved & flushed to disk for " + javaName + " under keys: [" + normalizedKey + ", " + rawEventKey + ", " + fallbackKey + "]");
        } catch (Exception e) {
            android.util.Log.e(tag, "saveEventJavaCode FAILED with Exception", e);
            e.printStackTrace();
        }
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
    }

    private void loadToolbar() {
        {
            String title = getIntent().getStringExtra("title");
            binding.toolbar.setTitle(title);
            SharedPreferences local_pref = getSharedPreferences("hsce", Activity.MODE_PRIVATE);
            Menu toolbarMenu = binding.toolbar.getMenu();
            toolbarMenu.clear();
            toolbarMenu.add(Menu.NONE, Menu.NONE, Menu.NONE, "Undo").setIcon(AppCompatResources.getDrawable(this, R.drawable.ic_mtrl_undo)).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            toolbarMenu.add(Menu.NONE, Menu.NONE, Menu.NONE, "Redo").setIcon(AppCompatResources.getDrawable(this, R.drawable.ic_mtrl_redo)).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            toolbarMenu.add(Menu.NONE, Menu.NONE, Menu.NONE, "Save").setIcon(AppCompatResources.getDrawable(this, R.drawable.ic_mtrl_save)).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            if (isFileInLayoutFolder() && getIntent().hasExtra("sc_id")) {
                toolbarMenu.add(Menu.NONE, Menu.NONE, Menu.NONE, "Layout Preview");
            }
            toolbarMenu.add(Menu.NONE, Menu.NONE, Menu.NONE, "Find & Replace");
            toolbarMenu.add(Menu.NONE, Menu.NONE, Menu.NONE, "Word wrap").setCheckable(true).setChecked(local_pref.getBoolean("act_ww", false));
            toolbarMenu.add(Menu.NONE, Menu.NONE, Menu.NONE, "Pretty print");
            toolbarMenu.add(Menu.NONE, Menu.NONE, Menu.NONE, "Select language");
            toolbarMenu.add(Menu.NONE, Menu.NONE, Menu.NONE, "Select theme");
            toolbarMenu.add(Menu.NONE, Menu.NONE, Menu.NONE, "Auto complete").setCheckable(true).setChecked(local_pref.getBoolean("act_ac", true));
            toolbarMenu.add(Menu.NONE, Menu.NONE, Menu.NONE, "Auto complete symbol pair").setCheckable(true).setChecked(local_pref.getBoolean("act_acsp", true));
            if (scId != null && !scId.isEmpty()) {
                toolbarMenu.add(Menu.NONE, Menu.NONE, Menu.NONE, "SK Assistant");
            }
            if (directJavaClass && scId != null) {
                toolbarMenu.add(Menu.NONE, Menu.NONE, Menu.NONE, "Reset custom code");
            }

            binding.toolbar.setOnMenuItemClickListener(item -> {
                String title1 = item.getTitle().toString();
                switch (title1) {
                    case "Reset custom code":
                        if (directJavaClass && scId != null) {
                            String className = getIntent().getStringExtra("title");
                            new MaterialAlertDialogBuilder(this)
                                    .setIcon(R.drawable.ic_warning_96dp)
                                    .setTitle("Reset Custom Code")
                                    .setMessage("Delete custom edits for " + className + " and restore auto-generated class?")
                                    .setPositiveButton("Reset", (d, w) -> {
                                        DirectJavaClassManager.clearCustomClass(scId, className);
                                        SketchwareUtil.toast("Restored auto-generated " + className);
                                        d.dismiss();
                                        finish();
                                    })
                                    .setNegativeButton("Cancel", null)
                                    .show();
                        }
                        break;
                    case "Undo":
                        binding.editor.undo();
                        break;

                    case "Redo":
                        binding.editor.redo();
                        break;

                    case "Save":
                        save();
                        break;

                    case "Pretty print":
                        if (getIntent().hasExtra("java")) {
                            StringBuilder b = new StringBuilder();

                            for (String line : binding.editor.getText().toString().split("\n")) {
                                String trims = (line + "X").trim();
                                trims = trims.substring(0, trims.length() - 1);

                                b.append(trims);
                                b.append("\n");
                            }

                            boolean err = false;
                            String ss = b.toString();

                            try {
                                ss = Lx.j(ss, true);
                            } catch (Exception e) {
                                err = true;
                                SketchwareUtil.toastError("Your code contains incorrectly nested parentheses");
                            }

                            if (!err) binding.editor.setText(ss);

                        } else if (getIntent().hasExtra("xml")) {
                            String format = prettifyXml(binding.editor.getText().toString(), 4, getIntent());

                            if (format != null) {
                                binding.editor.setText(format);
                            } else {
                                SketchwareUtil.toastError("Failed to format XML file", Toast.LENGTH_LONG);
                            }
                        } else {
                            SketchwareUtil.toast("Only Java and XML files can be formatted");
                        }
                        break;

                    case "Select language":
                        showSwitchLanguageDialog(this, binding.editor, (dialog, which) -> {
                            selectLanguage(binding.editor, which);
                            dialog.dismiss();
                        });
                        break;

                    case "Find & Replace":
                        binding.editor.getSearcher().stopSearch();
                        binding.editor.beginSearchMode();
                        binding.editor.postDelayed(() -> {
                            View decor = getWindow().getDecorView();
                            View searchSrcText = null;
                            int resId = getResources().getIdentifier("search_src_text", "id", "android");
                            if (resId != 0) {
                                searchSrcText = decor.findViewById(resId);
                            }
                            if (searchSrcText == null) {
                                int appcompatResId = androidx.appcompat.R.id.search_src_text;
                                searchSrcText = decor.findViewById(appcompatResId);
                            }
                            if (searchSrcText != null) {
                                searchSrcText.setFocusableInTouchMode(true);
                                searchSrcText.requestFocus();
                                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                                if (imm != null) {
                                    imm.showSoftInput(searchSrcText, InputMethodManager.SHOW_IMPLICIT);
                                }
                            }
                        }, 250);
                        break;

                    case "Select theme":
                        showSwitchThemeDialog(this, binding.editor, (dialog, which) -> {
                            selectTheme(binding.editor, which);
                            pref.edit().putInt("act_theme", which).apply();
                            dialog.dismiss();
                        });
                        break;

                    case "Word wrap":
                        item.setChecked(!item.isChecked());
                        binding.editor.setWordwrap(item.isChecked());

                        pref.edit().putBoolean("act_ww", item.isChecked()).apply();
                        break;

                    case "Auto complete symbol pair":
                        item.setChecked(!item.isChecked());
                        binding.editor.getProps().symbolPairAutoCompletion = item.isChecked();

                        pref.edit().putBoolean("act_acsp", item.isChecked()).apply();
                        break;

                    case "Auto complete":
                        item.setChecked(!item.isChecked());

                        binding.editor.getComponent(EditorAutoCompletion.class).setEnabled(item.isChecked());
                        pref.edit().putBoolean("act_ac", item.isChecked()).apply();
                        break;

                    case "Layout Preview":
                        toLayoutPreview();
                        break;

                    case "SK Assistant":
                        showSkAssistantDialog();
                        break;

                    default:
                        return false;
                }
                return true;
            });
        }
    }

    @Override
    public void onStop() {
        super.onStop();

        float scaledDensity = getResources().getDisplayMetrics().scaledDensity;
        pref.edit().putInt("act_ts", (int) (binding.editor.getTextSizePx() / scaledDensity)).apply();
    }

    private boolean isFileInLayoutFolder() {
        String content = getIntent().getStringExtra("content");
        if (content != null) {
            File file = new File(content);
            if (content.contains("/resource/layout/")) {
                String layoutFolder = file.getParent();
                return layoutFolder != null && layoutFolder.endsWith("/resource/layout");
            }
        }
        return false;
    }

    private void toLayoutPreview() {
        Intent intent = new Intent(getApplicationContext(), LayoutPreviewActivity.class);
        intent.putExtras(getIntent());
        intent.putExtra("xml", binding.editor.getText().toString());
        startActivity(intent);
    }

    private void showSkAssistantDialog() {
        if (scId == null || scId.isEmpty()) {
            SketchwareUtil.toast("Project ID not available for AI Assistant");
            return;
        }
        String title = getIntent().getStringExtra("title");
        ProjectFileBean projectFile = null;
        if (title != null) {
            try {
                projectFile = jC.b(scId).b(title);
            } catch (Exception e) {
                // ignore
            }
        }
        if (projectFile == null) {
            int fileType = ProjectFileBean.PROJECT_FILE_TYPE_ACTIVITY;
            if (title != null && title.endsWith(".xml")) {
                fileType = ProjectFileBean.PROJECT_FILE_TYPE_CUSTOM_VIEW;
            }
            projectFile = new ProjectFileBean(fileType, title != null ? title : "MainActivity.java");
        }
        SkAssistantDialog dialog = SkAssistantDialog.newInstance(scId, projectFile);
        dialog.show(getSupportFragmentManager(), "sk_assistant_dialog");
    }
}
