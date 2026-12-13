package com.rfandango.haku_x.ds.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.widget.Toast
import com.rfandango.haku_x.R
import com.rfandango.haku_x.ui.common.OnboardingCard
import com.rfandango.haku_x.ui.common.OnboardingLead
import com.rfandango.haku_x.ui.common.OnboardingNote
import com.rfandango.haku_x.ui.common.OnboardingPage
import com.rfandango.haku_x.ui.driver.GpuDriverViewModel

/**
 * The first start's second step (#77), after the games folder: the graphics driver. The recommended
 * one for this device downloaded (where there is one), a driver file chosen with Android's file
 * picker, or the system driver kept: the same choices as Settings, GPU driver (GpuDriverViewModel).
 * Finish once one is chosen.
 */
@Composable
fun DriverSetupScreen(onDone: () -> Unit, vm: GpuDriverViewModel = viewModel()) {
  val s by vm.state.collectAsStateWithLifecycle()
  val notice by vm.notice.collectAsStateWithLifecycle()
  val context = LocalContext.current
  LaunchedEffect(notice) {
    notice?.let {
      Toast.makeText(context, it, Toast.LENGTH_LONG).show()
      vm.noticeShown()
    }
  }
  val pickZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
    if (uri != null) vm.add(uri)
  }
  val enabled = !s.loading && !s.busy
  val inUse = when {
    s.loading -> null
    s.inUse != null -> s.drivers.firstOrNull { it.path == s.inUse }?.let(GpuDriverViewModel::label)
    s.orphan != null -> GpuDriverViewModel.label(s.orphan!!)
    else -> stringResource(R.string.gpu_driver_system_choice)
  }

  OnboardingPage(stringResource(R.string.ds_driver_setup_title)) {
    OnboardingLead(stringResource(R.string.ds_driver_setup_lead))
    Box(Modifier.fillMaxWidth().height(4.dp)) {
      if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    s.recommended?.let { d ->
      OnboardingCard(stringResource(R.string.ds_driver_setup_recommended)) {
        Text(d.name, style = MaterialTheme.typography.titleMedium)
        Text(
          stringResource(R.string.ds_driver_download_desc, d.device, d.releasePage.removePrefix("https://")),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = vm::downloadRecommended, enabled = enabled) {
          Text(stringResource(R.string.ds_driver_setup_download))
        }
      }
    }
    OnboardingCard(stringResource(R.string.ds_driver_setup_file)) {
      Text(
        stringResource(R.string.ds_driver_setup_file_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedButton(
        onClick = { pickZip.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
        enabled = enabled,
      ) {
        Text(stringResource(R.string.ds_driver_setup_choose))
      }
    }
    OnboardingCard(stringResource(R.string.ds_driver_setup_system)) {
      Text(
        stringResource(R.string.ds_driver_setup_system_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedButton(onClick = vm::useSystem, enabled = enabled) {
        Text(stringResource(R.string.ds_driver_setup_use_system))
      }
    }
    if (s.chosen && inUse != null) OnboardingNote(stringResource(R.string.ds_driver_setup_in_use, inUse))
    Spacer(Modifier.height(8.dp))
    Button(onClick = onDone, enabled = s.chosen && enabled, modifier = Modifier.align(Alignment.End)) {
      Text(stringResource(R.string.ds_driver_setup_finish))
    }
  }
}
