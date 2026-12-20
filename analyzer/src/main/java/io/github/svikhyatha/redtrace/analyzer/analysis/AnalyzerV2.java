package io.github.svikhyatha.redtrace.analyzer.analysis;

import io.github.svikhyatha.redtrace.analyzer.baseline.Baseline;
import io.github.svikhyatha.redtrace.analyzer.baseline.BaselineResult;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import io.github.svikhyatha.redtrace.analyzer.fingerprint.Fingerprint;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Analyzer v2 ("A2"). Same flow as {@link AnalyzerV1} (A1, left unchanged so Run 7 stays reproducible).
 * Differences: it uses {@link ClassRulesV2}; a setup action that stops with its own error is CONFIG_WORKFLOW
 * when no rule matched; and the "symbol:" line after javac's "cannot find symbol" is also evidence (k02),
 * because it names what is missing.
 */
public final class AnalyzerV2 implements Baseline {
    static final int MAX_EVIDENCE = 5;

    private static final Pattern SYMBOL_LINE = Pattern.compile("^(?:\\[ERROR\\]\\s+)?symbol:");

    @Override
    public String name() {
        return "A2";
    }

    @Override
    public BaselineResult analyze(List<String> cleanedLines) {
        AnalysisResult r = analyzeFull(cleanedLines);
        return new BaselineResult(r.failureClass(), r.evidence());
    }

    public AnalysisResult analyzeFull(List<String> cleanedLines) {
        Objects.requireNonNull(cleanedLines, "cleanedLines");
        Optional<FailingStep> step = FailingStep.find(cleanedLines);
        List<String> scope = step.map(FailingStep::lines).orElse(cleanedLines);
        Map<FailureClass, List<Integer>> matched = new EnumMap<>(FailureClass.class);
        for (FailureClass c : ClassRulesV2.PRIORITY) {
            List<Integer> idx = new ArrayList<>();
            for (int i = 0; i < scope.size(); i++) {
                if (ClassRulesV2.matches(c, scope.get(i))) {
                    idx.add(i);
                }
            }
            if (!idx.isEmpty()) {
                matched.put(c, idx);
            }
        }
        FailureClass chosen = FailureClass.UNKNOWN;
        List<FailureClass> also = new ArrayList<>();
        for (FailureClass c : ClassRulesV2.PRIORITY) {
            if (matched.containsKey(c)) {
                if (chosen == FailureClass.UNKNOWN) {
                    chosen = c;
                } else {
                    also.add(c);
                }
            }
        }
        String stepName = step.map(FailingStep::stepName).orElse(null);
        if (chosen == FailureClass.UNKNOWN && step.isPresent()
                && ClassRulesV2.setupActionError(stepName, scope.get(scope.size() - 1))) {
            chosen = FailureClass.CONFIG_WORKFLOW;
            matched.put(chosen, List.of(scope.size() - 1));
        }
        List<String> evidence = chosen == FailureClass.UNKNOWN
                ? tail(scope, step.isPresent())
                : pick(chosen, scope, matched.get(chosen));
        return new AnalysisResult(chosen, also, evidence, Fingerprint.of(evidence), stepName);
    }

    private static List<String> pick(FailureClass chosen, List<String> scope, List<Integer> matchedIdx) {
        TreeSet<Integer> idx = new TreeSet<>(matchedIdx);
        if (chosen == FailureClass.CODE_REGRESSION) {
            for (int i : matchedIdx) {
                String l = scope.get(i);
                if ((l.contains("<<< ERROR!") || l.contains("<<< FAILURE!")) && i + 1 < scope.size()
                        && !scope.get(i + 1).isBlank() && !scope.get(i + 1).startsWith("##[")) {
                    idx.add(i + 1);
                }
                if (l.contains("cannot find symbol") && i + 1 < scope.size() && SYMBOL_LINE.matcher(scope.get(i + 1)).find()) {
                    idx.add(i + 1);
                }
            }
        }
        List<String> lines = new ArrayList<>();
        for (int i : idx) {
            lines.add(scope.get(i));
        }
        if (chosen == FailureClass.CODE_REGRESSION) {
            List<String> named = lines.stream().filter(l -> !l.contains("Tests run:")).toList();
            if (!named.isEmpty()) {
                lines = named;
            }
        }
        List<String> out = new ArrayList<>(new LinkedHashSet<>(lines));
        return out.size() > MAX_EVIDENCE ? List.copyOf(out.subList(0, MAX_EVIDENCE)) : List.copyOf(out);
    }

    /** Last non-blank lines of the scope, not counting the failure marker line when a step was found. */
    private static List<String> tail(List<String> scope, boolean hasMarker) {
        List<String> body = hasMarker ? scope.subList(0, scope.size() - 1) : scope;
        List<String> out = new ArrayList<>();
        for (int i = body.size() - 1; i >= 0 && out.size() < MAX_EVIDENCE; i--) {
            if (!body.get(i).isBlank()) {
                out.add(0, body.get(i));
            }
        }
        return out;
    }
}
