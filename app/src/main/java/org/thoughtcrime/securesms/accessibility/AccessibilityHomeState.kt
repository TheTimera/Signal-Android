/*
 * Copyright 2026 Signal Messenger, LLC
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package org.thoughtcrime.securesms.accessibility

import androidx.compose.runtime.Immutable
import org.signal.core.models.recipients.RecipientId
import org.thoughtcrime.securesms.conversation.colors.AvatarColor

/**
 * One tile on the Accessibility Mode home screen. Only plain values are carried across, so the
 * state stays comparable; the tile draws a lettered circle from them rather than loading a photo.
 */
@Immutable
data class AccessibilityContact(
  val id: RecipientId,
  val name: String,
  val color: AvatarColor
)

/**
 * The call that just ended, while it is still worth saying so.
 *
 * [endedAtMillis] is when the call ended. The notice's own ten seconds count from when the home screen
 * is in front again (see EndedCallNotice); [endedAtMillis] only decides whether it is still worth
 * showing at all, so nobody returning much later is told about an old call.
 */
@Immutable
data class AccessibilityEndedCall(
  val durationMillis: Long,
  val endedAtMillis: Long,
  /**
   * False for a call this device placed that nobody picked up, or that met a busy line. There is no
   * duration to show then, and without a notice at all the person is back on the tiles after a
   * minute of ringing with no way to tell "nobody answered" from "something broke".
   */
  val reached: Boolean = true
)

@Immutable
data class AccessibilityHomeState(
  val loading: Boolean = true,
  val contacts: List<AccessibilityContact> = emptyList(),
  val endedCall: AccessibilityEndedCall? = null
)
