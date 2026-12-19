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

/**
 * Analyzer v1 ("A1"). Same flow as {@link Analyzer} (A0, left unchanged): failing step only, fixed
 * class priority, at most 5 evidence lines, UNKNOWN returns the last lines before the marker.
 * Differences: it uses {@link ClassRulesV1}, and for CODE_REGRESSION the line right after a
 * "&lt;&lt;&lt; ERROR!" or "&lt;&lt;&lt; FAILURE!" line is also evidence, because surefire prints the
 * exception there (k05). Evidence keeps log order.
 */
public final class AnalyzerV1 implements Baseline {
    static final int MAX_EVIDENCE = 5;

    @Override
    public String name() {
        return "A1";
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
        for (FailureClass c : ClassRulesV1.PRIORITY) {
            List<Integer> idx = new ArrayList<>();
            for (int i = 0; i < scope.size(); i++) {
                if (ClassRulesV1.matches(c, scope.get(i))) {
                    idx.add(i);
                }
            }
            if (!idx.isEmpty()) {
                matched.put(c, idx);
            }
        }
        FailureClass chosen = FailureClass.UNKNOWN;
        List<FailureClass> also = new ArrayList<>();
        for (FailureClass c : ClassRulesV1.PRIORITY) {
            if (matched.containsKey(c)) {
                if (chosen == FailureClass.UNKNOWN) {
                    chosen = c;
                } else {
                    also.add(c);
                }
            }
        }
        List<String> evidence = chosen == FailureClass.UNKNOWN
                ? tail(scope, step.isPresent())
                : pick(chosen, scope, matched.get(chosen));
        return new AnalysisResult(chosen, also, evidence, Fingerprint.of(evidence),
                step.map(FailingStep::stepName).orElse(null));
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
