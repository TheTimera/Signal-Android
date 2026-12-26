# Signal Android — Accessibility Mode

A fork of [Signal for Android](https://github.com/signalapp/Signal-Android) that adds **Accessibility Mode**: a radically simplified surface for video calls, for someone who cannot operate the full Signal app. A relative sets it up on a shared tablet; from then on the whole app is one large tile per contact. Tapping a tile goes into Signal's own call lobby. There is exactly one way back out — the Signal PIN, or a hidden tap pattern.

It **simplifies**; it does not lock the device down.

> **This is not the official Signal app.** It is an independent, personal fork — a modified version of Signal 8.40.2. It is not provided, endorsed, vetted, approved or secured by Signal Messenger, LLC, and nothing here should be read as a statement by them. It comes with **no warranty of any kind**. For the real app, go to [signal.org](https://signal.org/android/apk/).
>
> Note that the build keeps Signal's name, launcher icon and application id. **On the device it is indistinguishable from Signal** — this notice does not reach the person holding the tablet.

| | |
|---|---|
| Code | branch [`accessibility-mode`](../../tree/accessibility-mode), on top of Signal **8.40.2** |
| Design rationale | [`ACCESSIBILITY_MODE.md`](../../blob/accessibility-mode/ACCESSIBILITY_MODE.md) |
| Languages | English, German |
| Licence | AGPL-3.0-only, same as Signal |

---

## Screenshots

The whole app, while the mode is on — the home screen, and what one tap on a tile leads to:

<div align="center">
  <img src="docs/screenshots/home-tiles.png" width="45%" alt="The home screen of Accessibility Mode: one large square tile with a contact's initial and name, and a three-dot overflow button in the top right corner." />
  <img src="docs/screenshots/call-lobby.png" width="45%" alt="The call lobby: the contact's name and initials centred over the camera preview, with a coral back-arrow button and a green Start Video Call button." />
</div>

<sub>Android 11 emulator, 1280 × 800, with one contact set up — hence the single tile.</sub>

---

## What the person using the device sees

**The app starts on contact tiles.** No chat list, no tabs, no conversation menus — large squares with an avatar and a name. One tap starts a call. The system Back button does nothing. The only other thing on the screen is the way back out: a ⋮ button when the Signal PIN is the lock, nothing visible at all when the tap pattern is.

<details><summary>In detail</summary>

Up to six one-to-one contacts, taken from the six most recent conversations with people you have accepted. A stranger who writes does not get a tile until you accept them in the full app. The layout is one tile per row in portrait up to three contacts and two per row above that; in landscape up to three per row. More than six and the squares would shrink below a comfortable target, so six is a cap, not a design statement.

The tiles are sorted **alphabetically**, not by recency, so a contact stays where the person learned to find it instead of moving after every call. Groups, SMS threads and "Note to self" are left out. Names follow the recipient, so a nickname set later arrives the next time the screen comes back into view. If there is no conversation yet, the screen says so instead of showing an empty grid.

</details>

**A tap opens the call lobby, it does not dial.** The person sees who they are about to call and their own camera picture, with two buttons: a green **Start Video Call** and a coral back arrow. Nothing happens until one of them is pressed.

<details><summary>In detail</summary>

The tile enters Signal's own pre-join lobby rather than placing the call directly — a deliberate stop between "I touched something" and "it is ringing".

The two colours are Signal's own call resources, not new ones: the green is `webrtc_answer_background`, the same resource as Signal's "Answer" button; the coral is `webrtc_hangup_background`, the same as "Decline" and "End call". The lobby asks the same pair of questions one step earlier, so it is coloured the same way.

If the caregiver switched the camera or microphone button on, those appear in the lobby too — the lobby is not limited to two buttons by construction, only by the shipped defaults.

While it rings, the avatar and name stay **centred**, reusing the lobby's own header. Signal's normal bar moves both into the top left corner the moment the call button is tapped, which makes the screen look as though something was lost.

If nobody picks up, or the other side is busy, the tile screen says **Not reached** for a moment, so the person can tell that from something being broken.

</details>

**Outgoing calls are video only.** During a call there is one large, labelled **End Video Call** button (**End Call** while this device sends no video) and a volume column. Camera off, mute, camera switch and screen sharing are not there — unless the caregiver switches each one on.

<details><summary>In detail</summary>

An *incoming* call arrives as whatever the caller placed: a voice call stays a voice call, and the mode cannot turn it into a video call, because the other side is not sending video. ⚠️ With the camera button hidden — the default — the person then has no way to turn their own camera on for the rest of that call.

The call *actions* are labelled pills: symbol first, words inside the button. Signal's own call screen uses a bare circle with a caption underneath, which asks the user to connect two things that are drawn apart, and to know that a dropped handset means "end call". The secondary controls — the lobby's back arrow, the two volume buttons, the camera switch, screen sharing — stay round icon buttons.

The call info sheet cannot be dragged open, and its drag handle is gone with it: a handle that opens nothing is a promise the sheet no longer keeps. The microphone indicator itself is Signal's own; what the mode changes is where the other side's sits, so that it does not collide with a self view pinned to the same corner.

Your own picture sits in the caregiver's chosen corner and cannot be dragged, because an accidental drag would move it somewhere the person cannot move it back from.

</details>

**The volume is two big buttons.** Calls start at a set level (80 % by default) and, by default, on the speaker — a tablet held at arm's length is not held against an ear.

<details><summary>In detail</summary>

The level is stored as a **percentage**, not as a volume index: the device scale has five steps on one tablet and fifteen on the next, so a stored index would mean something different on each. It is also never set to silence, even if the scale's bottom is zero.

The volume buttons are present from the lobby onwards, but invisible until the call connects: there is nothing to turn up yet, and holding their place stops the whole group from shifting when the call starts. They fade with the same sheet state as the top bar, so with "Always show call controls" off everything disappears together.

⚠️ Forcing the speaker selects the speakerphone on every connect regardless of what else is attached, and the mode removes Signal's audio-output button — so on a device with a headset there is no way back to it.

</details>

**Incoming calls fill the screen.** Decline and Answer, nothing else — unless the caregiver adds "Answer without video". While the mode is on, message notifications stay hidden by default; incoming calls still ring. On a locked tablet the call can be answered or declined without unlocking it.

<details><summary>In detail</summary>

There is no back arrow on the answer screen. Signal's back action finishes the call activity rather than shrinking it to a corner, so the answer screen would vanish while the phone kept ringing — and while Signal is in the foreground the mode puts the ringing notification on a quiet channel, so there would be no banner to get back to it. In the background the call keeps Signal's normal channel and its full-screen notification.

Hiding message notifications is the one switch whose **off** position reopens a path rather than merely adding a button: tapping a message notification lands in the full Signal app, past the PIN and the tap pattern. Calls are not affected; Signal builds those on a different channel.

</details>

---

## What the caregiver sets up

The mode is switched on in **Signal → Settings → Accessibility mode**, which is also where every exception lives. The way-out setting comes first, then the switches; the **Turn on Accessibility mode** button sits at the bottom of the page, so the device is configured before it changes behaviour.

<div align="center">
  <img src="docs/screenshots/settings-mode.png" width="45%" alt="The top of the Accessibility mode settings page: how to exit, always show call controls, hide message notifications, and four of the per-button exceptions, inside Signal's two-pane settings screen." />
  <img src="docs/screenshots/settings-mode-bottom.png" width="45%" alt="The bottom of the same page: microphone and camera-switch buttons, turn the camera back on by itself, self-view corner, speaker, starting volume, screen sharing, and the blue Turn on Accessibility mode button." />
</div>

<sub>⚠️ These two shots are one particular configuration, not the shipped defaults — "Always show call controls" is off here and the self view is in the top right, where the defaults are on and bottom right.</sub>

Pressing that button asks for the Signal PIN, if the PIN is the chosen way out: the dialog will not let you continue until the PIN is right. With no PIN on the device it instead offers the tap pattern or creating a PIN, and with the tap pattern chosen it only warns — in both of those cases there is nothing to verify. The same dialog links to a page explaining what the mode is and which of the two locks to choose.

<div align="center">
  <img src="docs/screenshots/turn-on.png" width="45%" alt="The dialog shown when switching the mode on: This is Accessibility mode, with a Signal PIN field, a warning that a forgotten PIN cannot be recovered, and a greyed-out Got it button." />
  <img src="docs/screenshots/info.png" width="45%" alt="The About Accessibility mode page explaining who the mode is for, who should set it up, the two ways of locking the settings, and a Tips section." />
</div>

| Setting | Default | What it does |
|---|---|---|
| Always show call controls | on | Buttons stay on screen for the whole call instead of fading out |
| Hide message notifications | on | No message or missed-call notifications while the mode is on. Incoming calls still ring |
| Camera button | off | Adds a camera on/off button to the call screen |
| Answer without video button | off | Adds a button for answering an incoming video call with the camera off |
| Microphone button | off | Adds a mute button to the call screen |
| Camera switch button | off | Adds front/rear switching |
| Turn the camera back on by itself | on | Brings the camera back after the screen locked or a remote-maintenance session ended |
| Position of your own picture | bottom right | Which corner the self view sits in |
| Always use the speaker | on | Every call goes to the speakerphone on connect |
| Volume at the start of a call | 80 % | How loud a connected call starts |
| Screen sharing button | off | Adds sharing the screen, and stopping again |

<details><summary>Why "turn the camera back on by itself" exists</summary>

The camera button is hidden unless the caregiver ticked it. So when something other than the user switches the camera off — the screen locking, a remote-maintenance session (AirDroid and friends) ending — it would otherwise stay dark for the rest of the call, and the person in front of the device cannot know why.

</details>

<details><summary>Why the screen sharing row can be a notice instead of a switch</summary>

Screen sharing is enabled by Signal's own server flag, which defaults to off until the device is registered and the configuration has arrived. Until then the row shows a short explanation in place of the switch, rather than disappearing and leaving the caregiver hunting for a row every guide mentions. If it never turns into a switch, Signal has the feature off for that account.

</details>

### Pair it with a kiosk app

Accessibility Mode simplifies Signal; it does not keep anyone inside Signal. The home button, the recent-apps list and every other app on the device still work. If the tablet should show nothing but this one screen, put it behind a kiosk launcher — [FreeKiosk](https://play.google.com/store/apps/details?id=com.freekiosk) is free and open source and does the job. That is the combination this fork is meant for: the kiosk app decides *which* app the device runs, Accessibility Mode decides what that app looks like.

<details><summary>What the mode does <em>not</em> do by itself</summary>

It is not a kiosk or lockdown mode. Only `MainActivity` is replaced, so share intents and other activity entry points still lead into the normal, full Signal app — a deliberate simplification rather than a cage. Notifications are the exception: with the default on, message notifications are suppressed outright, and the incoming-call notification is restyled and re-channelled while Signal is in the foreground.

</details>

### The way back out

Either the **Signal PIN**, or a **tap pattern**: by default seven taps in the top right corner within two seconds. The corner, the number of taps and the time limit can all be changed — the three rows are greyed out while the Signal PIN switch above them is on, because then the PIN is the way out and the pattern is not in use. Exactly one of the two is always available.

<div align="center">
  <img src="docs/screenshots/settings-exit.png" width="45%" alt="The How to exit Accessibility mode page: the Signal PIN switch is on, so the tap-pattern rows below it — corner, number of taps, time limit — are greyed out, next to a preview showing which corner to tap." />
  <img src="docs/screenshots/leave.png" width="45%" alt="The Leave Accessibility mode dialog over the tile screen, asking for the Signal PIN to switch back to the full app." />
</div>

<details><summary>Why the tap pattern is bounded</summary>

Each value is reasonable on its own, and "ten taps in one second" is not reachable by hand. With the PIN method off, the gesture is the only way back into the settings — so an impossible pair is a **permanent lockout**, after which the app can only offer resetting Signal.

The limit is one number in one place (at most four taps per second, against a shipped default of 3.5), checked on three levels: the settings list never offers an unreachable pair, both setters clamp it, and the gesture reads the effective values — so a pair stored by an older build cannot take effect, which matters precisely when nobody can open the settings to correct it.

The PIN is the safer lock but the harsher failure: a forgotten Signal PIN cannot be recovered, and the account would have to be deleted and set up again.

</details>

---

## Status — read this before installing it on anyone's device

This is personal work for one device, not a release.

- It compiles, and it runs. The 8.40.2 debug APKs were built on 23 December 2026, and the `armeabi-v7a` build was installed the same day on a Galaxy Tab S2 (SM-T815) running LineageOS 18.1 / Android 11: it registered, stayed up, and Accessibility Mode opened from Settings. The screenshots above are older — they come from an Android 11 emulator run of 8.37.3 on 30 November 2026.
- On that first start, Signal crashed once while creating its passphrase — `IllegalStateException: Not allowed to start service KeyCachingService: app is in background`, raised from `PassphraseActivity` by way of `PassphraseCreateActivity`. All three files involved are unmodified Signal code; the fork does not touch them. The next start went through, and that crash has not come back.
- **One crash during a call is not explained.** On 26 December 2026 the app died about half a minute into an outgoing call: a native segmentation fault on a graphics thread (`EglThread`), with the tablet's Mali driver in the stack. It happened once and was not reproduced; whether unmodified Signal does the same on that tablet was not tested.
- **No release build of this code has ever been run.** One of 8.40.2 was built on 24 December 2026, before the latest changes; R8 completed. What has been used on the tablet is the debug build.
- **Calls were tested on that one tablet, 24 to 26 December 2026**, with real calls: placing, answering and declining; an incoming voice call; starting volume and speaker; the tap pattern in all four corners; waking and ringing while locked, with a device PIN set, and in deep Doze; a second caller hearing busy while a call goes on; Android's own consent dialog for screen sharing. **Not tested:** a headset, and actually sharing the screen past that dialog.
- That tablet's audio driver can hang for several seconds after an unanswered call. The fork no longer freezes along with it, but cannot fix it.
- Debug builds are signed with a locally generated Android debug certificate (`CN=Android Debug`). It identifies nobody, and it differs per machine — a rebuild on another computer cannot update an existing install, so the app would have to be uninstalled first, taking the account with it.
- The build keeps Signal's application ID, so it **replaces** the official Signal app rather than sitting beside it, and Android will refuse to install it over an app signed by Signal.

If the exit method is misconfigured, the mode can make a tablet hard to get out of. **Set up and test the way back out before handing the device to anyone.**

## Building

```bash
git checkout accessibility-mode
./gradlew :Signal-Android:assemblePlayProdDebug
```

The Gradle module is `:Signal-Android`, not `:app`. Pick the APK that matches the tablet's CPU — `adb shell getprop ro.product.cpu.abi` says which: **arm64-v8a** for a 64-bit device, **armeabi-v7a** for an older 32-bit one. The **x86_64** APK is for an emulator.

Prerequisites beyond a normal Android checkout: **JDK 21** (Gradle is configured not to download it), an Android SDK with **NDK and CMake**, and roughly **12 GB of free RAM** for the Gradle daemon. The rest follows Signal's own [build instructions](https://github.com/signalapp/Signal-Android/wiki/Building-Signal-from-source).

## Relationship to upstream

The fork is a series of commits on top of Signal 8.40.2, rebased onto new Signal releases rather than merged, so the change set stays readable. Its own strings live in separate `strings_accessibility.xml` files, because Signal's `strings.xml` comes from Transifex and is overwritten on every rebase. Six of Signal's existing keys are reused on purpose for call buttons; if Signal drops one, the build fails instead of the app.

The reasoning behind the individual decisions — why the drag handle went, why the colours are Signal's own, why there is no back arrow on the answer screen — is in [`ACCESSIBILITY_MODE.md`](../../blob/accessibility-mode/ACCESSIBILITY_MODE.md) on the code branch.

## Licence

AGPL-3.0-only, the same as Signal, with Signal's copyright retained:

```
Copyright 2013 Signal Messenger, LLC
```

Signal's own cryptography and export notice applies unchanged; see [Signal's README](https://github.com/signalapp/Signal-Android#legal-things) and [`NOTICE`](NOTICE). Google Play and the Google Play logo are trademarks of Google LLC.
