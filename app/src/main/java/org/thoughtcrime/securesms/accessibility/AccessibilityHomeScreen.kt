/*
 * Copyright 2026 Signal Messenger, LLC
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package org.thoughtcrime.securesms.accessibility

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import org.signal.core.models.recipients.RecipientId
import org.signal.core.ui.compose.Dialogs
import org.signal.core.ui.compose.SignalIcons
import org.signal.core.ui.compose.statusBarsCompat
import org.signal.core.ui.compose.systemBarsCompat
import org.signal.core.util.CharacterIterable
import org.signal.core.util.EllapsedTimeFormatter
import org.thoughtcrime.securesms.R
import org.thoughtcrime.securesms.conversation.colors.AvatarColorPair
import org.thoughtcrime.securesms.keyvalue.AccessibilityCorner

/** Upper bound for a contact tile. With more contacts the squares shrink to fit, never overflow. */
private val TILE_MAX_SIZE = 300.dp

/** Gap between tiles within a row and between the rows. */
private val TILE_SPACING = 24.dp

/** Reserved for the "call ended" notice, so the tiles do not move when it comes and goes. */
private val NOTICE_HEIGHT = 108.dp

/**
 * How long after a call's end the notice may still start. Generous against the 4 to 8 seconds the
 * test tablet's call screen takes to close; short enough that nobody coming back later is told
 * about a call from earlier.
 */
private const val ENDED_CALL_NOTICE_MAX_WAIT_MILLIS = 60_000L

/** How big the invisible exit target is. Large enough to hit, small enough to miss by accident. */
private val EXIT_TARGET_SIZE = 84.dp

/**
 * The whole app while Accessibility Mode is on: one tile per contact, and tapping one goes straight
 * into Signal's own call lobby. The lobby already shows who is about to be called and asks for a
 * second tap on "Start Video Call", so a confirmation screen of our own sat in front of it saying
 * the same thing twice.
 *
 * Exactly one way back out is offered, matching the configured method:
 *  - PIN method: an overflow button in the top right, which asks for the Signal PIN.
 *  - Tap method: nothing visible at all, just the hidden tap pattern followed by a confirmation.
 *
 * Showing both at once would defeat the point -- the tap pattern is only worth anything while it is
 * the *only* way out, and a visible button next to it would hand the device back to anyone.
 */
@Composable
fun AccessibilityHomeScreen(
  state: AccessibilityHomeState,
  pinExitEnabled: Boolean,
  exitCorner: AccessibilityCorner,
  exitTapCount: Int,
  exitTapWindowMillis: Int,
  onCallClick: (RecipientId) -> Unit,
  onExit: () -> Unit,
  onEndedCallExpired: () -> Unit
) {
  var showPinDialog by remember { mutableStateOf(false) }
  var showTapConfirmation by remember { mutableStateOf(false) }

  // Swallows the system back gesture: this is the only screen the mode has, leaving the app is what
  // the configured exit method is for, and a stray back press must not drop the user onto the
  // launcher with no way of finding Signal again.
  BackHandler { }

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.surface
  ) {
    ContactPicker(
      state = state,
      pinExitEnabled = pinExitEnabled,
      exitCorner = exitCorner,
      exitTapCount = exitTapCount,
      exitTapWindowMillis = exitTapWindowMillis,
      onContactSelected = { onCallClick(it.id) },
      onOverflowClick = { showPinDialog = true },
      onTapPatternCompleted = { showTapConfirmation = true },
      onEndedCallExpired = onEndedCallExpired
    )
  }

  if (showPinDialog) {
    AccessibilityExitDialog(
      onDismiss = { showPinDialog = false },
      onLeave = {
        showPinDialog = false
        onExit()
      }
    )
  }

  if (showTapConfirmation) {
    Dialogs.SimpleAlertDialog(
      title = stringResource(R.string.Accessibility__leave_accessibility_mode_question),
      body = stringResource(R.string.Accessibility__leave_brings_back_full_app),
      confirm = stringResource(R.string.Accessibility__leave),
      dismiss = stringResource(R.string.Accessibility__cancel),
      onConfirm = {
        showTapConfirmation = false
        onExit()
      },
      onDismiss = { showTapConfirmation = false }
    )
  }
}

/**
 * "Call ended" and how long it lasted, for [ENDED_CALL_NOTICE_MILLIS] after hanging up -- or "Not
 * reached" when a call this device placed was never picked up.
 *
 * Holds its height even when there is nothing to say. The alternative -- appearing and disappearing
 * above the tiles -- would move the tiles twice per call, and this screen's whole point is that the
 * target stays where it was.
 *
 * The time counts from the moment this screen is actually in front again, not from the end of the
 * call. Measured on the test tablet on 25 December 2026: after an unanswered call the call screen
 * stays up for 4 to 8 seconds, because switching the audio mode back while the disconnect tone plays
 * hangs that device's audio driver (once long enough for Android to kill audioserver). Counted from
 * the end of the call, "Not reached" was on screen for about 4 of its 10 seconds.
 */
