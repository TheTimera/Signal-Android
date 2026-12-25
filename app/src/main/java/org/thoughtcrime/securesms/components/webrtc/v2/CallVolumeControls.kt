/*
 * Copyright 2026 Signal Messenger, LLC
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package org.thoughtcrime.securesms.components.webrtc.v2

import android.media.AudioManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.signal.core.ui.compose.IconButtons
import org.thoughtcrime.securesms.R
import org.signal.core.ui.R as CoreUiR

private const val POLL_MILLIS = 1000L

/**
 * Volume up and down for the call itself, as a pair at the screen edge, with the current level
 * between them.
 *
 * Accessibility Mode cannot assume its user finds the volume rocker on the side of a tablet, so the
 * same adjustment is offered on screen. It moves STREAM_VOICE_CALL -- the stream
 * [WebRtcCallActivity] already hands the hardware keys -- so both ways end up on the same scale.
 *
 * Three decisions worth keeping:
 *  - The level is SET to an explicit index rather than nudged with adjustStreamVolume, and read back
 *    afterwards. If the system refuses the change, the bar does not move, which is the truth rather
 *    than a button that pretends.
 *  - No FLAG_SHOW_UI: Android's own volume panel is exactly the popup this mode works to avoid.
 *  - Both buttons keep the same colour at the ends of the scale instead of greying out. A disabled
 *    button reads as broken; the bar next to it already says why nothing moves.
 */
@Composable
fun CallVolumeControls(
  showVolume: Boolean = true,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val audioManager = remember { ContextCompat.getSystemService(context, AudioManager::class.java) } ?: return

  val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL) }
  val minVolume = remember {
    if (Build.VERSION.SDK_INT >= 28) audioManager.getStreamMinVolume(AudioManager.STREAM_VOICE_CALL) else 0
  }

  var volume by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL)) }

  // The hardware keys move the same stream, so the bar has to follow changes it did not cause.
  //
  // Read OFF the main thread. getStreamVolume is a binder call into AudioService, and AudioService
  // waits whenever audioserver does. Measured on the test tablet on 25 December 2026: after an
  // unanswered call Signal switches the audio mode back while the disconnect tone plays, that
  // device's audio driver hangs for 4.6 to 6.7 seconds, and this read on the main thread froze the
  // whole call screen for as long -- in a debug build long enough for Signal's ANR detector to kill
  // the app. Plain Signal does not poll here and never noticed.
  LaunchedEffect(Unit) {
    while (true) {
      delay(POLL_MILLIS)
      volume = withContext(Dispatchers.IO) { audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL) }
    }
  }

  fun setVolume(target: Int) {
    val clamped = target.coerceIn(minVolume, maxVolume)
    audioManager.setStreamVolume(AudioManager.STREAM_VOICE_CALL, clamped, 0)
    volume = audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
  }

  Column(
    verticalArrangement = spacedBy(12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier
  ) {
    // Hidden rather than absent before the call, so the row keeps its place and the microphone
    // indicator below it does not move once the call starts.
    val visible = Modifier.alpha(if (showVolume) 1f else 0f)

    Box(modifier = visible) {
      VolumeLevel(
        volume = volume,
        minVolume = minVolume,
        maxVolume = maxVolume
      )
    }

    Box(modifier = visible) {
      VolumeButton(
        imageVector = ImageVector.vectorResource(id = R.drawable.symbol_plus_circle_24),
        contentDescription = if (showVolume) stringResource(R.string.Accessibility__volume_up) else "",
        // Invisible has to mean inoperable too: alpha does not take the touch target away.
        onClick = { if (showVolume) setVolume(volume + 1) }
      )
    }

    Box(modifier = visible) {
      VolumeButton(
        imageVector = ImageVector.vectorResource(id = R.drawable.accessibility_minus_circle_24),
        contentDescription = if (showVolume) stringResource(R.string.Accessibility__volume_down) else "",
        onClick = { if (showVolume) setVolume(volume - 1) }
      )
    }

  }
}

/**
 * How loud it is right now, and whether it is all the way down. Drawn rather than spoken in numbers:
 * "3 of 5" means nothing without knowing the scale, a filling bar does.
 */
@Composable
private fun VolumeLevel(
  volume: Int,
  minVolume: Int,
  maxVolume: Int
) {
  val span = (maxVolume - minVolume).coerceAtLeast(1)
  val filled = ((volume - minVolume).toFloat() / span).coerceIn(0f, 1f)
  val isSilent = volume <= minVolume

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = spacedBy(8.dp)
  ) {
    Icon(
      imageVector = ImageVector.vectorResource(
        id = if (isSilent) R.drawable.ic_speaker_off_outline_24 else R.drawable.symbol_speaker_fill_white_24
      ),
      contentDescription = null,
      tint = Color.White,
      modifier = Modifier.size(24.dp)
    )

    Box(
      modifier = Modifier
        .width(8.dp)
        .height(96.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(Color.White.copy(alpha = 0.3f))
    ) {
      Box(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .fillMaxHeight(filled)
          .background(Color.White)
      )
    }
  }
}

@Composable
private fun VolumeButton(
  imageVector: ImageVector,
  contentDescription: String,
  onClick: () -> Unit
) {
  val buttonSize = dimensionResource(id = R.dimen.webrtc_button_size)
  val contentColor: Color = colorResource(id = CoreUiR.color.signal_light_colorOnPrimary)

  IconButtons.IconButton(
    onClick = onClick,
    size = buttonSize,
    modifier = Modifier.size(buttonSize),
    colors = IconButtons.iconButtonColors(
      containerColor = MaterialTheme.colorScheme.secondaryContainer,
      contentColor = contentColor
    )
  ) {
    Icon(
      imageVector = imageVector,
      contentDescription = contentDescription,
      modifier = Modifier.size(24.dp),
      tint = contentColor
    )
  }
}
