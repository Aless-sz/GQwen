/*
 * Copyright 2026 GQwen contributors
 * SPDX-License-Identifier: Apache-2.0
 * Added to the Gallery fork; no model, network, or additional permission required.
 */
package com.google.ai.edge.gallery.ui.home

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.R

private const val MIB = 1048576L

internal data class GqwenDeviceSnapshot(
  val model: String,
  val soc: String,
  val abi: String,
  val availableProcessors: Int,
  val totalRamMiB: Long?,
  val availableRamMiB: Long?,
  val appPssMiB: Long?,
  val batteryPercent: Int?,
  val batteryTemperatureTenthsC: Int?,
  val thermalStatus: Int?,
  val vulkanAdvertised: Boolean,
  val npuAdvertised: Boolean,
)

internal fun batteryPercent(level: Int, scale: Int): Int? =
  if (scale > 0 && level in 0..scale) ((level.toLong() * 100) / scale).toInt() else null

private fun readDeviceSnapshot(context: Context): GqwenDeviceSnapshot {
  val am = context.getSystemService(ActivityManager::class.java)
  val memory = am?.let { manager ->
    ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
  }
  val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
  val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
  val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
  val pm = context.getSystemService(PowerManager::class.java)
  return GqwenDeviceSnapshot(
    model = Build.MODEL,
    soc = listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL).joinToString(" "),
    abi = Build.SUPPORTED_ABIS.joinToString(", "),
    availableProcessors = Runtime.getRuntime().availableProcessors(),
    totalRamMiB = memory?.totalMem?.div(MIB),
    availableRamMiB = memory?.availMem?.div(MIB),
    appPssMiB = Debug.getPss().takeIf { it > 0 }?.div(1024L),
    batteryPercent = batteryPercent(level, scale),
    batteryTemperatureTenthsC = battery
      ?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
      ?.takeIf { it != Int.MIN_VALUE },
    thermalStatus = pm?.currentThermalStatus,
    vulkanAdvertised = context.packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION),
    npuAdvertised = context.packageManager.hasSystemFeature("android.hardware.npu"),
  )
}

@Composable
internal fun GqwenDeviceDiagnostics() {
  val context = LocalContext.current
  var snapshot by remember { mutableStateOf<GqwenDeviceSnapshot?>(null) }
  var failed by remember { mutableStateOf(false) }
  Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(stringResource(R.string.gqwen_diag_title), style = MaterialTheme.typography.titleSmall)
    Text(stringResource(R.string.gqwen_diag_scope), style = MaterialTheme.typography.bodySmall)
    OutlinedButton(onClick = {
      try {
        snapshot = readDeviceSnapshot(context.applicationContext)
        failed = false
      } catch (_: RuntimeException) {
        snapshot = null
        failed = true
      }
    }) {
      Text(stringResource(R.string.gqwen_diag_refresh))
    }
    if (failed) Text(stringResource(R.string.gqwen_diag_failed))
    snapshot?.let { s ->
      val unknown = stringResource(R.string.gqwen_diag_unknown)
      val reported = stringResource(R.string.gqwen_diag_reported)
      val notReported = stringResource(R.string.gqwen_diag_not_reported)
      Text(s.model + " · " + s.soc)
      Text(stringResource(R.string.gqwen_diag_cpu, s.abi, s.availableProcessors))
      Text(stringResource(R.string.gqwen_diag_ram, s.availableRamMiB?.toString() ?: unknown, s.totalRamMiB?.toString() ?: unknown))
      Text(stringResource(R.string.gqwen_diag_pss, s.appPssMiB?.toString() ?: unknown))
      Text(stringResource(R.string.gqwen_diag_battery, s.batteryPercent?.let { "$it%" } ?: unknown, s.batteryTemperatureTenthsC?.let { (it / 10.0).toString() + " °C" } ?: unknown))
      val thermal = when (s.thermalStatus) {
        PowerManager.THERMAL_STATUS_NONE -> "0"
        PowerManager.THERMAL_STATUS_LIGHT -> "1"
        PowerManager.THERMAL_STATUS_MODERATE -> "2"
        PowerManager.THERMAL_STATUS_SEVERE -> "3"
        PowerManager.THERMAL_STATUS_CRITICAL -> "4"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "5"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "6"
        else -> unknown
      }
      Text(stringResource(R.string.gqwen_diag_thermal, thermal))
      Text(stringResource(R.string.gqwen_diag_features, if (s.vulkanAdvertised) reported else notReported, if (s.npuAdvertised) reported else notReported))
      Text(stringResource(R.string.gqwen_diag_unverified), style = MaterialTheme.typography.bodySmall)
    }
  }
}
