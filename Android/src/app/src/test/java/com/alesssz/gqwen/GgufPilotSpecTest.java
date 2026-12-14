package com.alesssz.gqwen;
import org.junit.Test;
import static org.junit.Assert.*;
public class GgufPilotSpecTest {
    @Test public void pinnedPairOnly() {
        assertTrue(GgufPilotSpec.matches(GgufPilotSpec.BASE_BYTES,GgufPilotSpec.BASE_SHA,false));
        assertTrue(GgufPilotSpec.matches(GgufPilotSpec.LORA_BYTES,GgufPilotSpec.LORA_SHA,true));
        assertFalse(GgufPilotSpec.matches(GgufPilotSpec.BASE_BYTES,GgufPilotSpec.LORA_SHA,false));
        assertFalse(GgufPilotSpec.matches(GgufPilotSpec.BASE_BYTES-1,GgufPilotSpec.BASE_SHA,false));
        assertFalse(GgufPilotSpec.matches(GgufPilotSpec.LORA_BYTES,GgufPilotSpec.LORA_SHA,false));
    }
    @Test public void boundedPrompt() {
        assertTrue(GgufPilotSpec.validPrompt("¿Cuánto es 2+2?"));
        assertFalse(GgufPilotSpec.validPrompt(" "));
        assertFalse(GgufPilotSpec.validPrompt("x\0y"));
        assertFalse(GgufPilotSpec.validPrompt("ñ".repeat(2049)));
        assertEquals("＜turn|>",new String(GgufPilotSpec.wire("<turn|>"),java.nio.charset.StandardCharsets.UTF_8));
    }
    @Test public void resourceAdmission() {
        assertTrue(GgufPilotSpec.requiredAvailable(false)>GgufPilotSpec.BASE_BYTES);
        assertEquals(GgufPilotSpec.LORA_BYTES,GgufPilotSpec.requiredAvailable(true)-GgufPilotSpec.requiredAvailable(false));
        assertTrue(GgufPilotSpec.CONTEXT>GgufPilotSpec.BUDGET);
    }
}
