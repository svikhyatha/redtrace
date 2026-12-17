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

/**
 * Analyzer v0 ("A0"). Looks only at the failing step (whole log if no step is found), picks the
 * first class in fixed priority order that has a matching line, and returns up to 5 evidence lines.
 * For CODE_REGRESSION, surefire class summary lines ("Tests run: ...") are dropped when a line that
 * names the failing test is available. With no class match it returns UNKNOWN and the last
 * non-blank lines before the failure marker. Draft rules, frozen at the commit that adds them.
 */
public final class Analyzer implements Baseline {
    static final int MAX_EVIDENCE = 5;

    @Override
    public String name() {
        return "A0";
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
        Map<FailureClass, List<String>> matched = new EnumMap<>(FailureClass.class);
        for (FailureClass c : ClassRules.PRIORITY) {
            List<String> m = scope.stream().filter(line -> ClassRules.matches(c, line)).toList();
            if (!m.isEmpty()) {
                matched.put(c, m);
            }
        }
        FailureClass chosen = FailureClass.UNKNOWN;
        List<FailureClass> also = new ArrayList<>();
        for (FailureClass c : ClassRules.PRIORITY) {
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
                : pick(chosen, matched.get(chosen));
        return new AnalysisResult(chosen, also, evidence, Fingerprint.of(evidence),
                step.map(FailingStep::stepName).orElse(null));
    }

    private static List<String> pick(FailureClass chosen, List<String> candidates) {
        List<String> c = candidates;
        if (chosen == FailureClass.CODE_REGRESSION) {
            List<String> named = c.stream().filter(l -> !l.contains("Tests run:")).toList();
            if (!named.isEmpty()) {
                c = named;
            }
        }
        List<String> out = new ArrayList<>(new LinkedHashSet<>(c));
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
