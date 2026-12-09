package sketchware.plus.ai;

import android.util.Pair;

import com.besome.sketch.beans.BlockBean;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.BooleanLiteralExpr;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.DoubleLiteralExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.LongLiteralExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.expr.UnaryExpr;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.BreakStmt;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.ForStmt;
import com.github.javaparser.ast.stmt.IfStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.stmt.TryStmt;
import com.github.javaparser.ast.stmt.WhileStmt;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import a.a.a.eC;
import a.a.a.jC;
import mod.hey.studios.moreblock.ReturnMoreblockManager;

/**
 * Smart AST-based Java-to-Blocks converter powered by JavaParser 17.
 * Converts 40+ Java statements, control structures, view/component calls, collections,
 * nested math/string/boolean expressions into real Sketchware {@link BlockBean}s,
 * automatically registers any written Java methods as MoreBlocks (Custom Blocks),
 * and cleanly falls back to {@code addSourceDirectly} for any unsupported Java syntax.
 */
public final class JavaToBlockConverter {

    private final JavaParser parser;
    private int nextId;
    private final Map<String, String> knownMoreBlockSpecs = new HashMap<>();
    private final Map<String, Integer> knownVarTypes = new HashMap<>();

    public JavaToBlockConverter(int startingBlockId) {
        ParserConfiguration cfg = new ParserConfiguration();
        cfg.setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_17);
        this.parser = new JavaParser(cfg);
        this.nextId = Math.max(10, startingBlockId);
    }

    public int getNextId() {
        return nextId;
    }

    private void loadProjectContext(String scId, String activityJavaName) {
        if (scId == null || activityJavaName == null) return;
        try {
            eC ec = jC.a(scId);
            // Load existing MoreBlocks so calls like _myBlock(...) map to definedFunc
            for (Pair<String, String> mb : ec.i(activityJavaName)) {
                String mbName = ReturnMoreblockManager.getMbName(mb.first);
                knownMoreBlockSpecs.put(mbName, mb.second);
                knownMoreBlockSpecs.put("_" + mbName, mb.second);
            }
            // Load existing project variables (0=boolean, 1=int/double, 2=String, 3=Map)
            for (Pair<Integer, String> v : ec.j(activityJavaName)) {
                knownVarTypes.put(v.second, v.first);
            }
        } catch (Exception ignored) {
        }
    }

    public ArrayList<BlockBean> convertJavaChunk(
            String rawJava,
            String scId,
            String activityJavaName,
            List<String> createdMoreBlockNames
    ) {
        ArrayList<BlockBean> out = new ArrayList<>();
        if (rawJava == null || rawJava.trim().isEmpty()) return out;

        loadProjectContext(scId, activityJavaName);

        // 1. Check if the chunk is purely method declarations
        String wrappedAsMembers = "class _SwDummy {\n" + rawJava + "\n}";
        ParseResult<CompilationUnit> memberRes = parser.parse(wrappedAsMembers);
        if (memberRes.isSuccessful() && memberRes.getResult().isPresent()) {
            CompilationUnit cu = memberRes.getResult().get();
            ClassOrInterfaceDeclaration cls = cu.getClassByName("_SwDummy").orElse(null);
            if (cls != null && !cls.getMethods().isEmpty()) {
                for (MethodDeclaration md : cls.getMethods()) {
                    registerMethodAsMoreBlock(md, scId, activityJavaName, createdMoreBlockNames);
                }
                return out;
            }
        }

        // 2. Handle mixed statements + method declarations
        String statementsOnly = extractMethodsIfMixed(rawJava, scId, activityJavaName, createdMoreBlockNames);
        if (statementsOnly.trim().isEmpty()) {
            return out;
        }

        // 3. Parse statements inside a dummy method body
        String wrappedAsBody = "class _SwDummy {\n  void _run() {\n" + statementsOnly + "\n  }\n}";
        ParseResult<CompilationUnit> bodyRes = parser.parse(wrappedAsBody);
        if (bodyRes.isSuccessful() && bodyRes.getResult().isPresent()) {
            MethodDeclaration md = bodyRes.getResult().get().findFirst(MethodDeclaration.class).orElse(null);
            if (md != null && md.getBody().isPresent()) {
                convertStatementList(md.getBody().get().getStatements(), out);
                return out;
            }
        }

        // 4. Fallback: unparseable fragment -> single addSourceDirectly block
        out.add(createAsdBlock(statementsOnly.trim()));
        return out;
    }

    private String extractMethodsIfMixed(
            String rawJava,
            String scId,
            String activityJavaName,
            List<String> createdMoreBlockNames
    ) {
        if (scId == null || activityJavaName == null) return rawJava;
        if (!rawJava.contains("(") || !rawJava.contains("{")) return rawJava;

        StringBuilder remaining = new StringBuilder();
        StringBuilder methodBuf = new StringBuilder();
        int braceDepth = 0;
        boolean inMethod = false;

        for (String line : rawJava.replace("\r\n", "\n").split("\n", -1)) {
            String trimmed = line.trim();
            if (!inMethod && braceDepth == 0 && looksLikeMethodHeader(trimmed)) {
                inMethod = true;
                methodBuf.setLength(0);
            }
            if (inMethod) {
                methodBuf.append(line).append("\n");
                braceDepth += countChar(line, '{') - countChar(line, '}');
                if (braceDepth <= 0 && line.contains("}")) {
                    braceDepth = 0;
                    inMethod = false;
                    String mSrc = methodBuf.toString();
                    ParseResult<CompilationUnit> mRes = parser.parse("class _SwDummy {\n" + mSrc + "\n}");
                    if (mRes.isSuccessful() && mRes.getResult().isPresent()) {
                        List<MethodDeclaration> methods = mRes.getResult().get().findAll(MethodDeclaration.class);
                        if (!methods.isEmpty()) {
                            for (MethodDeclaration md : methods) {
                                registerMethodAsMoreBlock(md, scId, activityJavaName, createdMoreBlockNames);
                            }
                            continue;
                        }
                    }
                    remaining.append(mSrc);
                }
            } else {
                remaining.append(line).append("\n");
            }
        }
        if (inMethod && methodBuf.length() > 0) {
            remaining.append(methodBuf);
        }
        return remaining.toString();
    }

    private void registerMethodAsMoreBlock(
            MethodDeclaration md,
            String scId,
            String activityJavaName,
            List<String> createdMoreBlockNames
    ) {
        if (scId == null || activityJavaName == null) return;
        String rawName = md.getNameAsString();
        String cleanName = rawName.startsWith("_") && rawName.length() > 1 ? rawName.substring(1) : rawName;
        cleanName = cleanName.replaceAll("[^a-zA-Z0-9_]", "_");

        StringBuilder spec = new StringBuilder(cleanName);
        for (Parameter p : md.getParameters()) {
            String pType = p.getType().asString();
            String pName = p.getNameAsString();
            if (pName.startsWith("_") && pName.length() > 1) pName = pName.substring(1);
            if (pType.equals("boolean") || pType.equals("Boolean")) {
                spec.append(" %b.").append(pName);
            } else if (pType.equals("int") || pType.equals("double") || pType.equals("float") || pType.equals("long")) {
                spec.append(" %d.").append(pName);
            } else {
                spec.append(" %s.").append(pName);
            }
        }

        String specStr = spec.toString();
        String moreBlockName = ReturnMoreblockManager.getMbNameWithTypeFromSpec(specStr);
        knownMoreBlockSpecs.put(rawName, specStr);
        knownMoreBlockSpecs.put(cleanName, specStr);
        knownMoreBlockSpecs.put("_" + cleanName, specStr);

        eC ec = jC.a(scId);
        ec.a(activityJavaName, moreBlockName, specStr);

        ArrayList<BlockBean> bodyBlocks = new ArrayList<>();
        if (md.getBody().isPresent()) {
            int savedNextId = nextId;
            nextId = 10;
            convertStatementList(md.getBody().get().getStatements(), bodyBlocks);
            nextId = Math.max(savedNextId, nextId);
        }
        ec.a(activityJavaName, moreBlockName + "_moreBlock", bodyBlocks);
        if (createdMoreBlockNames != null && !createdMoreBlockNames.contains(cleanName)) {
            createdMoreBlockNames.add(cleanName);
        }
    }

    private BlockBean convertStatementList(List<Statement> stmts, ArrayList<BlockBean> out) {
        BlockBean first = null;
        BlockBean prev = null;
        for (Statement st : stmts) {
            BlockBean root = convertStatement(st, out);
            if (root == null) continue;
            if (first == null) first = root;
            if (prev != null) {
                prev.nextBlock = Integer.parseInt(root.id);
            }
            // Walk to tail in case convertStatement returned a multi-block chain (e.g. unwrapped BlockStmt)
            prev = findChainTail(root, out);
        }
        return first;
    }

    private BlockBean findChainTail(BlockBean root, ArrayList<BlockBean> out) {
        Map<Integer, BlockBean> byId = new HashMap<>();
        for (BlockBean b : out) {
            try { byId.put(Integer.parseInt(b.id), b); } catch (Exception ignored) {}
        }
        BlockBean curr = root;
        int guard = 0;
        while (curr != null && curr.nextBlock >= 0 && guard++ < 1000) {
            BlockBean nxt = byId.get(curr.nextBlock);
            if (nxt == null) break;
            curr = nxt;
        }
        return curr;
    }

    private BlockBean convertStatement(Statement st, ArrayList<BlockBean> out) {
        // 1. if / if-else
        if (st instanceof IfStmt ifStmt) {
            boolean hasElse = ifStmt.getElseStmt().isPresent();
            BlockBean b = new BlockBean(
                    allocId(),
                    hasElse ? "if %b then else" : "if %b then",
                    hasElse ? "e" : "c",
                    "",
                    hasElse ? "ifElse" : "if"
            );
            out.add(b);
            b.parameters.add(convertExprToParam(ifStmt.getCondition(), "b", out));

            BlockBean thenRoot = convertStatementList(unwrapBlock(ifStmt.getThenStmt()), out);
            if (thenRoot != null) b.subStack1 = Integer.parseInt(thenRoot.id);

            if (hasElse) {
                BlockBean elseRoot = convertStatementList(unwrapBlock(ifStmt.getElseStmt().get()), out);
                if (elseRoot != null) b.subStack2 = Integer.parseInt(elseRoot.id);
            }
            return b;
        }

        // 2. while (true) -> forever
        if (st instanceof WhileStmt ws && ws.getCondition() instanceof BooleanLiteralExpr ble && ble.getValue()) {
            BlockBean b = new BlockBean(allocId(), "forever", "c", "", "forever");
            out.add(b);
            BlockBean bodyRoot = convertStatementList(unwrapBlock(ws.getBody()), out);
            if (bodyRoot != null) b.subStack1 = Integer.parseInt(bodyRoot.id);
            return b;
        }

        // 3. for (int i = 0; i < N; i++) -> repeat N
        if (st instanceof ForStmt fs) {
            Expression countExpr = tryExtractSimpleRepeatCount(fs);
            if (countExpr != null) {
                BlockBean b = new BlockBean(allocId(), "repeat %d", "c", "", "repeat");
                out.add(b);
                b.parameters.add(convertExprToParam(countExpr, "d", out));
                BlockBean bodyRoot = convertStatementList(unwrapBlock(fs.getBody()), out);
                if (bodyRoot != null) b.subStack1 = Integer.parseInt(bodyRoot.id);
                return b;
            }
        }

        // 4. try { ... } catch (...) { ... } -> tryCatch block
        if (st instanceof TryStmt ts && !ts.getCatchClauses().isEmpty()) {
            BlockBean b = new BlockBean(allocId(), "try catch", "e", "", "tryCatch");
            out.add(b);
            BlockBean tryRoot = convertStatementList(ts.getTryBlock().getStatements(), out);
            if (tryRoot != null) b.subStack1 = Integer.parseInt(tryRoot.id);
            BlockBean catchRoot = convertStatementList(ts.getCatchClauses().get(0).getBody().getStatements(), out);
            if (catchRoot != null) b.subStack2 = Integer.parseInt(catchRoot.id);
            return b;
        }

        // 5. break;
        if (st instanceof BreakStmt) {
            BlockBean b = new BlockBean(allocId(), "break", "f", "", "break");
            out.add(b);
            return b;
        }

        // 6. BlockStmt { ... } -> unwrap statements
        if (st instanceof BlockStmt bs) {
            return convertStatementList(bs.getStatements(), out);
        }

        // 7. Expression statements
        if (st instanceof ExpressionStmt es) {
            Expression expr = es.getExpression();

            // 7a. x++ / x--
            if (expr instanceof UnaryExpr ue && ue.getExpression() instanceof NameExpr ne) {
                if (ue.getOperator() == UnaryExpr.Operator.POSTFIX_INCREMENT
                        || ue.getOperator() == UnaryExpr.Operator.PREFIX_INCREMENT) {
                    BlockBean b = new BlockBean(allocId(), "%m.varInt increase 1", " ", "", "increaseInt");
                    b.parameters.add(ne.getNameAsString());
                    out.add(b);
                    return b;
                }
                if (ue.getOperator() == UnaryExpr.Operator.POSTFIX_DECREMENT
                        || ue.getOperator() == UnaryExpr.Operator.PREFIX_DECREMENT) {
                    BlockBean b = new BlockBean(allocId(), "%m.varInt decrease 1", " ", "", "decreaseInt");
                    b.parameters.add(ne.getNameAsString());
                    out.add(b);
                    return b;
                }
            }

            // 7b. Assignment: var = value;
            if (expr instanceof AssignExpr ae && ae.getOperator() == AssignExpr.Operator.ASSIGN
                    && ae.getTarget() instanceof NameExpr target) {
                String varName = target.getNameAsString();
                Expression val = ae.getValue();

                // var = new HashMap<>();
                if (val instanceof ObjectCreationExpr oce && oce.getType().getNameAsString().equals("HashMap")) {
                    BlockBean b = new BlockBean(allocId(), "%m.map create new map", " ", "", "mapCreateNew");
                    b.parameters.add(varName);
                    out.add(b);
                    return b;
                }

                Integer knownType = knownVarTypes.get(varName);
                if (val instanceof BooleanLiteralExpr || (knownType != null && knownType == 0)) {
                    BlockBean b = new BlockBean(allocId(), "set %m.varBool to %b", " ", "", "setVarBoolean");
                    out.add(b);
                    b.parameters.add(varName);
                    b.parameters.add(convertExprToParam(val, "b", out));
                    return b;
                }
                if (val instanceof IntegerLiteralExpr || val instanceof DoubleLiteralExpr || val instanceof LongLiteralExpr
                        || (knownType != null && knownType == 1)) {
                    BlockBean b = new BlockBean(allocId(), "set %m.varInt to %d", " ", "", "setVarInt");
                    out.add(b);
                    b.parameters.add(varName);
                    b.parameters.add(convertExprToParam(val, "d", out));
                    return b;
                }
                if (val instanceof StringLiteralExpr || (knownType != null && knownType == 2)) {
                    BlockBean b = new BlockBean(allocId(), "set %m.varStr to %s", " ", "", "setVarString");
                    out.add(b);
                    b.parameters.add(varName);
                    b.parameters.add(convertExprToParam(val, "s", out));
                    return b;
                }
            }

            // 7c. Local variable declaration: String x = "hi"; -> setVarString if known, else ASD
            if (expr instanceof VariableDeclarationExpr vde && vde.getVariables().size() == 1) {
                VariableDeclarator vd = vde.getVariable(0);
                String vName = vd.getNameAsString();
                if (vd.getInitializer().isPresent() && knownVarTypes.containsKey(vName)) {
                    int t = knownVarTypes.get(vName);
                    Expression init = vd.getInitializer().get();
                    if (t == 0) {
                        BlockBean b = new BlockBean(allocId(), "set %m.varBool to %b", " ", "", "setVarBoolean");
                        out.add(b);
                        b.parameters.add(vName);
                        b.parameters.add(convertExprToParam(init, "b", out));
                        return b;
                    } else if (t == 1) {
                        BlockBean b = new BlockBean(allocId(), "set %m.varInt to %d", " ", "", "setVarInt");
                        out.add(b);
                        b.parameters.add(vName);
                        b.parameters.add(convertExprToParam(init, "d", out));
                        return b;
                    } else if (t == 2) {
                        BlockBean b = new BlockBean(allocId(), "set %m.varStr to %s", " ", "", "setVarString");
                        out.add(b);
                        b.parameters.add(vName);
                        b.parameters.add(convertExprToParam(init, "s", out));
                        return b;
                    }
                }
            }

            // 7d. Method calls
            if (expr instanceof MethodCallExpr mc) {
                BlockBean callBlock = tryConvertMethodCall(mc, out);
                if (callBlock != null) return callBlock;
            }
        }

        // Fallback: anything without a visual block becomes addSourceDirectly
        BlockBean asd = createAsdBlock(st.toString().trim());
        out.add(asd);
        return asd;
    }

    private Expression tryExtractSimpleRepeatCount(ForStmt fs) {
        if (fs.getInitialization().size() != 1 || fs.getUpdate().size() != 1 || !fs.getCompare().isPresent()) {
            return null;
        }
        Expression init = fs.getInitialization().get(0);
        if (!(init instanceof VariableDeclarationExpr vde) || vde.getVariables().size() != 1) return null;
        VariableDeclarator vd = vde.getVariable(0);
        if (!vd.getInitializer().isPresent() || !"0".equals(vd.getInitializer().get().toString())) return null;
        String loopVar = vd.getNameAsString();

        if (!(fs.getCompare().get() instanceof BinaryExpr cmp)) return null;
        if (cmp.getOperator() != BinaryExpr.Operator.LESS) return null;
        if (!cmp.getLeft().toString().equals(loopVar)) return null;

        Expression upd = fs.getUpdate().get(0);
        if (!(upd instanceof UnaryExpr ue) || !ue.getExpression().toString().equals(loopVar)) return null;
        if (ue.getOperator() != UnaryExpr.Operator.POSTFIX_INCREMENT
                && ue.getOperator() != UnaryExpr.Operator.PREFIX_INCREMENT) {
            return null;
        }
        return cmp.getRight();
    }

    private BlockBean tryConvertMethodCall(MethodCallExpr mc, ArrayList<BlockBean> out) {
        String name = mc.getNameAsString();
        String scope = mc.getScope().map(Expression::toString).orElse("");

        // SketchwareUtil.showMessage(getApplicationContext(), msg);
        if (name.equals("showMessage") && scope.contains("SketchwareUtil") && mc.getArguments().size() == 2) {
            BlockBean b = new BlockBean(allocId(), "toast %s", " ", "", "doToast");
            out.add(b);
            b.parameters.add(convertExprToParam(mc.getArgument(1), "s", out));
            return b;
        }

        // Toast.makeText(ctx, msg, Toast.LENGTH_*).show();
        if (name.equals("show") && mc.getScope().isPresent() && mc.getScope().get() instanceof MethodCallExpr inner) {
            if (inner.getNameAsString().equals("makeText") && inner.getArguments().size() >= 2) {
                BlockBean b = new BlockBean(allocId(), "toast %s", " ", "", "doToast");
                out.add(b);
                b.parameters.add(convertExprToParam(inner.getArgument(1), "s", out));
                return b;
            }
        }

        // finish();
        if (name.equals("finish") && scope.isEmpty() && mc.getArguments().isEmpty()) {
            BlockBean b = new BlockBean(allocId(), "finishActivity", " ", "", "finishActivity");
            out.add(b);
            return b;
        }

        // setTitle(title);
        if (name.equals("setTitle") && scope.isEmpty() && mc.getArguments().size() == 1) {
            BlockBean b = new BlockBean(allocId(), "setTitle %s", " ", "", "setTitle");
            out.add(b);
            b.parameters.add(convertExprToParam(mc.getArgument(0), "s", out));
            return b;
        }

        // startActivity(intent);
        if (name.equals("startActivity") && scope.isEmpty() && mc.getArguments().size() == 1) {
            BlockBean b = new BlockBean(allocId(), "%m.intent startActivity", " ", "", "startActivity");
            out.add(b);
            b.parameters.add(mc.getArgument(0).toString());
            return b;
        }

        // view.setText(str);
        if (name.equals("setText") && !scope.isEmpty() && mc.getArguments().size() == 1) {
            BlockBean b = new BlockBean(allocId(), "%m.textview setText %s", " ", "", "setText");
            out.add(b);
            b.parameters.add(scope);
            b.parameters.add(convertExprToParam(mc.getArgument(0), "s", out));
            return b;
        }

        // view.setTextColor(color);
        if (name.equals("setTextColor") && !scope.isEmpty() && mc.getArguments().size() == 1) {
            BlockBean b = new BlockBean(allocId(), "%m.textview setTextColor %m.color", " ", "", "setTextColor");
            out.add(b);
            b.parameters.add(scope);
            b.parameters.add(convertExprToParam(mc.getArgument(0), "s", out));
            return b;
        }

        // view.setBackgroundColor(color);
        if (name.equals("setBackgroundColor") && !scope.isEmpty() && mc.getArguments().size() == 1) {
            BlockBean b = new BlockBean(allocId(), "%m.view setBackgroundColor %m.color", " ", "", "setBgColor");
            out.add(b);
            b.parameters.add(scope);
            b.parameters.add(convertExprToParam(mc.getArgument(0), "s", out));
            return b;
        }

        // view.setVisibility(View.VISIBLE / GONE / INVISIBLE);
        if (name.equals("setVisibility") && !scope.isEmpty() && mc.getArguments().size() == 1) {
            String visArg = mc.getArgument(0).toString();
            if (visArg.startsWith("View.")) visArg = visArg.substring("View.".length());
            if (visArg.equals("VISIBLE") || visArg.equals("INVISIBLE") || visArg.equals("GONE")) {
                BlockBean b = new BlockBean(allocId(), "%m.view setVisibility %m.visible", " ", "", "setVisible");
                out.add(b);
                b.parameters.add(scope);
                b.parameters.add(visArg);
                return b;
            }
        }

        // view.setEnabled(bool);
        if (name.equals("setEnabled") && !scope.isEmpty() && mc.getArguments().size() == 1) {
            BlockBean b = new BlockBean(allocId(), "%m.view setEnabled %b", " ", "", "setEnabled");
            out.add(b);
            b.parameters.add(scope);
            b.parameters.add(convertExprToParam(mc.getArgument(0), "b", out));
            return b;
        }

        // view.setClickable(bool);
        if (name.equals("setClickable") && !scope.isEmpty() && mc.getArguments().size() == 1) {
            BlockBean b = new BlockBean(allocId(), "%m.view setClickable %b", " ", "", "setClickable");
            out.add(b);
            b.parameters.add(scope);
            b.parameters.add(convertExprToParam(mc.getArgument(0), "b", out));
            return b;
        }

        // view.setAlpha((float)(v));
        if (name.equals("setAlpha") && !scope.isEmpty() && mc.getArguments().size() == 1) {
            BlockBean b = new BlockBean(allocId(), "%m.view setAlpha %d", " ", "", "setAlpha");
            out.add(b);
            b.parameters.add(scope);
            b.parameters.add(convertExprToParam(mc.getArgument(0), "d", out));
            return b;
        }

        // view.setRotation((float)(v));
        if (name.equals("setRotation") && !scope.isEmpty() && mc.getArguments().size() == 1) {
            BlockBean b = new BlockBean(allocId(), "%m.view setRotation %d", " ", "", "setRotate");
            out.add(b);
            b.parameters.add(scope);
            b.parameters.add(convertExprToParam(mc.getArgument(0), "d", out));
            return b;
        }

        // view.setChecked(bool);
        if (name.equals("setChecked") && !scope.isEmpty() && mc.getArguments().size() == 1) {
            BlockBean b = new BlockBean(allocId(), "%m.compoundButton setChecked %b", " ", "", "setChecked");
            out.add(b);
            b.parameters.add(scope);
            b.parameters.add(convertExprToParam(mc.getArgument(0), "b", out));
            return b;
        }

        // view.setImageResource(R.drawable.xxx);
        if (name.equals("setImageResource") && !scope.isEmpty() && mc.getArguments().size() == 1) {
            String res = mc.getArgument(0).toString();
            if (res.startsWith("R.drawable.")) {
                BlockBean b = new BlockBean(allocId(), "%m.imageview setImage %m.resource", " ", "", "setImage");
                out.add(b);
                b.parameters.add(scope);
                b.parameters.add(res.substring("R.drawable.".length()));
                return b;
            }
        }

        // view.requestFocus();
        if (name.equals("requestFocus") && !scope.isEmpty() && mc.getArguments().isEmpty()) {
            BlockBean b = new BlockBean(allocId(), "%m.view requestFocus", " ", "", "requestFocus");
            out.add(b);
            b.parameters.add(scope);
            return b;
        }

        // webview.loadUrl(url); / goBack / goForward / reload
        if (name.equals("loadUrl") && !scope.isEmpty() && mc.getArguments().size() == 1) {
            BlockBean b = new BlockBean(allocId(), "%m.webview loadUrl %s", " ", "", "webViewLoadUrl");
            out.add(b);
            b.parameters.add(scope);
            b.parameters.add(convertExprToParam(mc.getArgument(0), "s", out));
            return b;
        }
        if (name.equals("goBack") && !scope.isEmpty() && mc.getArguments().isEmpty()) {
            BlockBean b = new BlockBean(allocId(), "%m.webview goBack", " ", "", "webViewGoBack");
            out.add(b);
            b.parameters.add(scope);
            return b;
        }
        if (name.equals("goForward") && !scope.isEmpty() && mc.getArguments().isEmpty()) {
            BlockBean b = new BlockBean(allocId(), "%m.webview goForward", " ", "", "webViewGoForward");
            out.add(b);
            b.parameters.add(scope);
            return b;
        }

        // map.put(k, v);
        if (name.equals("put") && !scope.isEmpty() && mc.getArguments().size() == 2) {
            BlockBean b = new BlockBean(allocId(), "%m.map put key %s value %s", " ", "", "mapPut");
            out.add(b);
            b.parameters.add(scope);
            b.parameters.add(convertExprToParam(mc.getArgument(0), "s", out));
            b.parameters.add(convertExprToParam(mc.getArgument(1), "s", out));
            return b;
        }

        // map.remove(k);
        if (name.equals("remove") && !scope.isEmpty() && mc.getArguments().size() == 1
                && mc.getArgument(0) instanceof StringLiteralExpr) {
            BlockBean b = new BlockBean(allocId(), "%m.map remove key %s", " ", "", "mapRemoveKey");
            out.add(b);
            b.parameters.add(scope);
            b.parameters.add(convertExprToParam(mc.getArgument(0), "s", out));
            return b;
        }

        // list.add(item)
        if (name.equals("add") && !scope.isEmpty() && mc.getArguments().size() == 1) {
            Expression arg = mc.getArgument(0);
            if (arg instanceof MethodCallExpr inner && inner.getNameAsString().equals("valueOf")
                    && inner.getScope().map(Expression::toString).orElse("").equals("Double")
                    && inner.getArguments().size() == 1) {
                BlockBean b = new BlockBean(allocId(), "add %d to %m.listInt", " ", "", "addListInt");
                out.add(b);
                b.parameters.add(convertExprToParam(inner.getArgument(0), "d", out));
                b.parameters.add(scope);
                return b;
            }
            BlockBean b = new BlockBean(allocId(), "add %s to %m.listStr", " ", "", "addListStr");
            out.add(b);
            b.parameters.add(convertExprToParam(arg, "s", out));
            b.parameters.add(scope);
            return b;
        }

        // list.clear() / map.clear()
        if (name.equals("clear") && !scope.isEmpty() && mc.getArguments().isEmpty()) {
            Integer t = knownVarTypes.get(scope);
            String op = (t != null && t == 3) ? "mapClear" : "clearList";
            String spec = op.equals("mapClear") ? "%m.map clear" : "clear %m.list";
            BlockBean b = new BlockBean(allocId(), spec, " ", "", op);
            out.add(b);
            b.parameters.add(scope);
            return b;
        }

        // Custom MoreBlock call: _methodName(...) or methodName(...)
        String spec = knownMoreBlockSpecs.get(name);
        if (spec != null && scope.isEmpty()) {
            BlockBean b = new BlockBean(allocId(), spec, " ", "", "definedFunc");
            out.add(b);
            for (Expression arg : mc.getArguments()) {
                b.parameters.add(convertExprToParam(arg, "s", out));
            }
            return b;
        }

        return null;
    }

    private String convertExprToParam(Expression expr, String expectedType, ArrayList<BlockBean> out) {
        if (expr instanceof EnclosedExpr ee) {
            return convertExprToParam(ee.getInner(), expectedType, out);
        }
        if (expr instanceof CastExpr ce) {
            String t = ce.getType().asString();
            if (t.equals("int") || t.equals("double") || t.equals("float")) {
                return convertExprToParam(ce.getExpression(), expectedType, out);
            }
        }
        if (expr instanceof StringLiteralExpr sle) {
            return sle.asString();
        }
        if (expr instanceof IntegerLiteralExpr ile) {
            return ile.getValue();
        }
        if (expr instanceof DoubleLiteralExpr dle) {
            return dle.getValue();
        }
        if (expr instanceof LongLiteralExpr lle) {
            return lle.getValue().replace("L", "").replace("l", "");
        }
        if (expr instanceof BooleanLiteralExpr ble) {
            BlockBean b = new BlockBean(allocId(), ble.getValue() ? "true" : "false", "b", "", ble.getValue() ? "true" : "false");
            out.add(b);
            return "@" + b.id;
        }
        if (expr instanceof UnaryExpr ue && ue.getOperator() == UnaryExpr.Operator.LOGICAL_COMPLEMENT) {
            BlockBean b = new BlockBean(allocId(), "not %b", "b", "", "not");
            out.add(b);
            b.parameters.add(convertExprToParam(ue.getExpression(), "b", out));
            return "@" + b.id;
        }
        if (expr instanceof MethodCallExpr mc) {
            String mcName = mc.getNameAsString();
            String mcScope = mc.getScope().map(Expression::toString).orElse("");
            // a.equals(b) -> strEquals
            if (mcName.equals("equals") && !mcScope.isEmpty() && mc.getArguments().size() == 1) {
                BlockBean b = new BlockBean(allocId(), "%s equals %s", "b", "", "strEquals");
                out.add(b);
                b.parameters.add(convertExprToParam(mc.getScope().get(), "s", out));
                b.parameters.add(convertExprToParam(mc.getArgument(0), "s", out));
                return "@" + b.id;
            }
            // s.contains(sub) -> strContains
            if (mcName.equals("contains") && !mcScope.isEmpty() && mc.getArguments().size() == 1) {
                BlockBean b = new BlockBean(allocId(), "%s contains %s", "b", "", "strContains");
                out.add(b);
                b.parameters.add(convertExprToParam(mc.getScope().get(), "s", out));
                b.parameters.add(convertExprToParam(mc.getArgument(0), "s", out));
                return "@" + b.id;
            }
            // s.length() -> strLength
            if (mcName.equals("length") && !mcScope.isEmpty() && mc.getArguments().isEmpty()) {
                BlockBean b = new BlockBean(allocId(), "length of %s", "d", "", "strLength");
                out.add(b);
                b.parameters.add(convertExprToParam(mc.getScope().get(), "s", out));
                return "@" + b.id;
            }
            // s.trim() -> strTrim
            if (mcName.equals("trim") && !mcScope.isEmpty() && mc.getArguments().isEmpty()) {
                BlockBean b = new BlockBean(allocId(), "trim %s", "s", "", "strTrim");
                out.add(b);
                b.parameters.add(convertExprToParam(mc.getScope().get(), "s", out));
                return "@" + b.id;
            }
            // s.toUpperCase() / toLowerCase()
            if (mcName.equals("toUpperCase") && !mcScope.isEmpty() && mc.getArguments().isEmpty()) {
                BlockBean b = new BlockBean(allocId(), "toUpperCase %s", "s", "", "strToUpper");
                out.add(b);
                b.parameters.add(convertExprToParam(mc.getScope().get(), "s", out));
                return "@" + b.id;
            }
            if (mcName.equals("toLowerCase") && !mcScope.isEmpty() && mc.getArguments().isEmpty()) {
                BlockBean b = new BlockBean(allocId(), "toLowerCase %s", "s", "", "strToLower");
                out.add(b);
                b.parameters.add(convertExprToParam(mc.getScope().get(), "s", out));
                return "@" + b.id;
            }
            // view.getText().toString()
            if (mcName.equals("toString") && mc.getScope().isPresent()
                    && mc.getScope().get() instanceof MethodCallExpr inner
                    && inner.getNameAsString().equals("getText")
                    && inner.getScope().isPresent()) {
                BlockBean b = new BlockBean(allocId(), "%m.textview getText", "s", "", "getText");
                out.add(b);
                b.parameters.add(inner.getScope().get().toString());
                return "@" + b.id;
            }
            // view.isChecked()
            if (mcName.equals("isChecked") && !mcScope.isEmpty() && mc.getArguments().isEmpty()) {
                BlockBean b = new BlockBean(allocId(), "%m.compoundButton getChecked", "b", "", "getChecked");
                out.add(b);
                b.parameters.add(mcScope);
                return "@" + b.id;
            }
            // SketchwareUtil.getRandom((int)(min), (int)(max))
            if (mcName.equals("getRandom") && mcScope.contains("SketchwareUtil") && mc.getArguments().size() == 2) {
                BlockBean b = new BlockBean(allocId(), "pick random %d to %d", "d", "", "random");
                out.add(b);
                b.parameters.add(convertExprToParam(mc.getArgument(0), "d", out));
                b.parameters.add(convertExprToParam(mc.getArgument(1), "d", out));
                return "@" + b.id;
            }
            // Double.parseDouble(s) / Integer.parseInt(s)
            if ((mcName.equals("parseDouble") || mcName.equals("parseInt")) && mc.getArguments().size() == 1) {
                BlockBean b = new BlockBean(allocId(), "toNumber %s", "d", "", "toNumber");
                out.add(b);
                b.parameters.add(convertExprToParam(mc.getArgument(0), "s", out));
                return "@" + b.id;
            }
        }
        if (expr instanceof BinaryExpr be) {
            String op = null;
            String spec = null;
            String retType = "b";
            switch (be.getOperator()) {
                case EQUALS:
                    op = "="; spec = "%d = %d"; retType = "b"; break;
                case GREATER:
                    op = ">"; spec = "%d > %d"; retType = "b"; break;
                case LESS:
                    op = "<"; spec = "%d < %d"; retType = "b"; break;
                case AND:
                    op = "&&"; spec = "%b and %b"; retType = "b"; break;
                case OR:
                    op = "||"; spec = "%b or %b"; retType = "b"; break;
                case PLUS:
                    if (expectedType.equals("s") || be.getLeft() instanceof StringLiteralExpr || be.getRight() instanceof StringLiteralExpr) {
                        op = "strJoin"; spec = "join %s and %s"; retType = "s";
                    } else {
                        op = "+"; spec = "%d + %d"; retType = "d";
                    }
                    break;
                case MINUS:
                    op = "-"; spec = "%d - %d"; retType = "d"; break;
                case MULTIPLY:
                    op = "*"; spec = "%d * %d"; retType = "d"; break;
                case DIVIDE:
                    op = "/"; spec = "%d / %d"; retType = "d"; break;
                case REMAINDER:
                    op = "%"; spec = "%d % %d"; retType = "d"; break;
                default:
                    break;
            }
            if (op != null) {
                BlockBean b = new BlockBean(allocId(), spec, retType, "", op);
                out.add(b);
                String childType = retType;
                b.parameters.add(convertExprToParam(be.getLeft(), childType, out));
                b.parameters.add(convertExprToParam(be.getRight(), childType, out));
                return "@" + b.id;
            }
        }
        if (expr instanceof FieldAccessExpr || expr instanceof NameExpr) {
            return expr.toString();
        }
        return expr.toString();
    }

    private BlockBean createAsdBlock(String code) {
        BlockBean asd = new BlockBean(
                allocId(),
                "add source directly %s.inputOnly",
                " ",
                "",
                "addSourceDirectly"
        );
        asd.parameters.add(code);
        return asd;
    }

    private static List<Statement> unwrapBlock(Statement st) {
        if (st instanceof BlockStmt bs) return bs.getStatements();
        List<Statement> single = new ArrayList<>(1);
        single.add(st);
        return single;
    }

    private static boolean looksLikeMethodHeader(String trimmed) {
        return trimmed.endsWith("{")
                && trimmed.contains("(")
                && trimmed.contains(")")
                && !trimmed.startsWith("if")
                && !trimmed.startsWith("else")
                && !trimmed.startsWith("for")
                && !trimmed.startsWith("while")
                && !trimmed.startsWith("switch")
                && !trimmed.startsWith("try")
                && !trimmed.startsWith("catch");
    }

    private static int countChar(String s, char ch) {
        int c = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == ch) c++;
        }
        return c;
    }

    private String allocId() {
        return String.valueOf(nextId++);
    }
}
