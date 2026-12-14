package com.google.ai.edge.gallery.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GqwenDeviceDiagnosticsTest {
  @Test fun batteryPercentageUsesReportedScale() {
    assertEquals(50, batteryPercent(1, 2))
    assertEquals(100, batteryPercent(100, 100))
    assertEquals(0, batteryPercent(0, 100))
    assertEquals(33, batteryPercent(1, 3))
  }

  @Test fun missingAndInvalidBatteryValuesAreUnknown() {
    assertNull(batteryPercent(-1, 100))
    assertNull(batteryPercent(1, 0))
    assertNull(batteryPercent(101, 100))
    assertNull(batteryPercent(1, -1))
  }
}
