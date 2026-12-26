/*
 * Copyright 2026 Signal Messenger, LLC
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package org.thoughtcrime.securesms.accessibility

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.signal.core.util.eventbus.EventBus
import org.signal.core.util.eventbus.ThreadMode
import org.thoughtcrime.securesms.database.SignalDatabase
import org.thoughtcrime.securesms.dependencies.AppDependencies
import org.thoughtcrime.securesms.events.WebRtcViewModel
import org.thoughtcrime.securesms.recipients.RecipientUtil
import java.text.Collator

/**
 * The tile grid is specified up to six contacts (rows of two in portrait, rows of three in
 * landscape); beyond that the squares would shrink below a comfortable target. A cap, not a
 * design statement.
 */
private const val MAX_CONTACTS = 6

/** How long the "call ended" notice stays up. */
const val ENDED_CALL_NOTICE_MILLIS = 10_000L

class AccessibilityHomeViewModel : ViewModel() {

  private val _state = MutableStateFlow(AccessibilityHomeState())
  val state: StateFlow<AccessibilityHomeState> = _state

  /**
   * When the call that is currently running connected, or -1 while none is. Only a call that was
   * actually connected gets a duration -- one that was never picked up gets "Not reached" instead,
   * and only if this device placed it (see [dialing]).
   */
  private var connectedAtMillis = -1L

  /**
   * True from the moment this device places a call until that call connects or ends. Needed because
   * RECIPIENT_UNAVAILABLE alone says too little: Signal also posts it when an INCOMING call times out
   * unanswered (ActiveCallActionProcessorDelegate.handleEnded), and "Not reached" would be false there.
   */
  private var dialing = false

  /**
   * Held so it can be cancelled in [onCleared]. Signal replaced the annotation-driven EventBus with
   * its own in 8.3x: a subscription is an object now, not a registered receiver, so letting go of it
   * is the only way to stop receiving.
   */
  private val callEventSubscription: EventBus.Subscription

  init {
    load()
    callEventSubscription = EventBus.default.subscribeSticky<WebRtcViewModel>(ThreadMode.MAIN, ::onCallEvent)
  }

  override fun onCleared() {
    callEventSubscription.unsubscribe()
  }

  /**
   * Reads the tiles. Call this again whenever the screen comes back into view: names follow their
   * recipient, so a nickname set in the meantime would otherwise never arrive.
   */
  fun load() {
    viewModelScope.launch(Dispatchers.IO) {
      val context = AppDependencies.application
      val contacts = mutableListOf<AccessibilityContact>()

      // Strangers never become a tile: anyone who has the number could otherwise put themselves on
      // this screen by sending one message. The check is the one Signal applies to incoming calls.
      // No limit on the query, because it runs before the check -- with a limit of six, strangers
      // would still push accepted contacts off the screen. The loop stops at six instead.
      val threadTable = SignalDatabase.threads
      threadTable.readerFor(
        threadTable.getRecentConversationList(
          0, // limit -- none, see above
          false, // includeInactiveGroups
          true, // individualsOnly -- a simplified video call surface has no use for group threads
          false, // groupsOnly
          true, // hideV1Groups
          true, // hideSms
          true // hideSelf -- calling yourself is not a useful tile
        )
      ).use { reader ->
        var record = reader.getNext()
        while (record != null && contacts.size < MAX_CONTACTS) {
          val recipient = record.recipient.resolve()
          if (RecipientUtil.isCallRequestAccepted(recipient)) {
            contacts += AccessibilityContact(id = recipient.id, name = recipient.getDisplayName(context), color = recipient.avatarColor)
          }
          record = reader.getNext()
        }
      }

      // The reader returns recency order, which would shuffle the tiles after every call. A fixed
      // alphabetical order keeps every contact where the person learned to find it. Collator, so
      // umlauts and case sort the way the device locale expects.
      contacts.sortWith(compareBy(Collator.getInstance(), AccessibilityContact::name))

      _state.update { it.copy(loading = false, contacts = contacts) }
    }
  }

  /** Takes the notice down once it has had its time. */
  fun dismissEndedCall() {
    _state.update { it.copy(endedCall = null) }
  }

  /**
   * Signal publishes call state as a sticky EventBus event -- the same source its own job constraints
   * read to tell whether a call is running. Subscribing here rather than reading the call log keeps
   * the duration the one the call screen itself counted.
   *
   * Sticky delivery means the last event arrives again on subscription. That is harmless: without a
   * CALL_CONNECTED seen in this process [connectedAtMillis] stays -1, and no notice is raised.
   */
  private fun onCallEvent(event: WebRtcViewModel) {
    when {
      event.state == WebRtcViewModel.State.CALL_CONNECTED -> {
        dialing = false
        if (connectedAtMillis == -1L) {
          connectedAtMillis = if (event.callConnectedTime > 0) event.callConnectedTime else System.currentTimeMillis()
        }
      }

      // The same call, still running: the call screen says "Reconnecting" and keeps counting.
      event.state == WebRtcViewModel.State.CALL_RECONNECTING -> Unit

      // Every other state ends the call, rather than a list of the orderly endings. That list named
      // five of them and missed the disorderly ones -- a network failure above all, which also
      // drops the sticky event, so nothing arrives afterwards either. A missed ending does not
      // merely skip one notice: connectedAtMillis stays set, and the NEXT call is then measured
      // from the previous call's start, which is how a three second call came to show minutes.
      connectedAtMillis != -1L -> {
        val now = System.currentTimeMillis()
        _state.update {
          it.copy(
            endedCall = AccessibilityEndedCall(
              durationMillis = now - connectedAtMillis,
              endedAtMillis = now
            )
          )
        }
        connectedAtMillis = -1L

        // The other side may have become a contact, or their name may have changed while talking.
        load()
      }

      // This device is dialing. CALL_RINGING is posted only by OutgoingCallActionProcessor, when the
      // other side starts ringing; CALL_OUTGOING covers the moment before that.
      event.state == WebRtcViewModel.State.CALL_OUTGOING || event.state == WebRtcViewModel.State.CALL_RINGING -> dialing = true

      // Nobody picked up (TIMEOUT), the other side hung up before answering, or the line was busy.
      // Hanging up oneself while it still rings ends in CALL_DISCONNECTED instead and gets no notice:
      // the person ended it, there is nothing to explain.
      dialing && (event.state == WebRtcViewModel.State.RECIPIENT_UNAVAILABLE || event.state == WebRtcViewModel.State.CALL_BUSY) -> {
        dialing = false
        val now = System.currentTimeMillis()
        _state.update { it.copy(endedCall = AccessibilityEndedCall(durationMillis = 0L, endedAtMillis = now, reached = false)) }
      }

      // Any other ending of a dialed call, the user's own hang-up above all. CALL_PRE_JOIN is the lobby,
      // which comes before dialing, not after it.
      event.state != WebRtcViewModel.State.CALL_PRE_JOIN -> dialing = false
    }
  }
}
