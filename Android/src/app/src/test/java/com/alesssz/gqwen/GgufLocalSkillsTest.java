package com.alesssz.gqwen;
import org.junit.Test;
import static org.junit.Assert.*;
public class GgufLocalSkillsTest {
    @Test public void multiplication() { assertTrue(GgufLocalSkills.answer("/calc 25 * 16").startsWith("400 ·")); }
    @Test public void naturalSpanish() { assertTrue(GgufLocalSkills.answer("¿Cuánto es 25 * 16?").startsWith("400 ·")); }
    @Test public void decimalExact() { assertTrue(GgufLocalSkills.answer("0,1 + 0,2").startsWith("0.3 ·")); }
    @Test public void repeatingDivision() { assertTrue(GgufLocalSkills.answer("1 / 3").startsWith("≈ 0.333")); }
    @Test public void zeroDivision() { assertTrue(GgufLocalSkills.answer("/calc 1 / 0").contains("cero")); }
    @Test public void codeIsNotExecuted() { assertNull(GgufLocalSkills.answer("Runtime.getRuntime().exec(\"id\")")); }
    @Test public void freeTextFallsBack() { assertNull(GgufLocalSkills.answer("Enséñame Python")); }
    @Test public void malformedCommandNotPassedToModel() { assertTrue(GgufLocalSkills.answer("/calc 1 + 2 + 3").startsWith("Usa")); }
}
