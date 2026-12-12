package xh.xianhhh.asm;

import java.util.*;

/** Deterministic, process-local diagnostics for optional instance optimization. */
final class InlineDiagnostics {
    enum Outcome { SUCCESS, INELIGIBLE, EVALUATION_FAILED, GENERATION_FAILED, VERIFICATION_FAILED }
    private static final ThreadLocal<List<String>> EVENTS = ThreadLocal.withInitial(ArrayList::new);
    static final String HEADER = "class\tmethod\tline\tinstruction\ttarget\toutcome\treason\n";

    static void record(String owner, String method, int line, int instruction,
                       String target, Outcome outcome, String reason) {
        EVENTS.get().add(clean(owner) + "\t" + clean(method) + "\t" + line + "\t" + instruction
                + "\t" + clean(target) + "\t" + outcome + "\t" + clean(reason));
    }
    static int checkpoint() { return EVENTS.get().size(); }
    static void rollback(int checkpoint) { EVENTS.get().subList(checkpoint, EVENTS.get().size()).clear(); }
    static List<String> snapshot() { return new ArrayList<>(EVENTS.get()); }
    static void merge(List<String> rows) { EVENTS.get().addAll(rows); }
    static void clear() { EVENTS.remove(); }
    static String report() {
        List<String> rows = snapshot();
        Collections.sort(rows);
        return HEADER + String.join("\n", rows) + (rows.isEmpty() ? "" : "\n");
    }
    static String summary() {
        int success = 0, skipped = 0, fallback = 0;
        for (String row : EVENTS.get()) {
            String outcome = row.split("\t", -1)[5];
            if (outcome.equals("SUCCESS")) success++;
            else if (outcome.equals("INELIGIBLE")) skipped++;
            else fallback++;
        }
        return "inline: success=" + success + ", skipped=" + skipped + ", fallback=" + fallback;
    }
    private static String clean(String value) {
        return value == null ? "" : value.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
    }
}
