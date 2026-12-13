package com.rfandango.haku_x.ds.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.rfandango.haku_x.R
import com.rfandango.haku_x.data.Updates
import com.rfandango.haku_x.ds.handoff.Handoff
import com.rfandango.haku_x.ui.common.Section

/** Upstream hakuX, the app RetroDX is based on (#77). */
const val UPSTREAM_URL = "https://github.com/rfandango/hakuX"

/** Settings' last section (#77): RetroDX's version, and "Based on hakuX" with a link to it. */
@Composable
fun AboutSection() {
  val context = LocalContext.current
  Section(stringResource(R.string.ds_about_section))
  ListItem(
    headlineContent = { Text(stringResource(R.string.ds_about_app, Updates.installedVersion(context))) },
    supportingContent = { Text(stringResource(R.string.ds_about_app_desc, Handoff.VERSION)) },
  )
  ListItem(
    headlineContent = { Text(stringResource(R.string.ds_about_based)) },
    supportingContent = { Text(stringResource(R.string.ds_about_based_desc, UPSTREAM_URL.removePrefix("https://"))) },
    modifier = Modifier.clickable {
      runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UPSTREAM_URL))) }
    },
  )
}
