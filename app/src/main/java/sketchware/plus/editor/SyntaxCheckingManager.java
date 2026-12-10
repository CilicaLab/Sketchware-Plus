package sketchware.plus.editor;

import android.os.Handler;
import android.os.Looper;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.Problem;
import com.github.javaparser.Range;

import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import io.github.rosemoe.sora.lang.diagnostic.DiagnosticDetail;
import io.github.rosemoe.sora.lang.diagnostic.DiagnosticRegion;
import io.github.rosemoe.sora.lang.diagnostic.DiagnosticsContainer;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.widget.CodeEditor;

/**
 * Real-time debounced syntax diagnostics for Java (JavaParser 17), XML (DOM/SAX),
 * and Kotlin (structural bracket/string/comment/declaration analyzer).
 * Renders native Sora squiggly underlines + tap tooltips + live summary callback.
 */
public final class SyntaxCheckingManager {

    public static final int MODE_JAVA = 0;
    public static final int MODE_KOTLIN = 1;
    public static final int MODE_XML = 2;

    public static final class Issue {
        public final int line;   // 1-based
        public final int column; // 1-based
        public final int endLine;
        public final int endColumn;
        public final boolean isError;
        public final String message;

        public Issue(int line, int column, int endLine, int endColumn, boolean isError, String message) {
            this.line = Math.max(1, line);
            this.column = Math.max(1, column);
            this.endLine = Math.max(this.line, endLine);
            this.endColumn = Math.max(1, endColumn);
            this.isError = isError;
            this.message = message != null ? message : "Syntax issue";
        }
    }

    public interface Callback {
        void onDiagnosticsUpdated(List<Issue> issues, int errorCount, int warningCount);
    }

    private final CodeEditor editor;
    private final Callback callback;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final JavaParser javaParser;

    private volatile int mode;
    private volatile boolean javaSnippetMode;
    private volatile long generation = 0;
    private Runnable pendingTask;

