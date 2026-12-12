package xh.xianhhh;

/** Run one example by name, or all examples with no arguments. */
public final class Main {
    public static void main(String[] args) throws Exception {
        String selected = args.length == 0 ? "all" : args[0];
        if ("list".equals(selected)) {
            System.out.println("all | inline | assertions | constexpr | reflect-call | reflection | ref-replace | in-out-ref | goto");
            return;
        }
        switch (selected) {
            case "all":
                run("inline"); run("assertions");
                run("constexpr"); run("reflect-call"); run("reflection");
                run("ref-replace"); run("in-out-ref"); run("goto");
                break;
            case "inline": case "assertions": case "constexpr": case "reflect-call": case "reflection":
            case "ref-replace": case "in-out-ref": case "goto":
                run(selected);
                break;
            default: throw new IllegalArgumentException("Unknown example: " + selected + "; use list");
        }
        System.out.println("Examples OK: " + selected);
    }

    private static void run(String name) throws Exception {
        System.out.println("=== " + name + " ===");
        switch (name) {
            case "inline": InlineExamples.main(new String[0]); break;
            case "assertions": BuildChecks.main(new String[0]); break;
            case "constexpr": ConstExprPipeline.main(new String[0]); break;
            case "reflect-call": RefCall.main(new String[0]); break;
            case "reflection": ReflectionDispatch.main(new String[0]); break;
            case "ref-replace": RefReplace.main(new String[0]); break;
            case "in-out-ref": InOutRef.main(new String[0]); break;
            case "goto": GOJUMP.main(new String[0]); break;
            default: throw new AssertionError(name);
        }
    }
}
