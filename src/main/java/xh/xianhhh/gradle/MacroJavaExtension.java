package xh.xianhhh.gradle;

import xh.xianhhh.macro.ConstExprMode;

/** User-facing Gradle configuration for MacroJava. */
public class MacroJavaExtension {
    private boolean enabled = true;
    private int maxArrayElements = 8_388_608;
    private long stepsPerArrayElement = 24L;
    private long maxStepLimit = 300_000_000L;
    private long baseStepLimit = 100_000_000L;
    private boolean shareTemplateArray;
    private boolean checkLegit = true;
    private boolean preserveReflectiveMembers;
    private boolean replaceReflection;
    private boolean checkAccessible = true;
    private ConstExprMode mode = ConstExprMode.SMART;
    private int maxCallDepth = 4096;
    private int workers;
    private boolean showProgress;
    private int inlineMaxAllocatedElements = 65536;
    public int getInlineMaxAllocatedElements() { return inlineMaxAllocatedElements; }
    public void setInlineMaxAllocatedElements(int value) { inlineMaxAllocatedElements = positiveInline(value); }
    private int inlineMaxDepth = 32;
    private int inlineMaxSteps = 100_000;
    private int inlineTimeoutMillis = 1000;
    public int getInlineMaxDepth() { return inlineMaxDepth; }
    public void setInlineMaxDepth(int value) { inlineMaxDepth = positiveInline(value); }
    public int getInlineMaxSteps() { return inlineMaxSteps; }
    public void setInlineMaxSteps(int value) { inlineMaxSteps = positiveInline(value); }
    public int getInlineTimeoutMillis() { return inlineTimeoutMillis; }
    public void setInlineTimeoutMillis(int value) { inlineTimeoutMillis = positiveInline(value); }
    private static int positiveInline(int value) {
        if (value < 1) throw new IllegalArgumentException("inline budget must be positive");
        return value;
    }
    private boolean inline = true;
    private int inlineMaxInstructions = 128;
    private int inlineMaxGrowth = 1024;
    private String inlineExclude = "";

    public boolean isInline() { return inline; }
    public void setInline(boolean value) { inline = value; }
    public int getInlineMaxInstructions() { return inlineMaxInstructions; }
    public void setInlineMaxInstructions(int value) {
        if (value < 1) throw new IllegalArgumentException("inlineMaxInstructions must be positive");
        inlineMaxInstructions = value;
    }
    public int getInlineMaxGrowth() { return inlineMaxGrowth; }
    public void setInlineMaxGrowth(int value) {
        if (value < 1) throw new IllegalArgumentException("inlineMaxGrowth must be positive");
        inlineMaxGrowth = value;
    }
    public String getInlineExclude() { return inlineExclude; }
    public void setInlineExclude(String value) { inlineExclude = value == null ? "" : value; }



    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public int getMaxArrayElements() {
        return maxArrayElements;
    }

    public void setMaxArrayElements(int maxArrayElements) {
        if (maxArrayElements < 1) throw new IllegalArgumentException("maxArrayElements must be greater than 0");
        this.maxArrayElements = maxArrayElements;
    }

    public long getStepsPerArrayElement() {
        return stepsPerArrayElement;
    }

    public void setStepsPerArrayElement(long stepsPerArrayElement) {
        if (stepsPerArrayElement < 0) throw new IllegalArgumentException("stepsPerArrayElement must not be negative");
        this.stepsPerArrayElement = stepsPerArrayElement;
    }

    public long getMaxStepLimit() {
        return maxStepLimit;
    }

    public long getBaseStepLimit() { return baseStepLimit; }
    public void setBaseStepLimit(long baseStepLimit) {
        if (baseStepLimit < 1L) throw new IllegalArgumentException("baseStepLimit must be greater than 0");
        this.baseStepLimit = baseStepLimit;
    }

    public void setMaxStepLimit(long maxStepLimit) {
        if (maxStepLimit < 1_000_000L) throw new IllegalArgumentException("maxStepLimit must be at least 1000000");
        this.maxStepLimit = maxStepLimit;
    }

    public boolean isShareTemplateArray() {
        return shareTemplateArray;
    }

    public void setShareTemplateArray(boolean shareTemplateArray) {
        this.shareTemplateArray = shareTemplateArray;
    }

    public boolean isCheckLegit() {
        return checkLegit;
    }

    public void setCheckLegit(boolean checkLegit) {
        this.checkLegit = checkLegit;
    }

    public boolean isPreserveReflectiveMembers() { return preserveReflectiveMembers; }
    /** Opt in to fast paths for ordinary java.lang.reflect calls; ReflectCall is independent. */
    public boolean isReplaceReflection() { return replaceReflection; }
    /** Check ReflectCall member accessibility during transformation. */
    public boolean isCheckAccessible() { return checkAccessible; }
    public void setCheckAccessible(boolean checkAccessible) { this.checkAccessible = checkAccessible; }
    public void setReplaceReflection(boolean replaceReflection) { this.replaceReflection = replaceReflection; }
    public void setPreserveReflectiveMembers(boolean preserveReflectiveMembers) {
        this.preserveReflectiveMembers = preserveReflectiveMembers;
    }

    public ConstExprMode getMode() { return mode; }
    public void setMode(ConstExprMode mode) {
        if (mode == null) throw new IllegalArgumentException("mode must not be null");
        this.mode = mode;
    }

    public int getMaxCallDepth() { return maxCallDepth; }
    public void setMaxCallDepth(int maxCallDepth) {
        if (maxCallDepth < 1) throw new IllegalArgumentException("maxCallDepth must be greater than 0");
        this.maxCallDepth = maxCallDepth;
    }

    public int getWorkers() { return workers; }
    public void setWorkers(int workers) {
        if (workers < 0 || workers > 256) throw new IllegalArgumentException("workers must be between 0 and 256");
        this.workers = workers;
    }

    public boolean isShowProgress() { return showProgress; }
    public void setShowProgress(boolean showProgress) { this.showProgress = showProgress; }
}