@Composable
private fun EndedCallNotice(
  endedCall: AccessibilityEndedCall?,
  onExpired: () -> Unit
) {
  // Per notice: a new call starts its own count.
  var shownAtMillis by remember(endedCall) { mutableStateOf<Long?>(null) }

  // Runs when the screen comes back to the front, and again when a notice arrives while it already
  // is -- the call screen can close before or after the call's last state change, both happen.
  LifecycleResumeEffect(endedCall) {
    if (endedCall != null && shownAtMillis == null) {
      val now = System.currentTimeMillis()
      if (now - endedCall.endedAtMillis > ENDED_CALL_NOTICE_MAX_WAIT_MILLIS) {
        // Back here long after the call: a notice about it would only confuse.
        onExpired()
      } else {
        shownAtMillis = now
      }
    }
    onPauseOrDispose { }
  }

  LaunchedEffect(shownAtMillis) {
    val shown = shownAtMillis ?: return@LaunchedEffect
    delay((ENDED_CALL_NOTICE_MILLIS - (System.currentTimeMillis() - shown)).coerceAtLeast(0L))
    onExpired()
  }

  // Before the screen is in front nobody sees it either way; afterwards, the remaining time decides.
  val remaining = endedCall?.let { shownAtMillis?.let { ENDED_CALL_NOTICE_MILLIS - (System.currentTimeMillis() - it) } ?: ENDED_CALL_NOTICE_MILLIS }

  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier.height(NOTICE_HEIGHT)
  ) {
    if (endedCall != null && (remaining ?: 0L) > 0L && !endedCall.reached) {
      // A call this device placed that was never picked up: no duration, just the plain fact. Same
      // place and colour as "Call ended", so the tiles do not move and the eye finds it where it looks.
      Text(
        text = stringResource(R.string.Accessibility__not_reached),
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.error
      )
    } else if (endedCall != null && (remaining ?: 0L) > 0L) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          // "Call ended" rather than "Video call ended": an incoming call can be voice only, and
          // the notice does not know which it was.
          text = stringResource(R.string.Accessibility__call_ended),
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.error
        )

        Text(
          // Seconds, despite the name: fromDurationMillis divides by 3600 and 60, and Signal's own
          // call screen feeds it the elapsed seconds. Passing millis showed 14:27:18 for a 52
          // second call.
          text = EllapsedTimeFormatter.fromDurationMillis(endedCall.durationMillis / 1000)?.toString() ?: stringResource(R.string.Accessibility__no_duration),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.padding(top = 8.dp)
        )
      }
    }
  }
}

