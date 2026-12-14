package com.alesssz.gqwen;

import java.nio.charset.StandardCharsets;

/** Only the frozen laboratory pair is admitted by this first mobile pilot. */
public final class GgufPilotSpec {
    private GgufPilotSpec() {}
    public static final long BASE_BYTES = 4977171584L;
    public static final long LORA_BYTES = 34917504L;
    public static final String BASE_SHA = "85a896a047553e842f25297ee5b031d64ff30147d9c4af17b1e4b394cd1fab87";
    public static final String LORA_SHA = "03d5cb2a8a2a345f5436053dc21809090699db1f209363f5d92daf4620173130";
    public static final int CONTEXT = 2048, BUDGET = 384, THREADS = 4;
    public static final long MIB = 1L << 20;
    // Conservative available-memory admission, not a prediction of actual RSS.
    public static long requiredAvailable(boolean adapter) {
        return BASE_BYTES + (adapter ? LORA_BYTES : 0L) + 512 * MIB;
    }
    public static boolean validPrompt(String q) {
        return q != null && !q.trim().isEmpty() && q.indexOf(0) < 0 &&
                q.getBytes(StandardCharsets.UTF_8).length <= 4096;
    }
    public static byte[] wire(String q) {
        if (!validPrompt(q)) throw new IllegalArgumentException("Invalid prompt");
        return q.replace('<', '＜').trim().getBytes(StandardCharsets.UTF_8);
    }
    public static boolean matches(long bytes, String sha, boolean adapter) {
        return bytes == (adapter ? LORA_BYTES : BASE_BYTES) &&
                (adapter ? LORA_SHA : BASE_SHA).equals(sha);
    }
}
