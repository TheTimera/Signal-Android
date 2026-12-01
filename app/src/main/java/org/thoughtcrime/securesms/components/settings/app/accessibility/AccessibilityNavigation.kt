/*
 * Copyright 2026 Signal Messenger, LLC
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package org.thoughtcrime.securesms.components.settings.app.accessibility

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import org.signal.appsettings.routes.AppSettingsNavigationEvent
import org.signal.appsettings.routes.AppSettingsRoute
import org.signal.appsettings.routes.close
import org.signal.appsettings.routes.navigateBack
import org.signal.appsettings.routes.navigateTo
import org.signal.core.ui.compose.split.detailEntry
import org.thoughtcrime.securesms.lock.v2.CreateSvrPinActivity

/**
 * Registers the three Accessibility Mode screens with the navigation host.
 *
 * Signal hosts app settings in two places: the fragment nav graph, and [AppSettingsNavigationActivity] once
 * `RemoteConfig.useAppSettingsNavigation` is on. The row that opens the mode lives in the settings list both hosts
 * share, so it appears in both -- but a route only opens where it is registered. Without this file the second host
 * killed the app with "Unknown screen AccessibilityMode" the moment the row was tapped (measured 30.11.2026, with the
 * flag on at the service), and that row is the only way in: no settings, no PIN, no tap pattern, no way to switch the
 * mode on at all.
 *
 * The screens themselves are untouched and keep working through the nav graph; only the wiring is doubled.
 */
fun EntryProviderScope<NavKey>.registerAccessibilityRoutes(parentEventEmitter: (AppSettingsNavigationEvent) -> Unit) {
  detailEntry<AppSettingsRoute.AccessibilityRoute.AccessibilityMode> {
    AccessibilityModeSettingsEntry(parentEventEmitter = parentEventEmitter)
  }

  detailEntry<AppSettingsRoute.AccessibilityRoute.ExitSettings> {
    AccessibilityExitSettingsEntry(parentEventEmitter = parentEventEmitter)
  }

  detailEntry<AppSettingsRoute.AccessibilityRoute.Info> {
    AccessibilityModeInfoContent(onNavigationClick = { parentEventEmitter.navigateBack() })
  }
}

@Composable
private fun AccessibilityModeSettingsEntry(parentEventEmitter: (AppSettingsNavigationEvent) -> Unit) {
  val viewModel: AccessibilityModeSettingsViewModel = viewModel()
  val state by viewModel.state.collectAsState()
  val context = LocalContext.current

  // The fragment does this in onResume, for the same reason: the caregiver can leave to create a PIN or change the
  // exit method, and the screen would otherwise still show the state from before they left.
  LifecycleResumeEffect(Unit) {
    viewModel.refresh()
    onPauseOrDispose { }
  }

  AccessibilityModeSettingsContent(
    state = state,
    onEvent = viewModel::onEvent,
    onNavigationClick = { parentEventEmitter.navigateBack() },
    onExitSettingsClick = { parentEventEmitter.navigateTo(AppSettingsRoute.AccessibilityRoute.ExitSettings) },
    onMoreInformationClick = { parentEventEmitter.navigateTo(AppSettingsRoute.AccessibilityRoute.Info) },
    onCreatePinClick = { context.startActivity(CreateSvrPinActivity.getIntentForPinCreate(context)) },
    // Leaves settings altogether rather than going back one screen, so the caregiver lands on the simplified home
    // screen and sees what they just switched on. Same intent as the fragment's requireActivity().finish().
    onActivated = { parentEventEmitter.close() }
  )
}

@Composable
private fun AccessibilityExitSettingsEntry(parentEventEmitter: (AppSettingsNavigationEvent) -> Unit) {
  val viewModel: AccessibilityExitSettingsViewModel = viewModel()
  val state by viewModel.state.collectAsState()

  AccessibilityExitSettingsContent(
    state = state,
    onEvent = viewModel::onEvent,
    onNavigationClick = { parentEventEmitter.navigateBack() }
  )
}