@Composable
private fun ContactPicker(
  state: AccessibilityHomeState,
  pinExitEnabled: Boolean,
  exitCorner: AccessibilityCorner,
  exitTapCount: Int,
  exitTapWindowMillis: Int,
  onContactSelected: (AccessibilityContact) -> Unit,
  onOverflowClick: () -> Unit,
  onTapPatternCompleted: () -> Unit,
  onEndedCallExpired: () -> Unit
) {
  Box(modifier = Modifier.fillMaxSize()) {
    when {
      state.loading -> {
        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
      }

      state.contacts.isEmpty() -> {
        Text(
          text = stringResource(R.string.Accessibility__no_contacts_yet),
          style = MaterialTheme.typography.headlineSmall,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .align(Alignment.Center)
            .padding(48.dp)
        )
      }

      else -> {
        // The tiles are identical squares in a centred grid, so no name length can change a tile's
        // size. Portrait stacks them in rows of two (up to three contacts: a single column),
        // landscape in rows of three; an incomplete last row stays centred. The square size is
        // whatever fits the screen, capped so a single tile does not balloon.
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val portrait = maxHeight > maxWidth
          val count = state.contacts.size
          val perRow = if (portrait) {
            if (count <= 3) 1 else 2
          } else {
            count.coerceAtMost(3)
          }
          val rowCount = (count + perRow - 1) / perRow
          val tileSize = minOf(
            (maxWidth - TILE_SPACING * (perRow + 1)) / perRow,
            (maxHeight - NOTICE_HEIGHT - TILE_SPACING * (rowCount + 1)) / rowCount,
            TILE_MAX_SIZE
          )

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.Center)
          ) {
            // Laid out above the tiles but without moving them: the notice and its placeholder are
            // the same height, so a tile never shifts under a finger that is already on its way.
            EndedCallNotice(
              endedCall = state.endedCall,
              onExpired = onEndedCallExpired
            )

            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(TILE_SPACING)
            ) {
              state.contacts.chunked(perRow).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(TILE_SPACING)) {
                  row.forEach { contact ->
                    ContactTile(
                      contact = contact,
                      onClick = { onContactSelected(contact) },
                      modifier = Modifier.size(tileSize)
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    if (pinExitEnabled) {
      IconButton(
        onClick = onOverflowClick,
        modifier = Modifier
          .align(Alignment.TopEnd)
          // Without the inset the button sits inside the status bar; the extra padding then keeps
          // it clear of the screen edges rather than hugging the corner.
          .windowInsetsPadding(WindowInsets.statusBarsCompat)
          .padding(top = 24.dp, end = 24.dp)
      ) {
        Icon(
          imageVector = SignalIcons.MoreVertical.imageVector,
          contentDescription = stringResource(R.string.Accessibility__more_options),
          tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    } else {
      ExitTapTarget(
        tapCount = exitTapCount,
        tapWindowMillis = exitTapWindowMillis,
        onCompleted = onTapPatternCompleted,
        modifier = Modifier
          .align(
            when (exitCorner) {
              AccessibilityCorner.TOP_LEFT -> Alignment.TopStart
              AccessibilityCorner.TOP_RIGHT -> Alignment.TopEnd
              AccessibilityCorner.BOTTOM_LEFT -> Alignment.BottomStart
              AccessibilityCorner.BOTTOM_RIGHT -> Alignment.BottomEnd
            }
          )
          // Inside the system bars, not under them. Measured on 4.10.2026: the bottom corners were
          // 84x36 instead of 84x84, because the lower 48.dp sat beneath the navigation bar -- three
          // taps 4.dp above the remaining strip did nothing. The top corners measured full size but
          // their upper 24.dp lay under the status bar, where a tap pulls down the shade instead.
          .windowInsetsPadding(WindowInsets.systemBarsCompat)
      )
    }
  }
}

/**
 * The whole tile is the button. Accessibility Mode only ever starts a video call, so a separate
 * control would just be a smaller target for the same single action.
 */
@Composable
private fun ContactTile(
  contact: AccessibilityContact,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    onClick = onClick,
    modifier = modifier,
    shape = RoundedCornerShape(24.dp),
    color = MaterialTheme.colorScheme.surfaceVariant
  ) {
    // The caller fixes the tile to a square, so the avatar takes whatever height the name leaves
    // over, and a short name can no longer shrink the tile around itself.
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier
        .fillMaxSize()
        .padding(16.dp)
    ) {
      // A lettered circle instead of the profile photo: the photo is whatever the contact picked
      // for themselves, while one large letter in the contact's own colour stays readable and
      // tells the tiles apart at a distance. First grapheme, not first char, so emoji cannot tear.
      // The colours come as Signal's own pair -- the backgrounds are pastel, so only the matching
      // dark foreground keeps the letter legible.
      val letter = remember(contact.name) {
        CharacterIterable(contact.name.trim()).firstOrNull()?.uppercase() ?: "?"
      }
      val context = LocalContext.current
      val colors = remember(contact.color) { AvatarColorPair.create(context, contact.color) }

      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .weight(1f)
          .aspectRatio(1f)
          .clip(CircleShape)
          .background(Color(colors.backgroundColor))
      ) {
        Text(
          text = letter,
          color = Color(colors.foregroundColor),
          fontSize = 72.sp,
          style = MaterialTheme.typography.headlineLarge
        )
      }

      Text(
        text = contact.name,
        style = MaterialTheme.typography.headlineSmall,
        fontSize = 28.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 16.dp)
      )
    }
  }
}

/**
 * Invisible and unlabelled on purpose: the person using the device should not discover it, while the
 * caregiver knows where it is because they chose the corner themselves.
 */
@Composable
private fun ExitTapTarget(
  tapCount: Int,
  tapWindowMillis: Int,
  onCompleted: () -> Unit,
  modifier: Modifier = Modifier
) {
  var tapTimes by remember(tapCount, tapWindowMillis) { mutableStateOf(emptyList<Long>()) }
  val interactionSource = remember { MutableInteractionSource() }

  Box(
    modifier = modifier
      .size(EXIT_TARGET_SIZE)
      .clickable(
        interactionSource = interactionSource,
        indication = null
      ) {
        // elapsedRealtime rather than currentTimeMillis: a clock change must not open the lock.
        val now = SystemClock.elapsedRealtime()
        val recent = (tapTimes + now).filter { now - it <= tapWindowMillis }

        if (recent.size >= tapCount) {
          tapTimes = emptyList()
          onCompleted()
        } else {
          tapTimes = recent
        }
      }
  )
}