    public SyntaxCheckingManager(CodeEditor editor, int initialMode, boolean javaSnippetMode, Callback callback) {
        this.editor = editor;
        this.mode = initialMode;
        this.javaSnippetMode = javaSnippetMode;
        this.callback = callback;
        ParserConfiguration cfg = new ParserConfiguration();
        cfg.setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_17);
        this.javaParser = new JavaParser(cfg);
    }

    public void setMode(int mode) {
        this.mode = mode;
        scheduleCheck(100);
    }

    public void scheduleCheck(long delayMs) {
        if (pendingTask != null) {
            mainHandler.removeCallbacks(pendingTask);
        }
        final long gen = ++generation;
        pendingTask = () -> {
            final String text = editor.getText().toString();
            final int activeMode = this.mode;
            final boolean snippet = this.javaSnippetMode;
            worker.execute(() -> {
                if (gen != generation) return;
                List<Issue> issues = analyze(text, activeMode, snippet);
                if (gen != generation) return;
                mainHandler.post(() -> {
                    if (gen != generation) return;
                    applyToEditor(issues);
                });
            });
        };
        mainHandler.postDelayed(pendingTask, delayMs);
    }

    public void destroy() {
        generation++;
        if (pendingTask != null) mainHandler.removeCallbacks(pendingTask);
        worker.shutdownNow();
    }

    private void applyToEditor(List<Issue> issues) {
        Content content = editor.getText();
        DiagnosticsContainer container = new DiagnosticsContainer();
        int errors = 0;
        int warnings = 0;

        int lineCount = content.getLineCount();
        int totalLen = content.length();
        for (Issue issue : issues) {
            if (totalLen <= 0 || lineCount <= 0) break;
            if (issue.isError) errors++;
            else warnings++;

            int startLine = Math.min(Math.max(0, issue.line - 1), Math.max(0, lineCount - 1));
            int lineLen = content.getColumnCount(startLine);
            int startCol = Math.min(Math.max(0, issue.column - 1), lineLen);

            int endLine = Math.min(Math.max(startLine, issue.endLine - 1), Math.max(0, lineCount - 1));
            int endLineLen = content.getColumnCount(endLine);
            int endCol = Math.min(Math.max(0, issue.endColumn - 1), endLineLen);

            int startIdx = content.getCharIndex(startLine, startCol);
            int endIdx = content.getCharIndex(endLine, endCol);
            if (endIdx <= startIdx) {
                endIdx = Math.min(content.length(), startIdx + Math.max(1, Math.min(12, lineLen - startCol)));
            }
            if (startIdx >= content.length()) {
                startIdx = Math.max(0, content.length() - 1);
                endIdx = content.length();
            }

            short sev = issue.isError ? DiagnosticRegion.SEVERITY_ERROR : DiagnosticRegion.SEVERITY_WARNING;
            String title = issue.isError ? "Syntax Error" : "Warning";
            container.addDiagnostic(new DiagnosticRegion(
                    startIdx,
                    endIdx,
                    sev,
                    0L,
                    new DiagnosticDetail(title, issue.message, Collections.emptyList(), null)
            ));
        }

        try { editor.setDiagnostics(container); } catch (Throwable ignored) {}
        if (callback != null) {
            callback.onDiagnosticsUpdated(issues, errors, warnings);
        }
    }

    private List<Issue> analyze(String code, int activeMode, boolean snippet) {
        List<Issue> issues = new ArrayList<>();
        if (code == null || code.trim().isEmpty()) return issues;

        if (activeMode == MODE_JAVA) {
            analyzeJava(code, snippet, issues);
        } else if (activeMode == MODE_XML) {
            analyzeXml(code, issues);
        } else if (activeMode == MODE_KOTLIN) {
            analyzeKotlin(code, issues);
        }
        return issues;
    }

    private void analyzeJava(String code, boolean snippet, List<Issue> out) {
        try {
            ParseResult<?> result = snippet
                    ? javaParser.parseBlock("{\n" + code + "\n}")
                    : javaParser.parse(code);
            if (!result.isSuccessful()) {
                for (Problem p : result.getProblems()) {
                    int line = 1, col = 1, endLine = 1, endCol = 2;
                    if (p.getLocation().isPresent() && p.getLocation().get().toRange().isPresent()) {
                        Range r = p.getLocation().get().toRange().get();
                        line = snippet ? Math.max(1, r.begin.line - 1) : r.begin.line;
                        col = r.begin.column;
                        endLine = snippet ? Math.max(1, r.end.line - 1) : r.end.line;
                        endCol = r.end.column + 1;
                    }
                    String msg = cleanJavaErrorMessage(p.getMessage());
                    out.add(new Issue(line, col, endLine, endCol, true, msg));
                    if (out.size() >= 25) break;
                }
            }
        } catch (Throwable t) {
            out.add(new Issue(1, 1, 1, 2, true, cleanJavaErrorMessage(t.getMessage())));
        }
    }

    private static String cleanJavaErrorMessage(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "Syntax error";

        String msg = raw.trim();
        int nl = msg.indexOf('\n');
        if (nl > 0) msg = msg.substring(0, nl).trim();

        if (msg.startsWith("Parse error.")) {
            msg = msg.substring("Parse error.".length()).trim();
        }

        if (msg.toLowerCase().contains("found:") && msg.toLowerCase().contains("expected:")) {
            try {
                int foundIdx = msg.indexOf("Found:");
                int expIdx = msg.indexOf("expected:");
                if (foundIdx >= 0 && expIdx > foundIdx) {
                    String found = msg.substring(foundIdx + 6, expIdx).trim();
                    String expected = msg.substring(expIdx + 9).trim();
                    if (found.endsWith(",")) found = found.substring(0, found.length() - 1).trim();
                    return "Unexpected " + found + " (expected " + expected + ")";
                }
            } catch (Exception ignored) {
            }
        }

        if (msg.startsWith("Lexical error")) {
            return "Invalid token or character";
        }

        return msg.isEmpty() ? "Syntax error" : msg;
    }

    private void analyzeXml(String code, List<Issue> out) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.parse(new InputSource(new ByteArrayInputStream(code.getBytes(StandardCharsets.UTF_8))));
        } catch (SAXParseException spe) {
            int line = Math.max(1, spe.getLineNumber());
            int col = Math.max(1, spe.getColumnNumber());
            out.add(new Issue(line, col, line, col + 1, true, spe.getMessage()));
        } catch (Exception e) {
            out.add(new Issue(1, 1, 1, 2, true, e.getMessage()));
        }

        if (code.contains("android:") && !code.contains("xmlns:android")) {
            out.add(new Issue(1, 1, 1, 10, false,
                    "Missing xmlns:android=\"http://schemas.android.com/apk/res/android\" on root element"));
        }
    }

    private void analyzeKotlin(String code, List<Issue> out) {
        Deque<int[]> stack = new ArrayDeque<>();
        int line = 1;
        int col = 0;
        boolean inString = false;
        boolean inTripleString = false;
        boolean inChar = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;
        int stringStartLine = 1, stringStartCol = 1;
        int blockCommentStartLine = 1, blockCommentStartCol = 1;

        int len = code.length();
        for (int i = 0; i < len; i++) {
            char c = code.charAt(i);
            char next = (i + 1 < len) ? code.charAt(i + 1) : '\0';
            char next2 = (i + 2 < len) ? code.charAt(i + 2) : '\0';

            if (c == '\n') {
                if (inString && !inTripleString) {
                    out.add(new Issue(stringStartLine, stringStartCol, line, col + 1, true, "Unterminated string literal"));
                    inString = false;
                }
                inLineComment = false;
                line++;
                col = 0;
                continue;
            }
            col++;

            if (inLineComment) continue;
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false;
                    i++;
                    col++;
                }
                continue;
            }
            if (inTripleString) {
                if (c == '"' && next == '"' && next2 == '"') {
                    inTripleString = false;
                    i += 2;
                    col += 2;
                }
                continue;
            }
            if (inString) {
                if (c == '\\') {
                    i++;
                    col++;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (inChar) {
                if (c == '\\') {
                    i++;
                    col++;
                } else if (c == '\'') {
                    inChar = false;
                }
                continue;
            }

            if (c == '/' && next == '/') {
                inLineComment = true;
                i++;
                col++;
            } else if (c == '/' && next == '*') {
                inBlockComment = true;
                blockCommentStartLine = line;
                blockCommentStartCol = col;
                i++;
                col++;
            } else if (c == '"' && next == '"' && next2 == '"') {
                inTripleString = true;
                stringStartLine = line;
                stringStartCol = col;
                i += 2;
                col += 2;
            } else if (c == '"') {
                inString = true;
                stringStartLine = line;
                stringStartCol = col;
            } else if (c == '\'') {
                inChar = true;
            } else if (c == '{' || c == '(' || c == '[') {
                stack.push(new int[]{c, line, col});
            } else if (c == '}' || c == ')' || c == ']') {
                if (stack.isEmpty()) {
                    out.add(new Issue(line, col, line, col + 1, true, "Unexpected closing '" + c + "'"));
                } else {
                    int[] top = stack.peek();
                    char expected = top[0] == '{' ? '}' : (top[0] == '(' ? ')' : ']');
                    if (expected == c) {
                        stack.pop();
                    } else {
                        out.add(new Issue(line, col, line, col + 1, true,
                                "Mismatched '" + c + "', expected '" + expected + "' (opened at line " + top[1] + ")"));
                    }
                }
            }
        }

        if (inString || inTripleString) {
            out.add(new Issue(stringStartLine, stringStartCol, line, col + 1, true, "Unterminated string literal"));
        }
        if (inBlockComment) {
            out.add(new Issue(blockCommentStartLine, blockCommentStartCol, line, col + 1, true, "Unterminated block comment"));
        }
        while (!stack.isEmpty() && out.size() < 25) {
            int[] unclosed = stack.pop();
            char ch = (char) unclosed[0];
            out.add(new Issue(unclosed[1], unclosed[2], unclosed[1], unclosed[2] + 1, true,
                    "Unclosed '" + ch + "'"));
        }
    }
}
