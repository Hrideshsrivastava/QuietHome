# Quiet Home 0.11.0

Android 14–16 preview. The package and signer match 0.1 and 0.2.0. The 0.2.0 updater points at an obsolete repository. Install over the previous version without uninstalling. Keep the signing key backed up outside Git.

## Habits and analytics

Swipe left from Settings or tap Habits & analytics. The full-screen page has two tabs. Swipe right to return to Settings. Tap a habit for options or hold it to edit its schedule.

The dashboard uses Android monochrome app artwork tinted with your chosen accent, with initials or line art as a fallback.

Under Habits → Add habit → Offline activity, select Reading, Exercise or Custom activity. Tap a habit to time or complete it. The Pomodoro and Stopwatch buttons at the top also work without a schedule. Only one activity timer runs at once. You can use other apps or lock the screen while timing. A phone reboot interrupts the running interval. Previously paused or saved time remains.

Pomodoro suggests 25 minutes of focus and a 5-minute break. Pick your own durations before starting. Allow notifications and precise alarms to hear when a phase ends. Start each break or next round when ready. Finish & save time logs duration without marking a habit done. Finish & mark habit done does both for a due habit.

Analytics shows app time and timed activities separately to avoid adding overlapping minutes. Timers are grouped by activity name. Breaks are separate from focus and stopwatch time. Manual check-ins count as completions without adding minutes. Activity totals and per-name completions are local and pruned to 28 days when new entries are saved. Include apps without limits is optional and applies to visible, eligible non-essential apps with foreground tracking. Turning it off stops additional tracking and keeps previous totals.

Under Habits → Add habit, select an installed app, web app, pinned shortcut or website saved in Settings → Shortcuts. Name the activity and select a time and weekdays. Enable notifications. For punctual reminders, allow precise alarms under Session timers. Without that permission Android can batch reminders. Quiet Home restores the schedule after a reboot. A reminder opens a choice to start or reschedule. It never forces the app to launch.

For a brief drop-down reminder, search Settings for Habit banners. Enable Compatibility mode with Usage Access, allow Display over other apps and turn on Habit banners. Preview banner uses a sample activity and needs only display permission. This setting is independent of full-screen timer overlays.

Tap a banner to open the habit options. Swipe up to dismiss it or wait five seconds. Android accessibility timeout preferences can extend this. With notifications enabled a quiet copy remains in the shade. Regular notifications are used when the banner cannot be added, the screen is locked, Do Not Disturb is active, foreground detection is unavailable, or the last detected package matches the payment or system exclusions. Android may suppress overlays and foreground detection can lag. Disable display permission if a banking app requires it.

When you open a due app through Quiet Home, returning Home asks whether you finished. Compatibility mode with Usage Access also detects external opens and sends a check-in notification on switching apps. Android may delay events or stop the service. You can always check in manually under Habits. An unresolved check-in stays pending. Each habit has one outstanding occurrence. Deferring it pauses intervening reminders until the chosen time, then keeps the original weekdays and clock time. For a saved link or pinned shortcut, launch that specific entry from Quiet Home and return Home to check in. Android cannot identify a particular browser tab through Usage Access, so opening Chrome alone does not trigger a link habit.

Settings → Analytics shows foreground time for visible apps with tracking rules. Tap an app to reveal its daily limit and session timer cards. More controls lets you change remaining foreground minutes or disable a limit. Use Set app limits to configure another app. Budgets require active foreground tracking. The chart includes today. Estimated savings compare the last seven complete local days against the previous seven, summing differences only for matching apps and weekdays with recorded use in both periods. Increases offset decreases. The estimate cannot establish what caused a change.

Habit names, schedules, check-in state, daily completion counts and usage totals stay on device. Archived usage older than 14 days is pruned on daily rollover and old completion counts are pruned on completion. Reset everything cancels reminders and erases this data.

## Live dial

Settings → Accent color → Follow weather changes the launcher accent to match the dial. Clear days move from apricot through gold to coral at dusk. Clouds use slate blue, fog uses sea green, rain uses blue, snow uses ice blue, and storms use violet. Night and Paper theme have their own palettes. Switch off Follow weather to restore your previous selection, or choose a fixed colour directly.

The mode works with the offline sky and does not enable network access. For live conditions choose a city separately under Dial weather. Preview scenes temporarily changes the dial for one 20-second loop. It leaves the phone clock and saved weather settings alone.

The offline sky uses local time, with daylight from 6 AM until 6 PM. Settings → Dial weather → Offline sky selects a condition and clears the saved city. For automatic conditions, choose Use live weather and select a city. The scene then uses that city's time, sunrise and sunset. The digital clock always follows your phone.

Weather data by [Open-Meteo](https://open-meteo.com/) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). City searches and rounded city coordinates are sent to Open-Meteo over HTTPS. Like other network services it sees your IP address. No GPS or usage information is sent. This optional feature refreshes about every 30 minutes while the dial is visible. After three hours without a successful refresh it falls back to the offline clear sky. Reduce motion freezes the animation. Battery saver lowers its frame rate.

Swipe left opens the drawer from the right by default. Change it under Gestures or hold a favorite and choose Assign a swipe. Tap between Camera and Phone to reach All apps regardless of gesture settings. Drag left to pull from the right or right to pull from the left. Up pulls from the bottom and down pulls from the top. All apps and Home follow your finger. External apps show a name preview until release. Pull back to less than 46 dp to cancel. Opening rules still apply. Settings → Appearance → Reduce motion skips this reveal. Android controls the final transition into the app.

## Try it

1. Copy QuietHome.apk to the phone and open it. If Android asks, allow installation from that file manager temporarily and turn that permission off afterwards.
2. Open Quiet Home, choose Later and swipe left for apps. Hold an app name to pin it or assign a swipe. Hold a favorite to move it up or down. Hold the clock for gesture settings. Use the space between Camera and Phone to start an upward swipe when favorites scroll.
3. All apps → Settings → Appearance cycles themes and previews changes. Use Reduce motion to disable the entrance animation and moving landscape.
4. Choose Make default from Settings when ready. Android Settings → Apps → Default apps → Home app lets you switch back. If Home is inaccessible, swipe down twice and open the system gear.
5. Hold an app → Launch rules. Try a three-second practice countdown before enabling a pause. In Weekly schedule tap days and use the clock pickers. A Monday 10 PM to 7 AM rule continues into Tuesday. Tap any schedule to change it.
6. Mark essential apps before testing. Use Settings → Timers & focus → Pause all interventions to suspend checks.

## Compatibility mode (default)

On first use and when upgrading from 0.6.x, Quiet Home selects Compatibility mode and asks its own Accessibility service to disable itself if connected. Existing launch rules, foreground balances and daily totals are kept. Later mode selections persist. A disabled service may still be listed under downloaded accessibility services. Check its Android toggle if a payment app reports it. Follow any restart request from the phone. Compatibility with payment apps is not guaranteed.

1. Set Quiet Home as the default launcher. Open Settings → Timers & focus → Compatibility mode. Grant Usage Access to Quiet Home, and allow notifications. Without Usage Access, new timed launches use elapsed reminders. Allow notifications for fallback reminders.
2. Hold an installed app → Launch rules → Choose session length. Set a daily budget or cooldown if desired. Opening from Home respects delays. A remaining foreground balance resumes automatically. Review balances in Sessions & daily usage.
3. A visible foreground service checks Android usage events about every two seconds while awake. Usage Access permits access to device-wide app activity. Quiet Home uses foreground, screen and keyguard events to count time in configured apps. It saves totals, balances and cooldowns locally without keeping an event log or transmitting activity. The service uses no Accessibility functions. Overlay reminders are optional.
4. A link or notification can open the app directly. With notification-only reminders, use the +5 or +15 minute notification actions to stay there or tap the reminder for other options. External opens and over-limit use can continue if reminders are ignored. Only launches from Quiet Home enforce blocks. Browser tabs cannot be distinguished.
5. To stop the service, switch to elapsed reminders or Strict mode. Android Usage Access can be revoked separately in system settings. Erasing session data also clears shared Strict mode balances.

Usage events can arrive late or be missed. Multi-window use, power management and OEM restrictions may interrupt tracking. Unknown intervals over a minute are skipped. Return Home to restart tracking if Android stops the service. Test with a nonessential app first.

### Overlay reminders (optional)

Search Settings for Overlay reminders or go to Timers & focus → Compatibility mode → Overlay reminders. Grant Display over other apps, then select individual apps. Only apps with timers, budgets or blocks are offered. Essential apps, Google Pay and several known payment packages are excluded. The exclusion list is incomplete, so leave all sensitive apps unselected. A payment app may object even to having the permission granted. Use Manage Android display permission to revoke it. The notification-only switch stops reminders from drawing without revoking Android permission.

When an external session starts, choose a duration right over the destination. At expiry, Leave app requests Home. Block for… sets a 15, 30 or 60 minute block. More options reveals +1, +5 or +10 minutes when allowed, a one-visit five-minute override and a per-app switch back to notifications. No usage is charged while the prompt is up. Budget and block prompts also offer a one-visit override.

The service checks more frequently while the reminder is up and removes it on detection of a foreground change, screen lock or service stop. Delayed usage events can briefly leave the reminder over another window. Without display permission or if the window fails to open, Quiet Home requests a notification. Android may silently hide overlays on protected surfaces. These reminders are best effort.

## Strict mode (optional)

In Settings, search for Strict mode or open Timers & focus. Switching to Strict mode ends the current reminder. With Quiet Home selected as Home, enable Quiet Home timers in Android Accessibility. If Android disallows this service, elapsed reminders remain available. Check the status in Strict mode. Switching back disables the service.

Hold an installed app → Launch rules → Choose session length. Opening through Home still uses the configured delay. Other entry points such as links, Recents and notifications open normally. The service observes the package coming forward and asks for a duration over the destination if needed. A running balance resumes. It cannot tell which URL or browser tab is open. Use browser-wide limits with care. Saved websites and pinned shortcuts retain launcher rules and can also encounter a separate host browser rule.

Each configured package has an independent balance. Leaving it or locking pauses the timer. Balances are saved on app changes and roughly every five seconds during use. They survive a normal restart. Daily totals reset on the next use after local midnight. Set a Daily budget or Cooldown under Launch rules. Cooldown starts at expiry and takes priority over extensions. More options → Override once grants up to five minutes on this visit, including during a block. Switching apps or locking ends it. The daily total still counts. Without a cooldown, expiry offers Leave app, Block for 30 minutes or More options for extensions. Enable the optional extension delay under Strict mode.

Quiet Home requests window state changes only. The Accessibility service reads package names, shows its own prompt over the foreground app and sends the Home action when you choose Leave or Block. It has no window-content retrieval capability. It keeps local balances and daily totals for configured packages, without an event log or network reporting. See Sessions & daily usage or erase totals under Strict mode. Turning monitoring off leaves saved totals available until erased.

Window detection is best effort. Realme background restrictions, split screen, system panels, missed window events and apps that restrict overlays can interrupt timing. No automatic closure or guaranteed enforcement. Verify on a nonessential app first. For a quick check, start a one-minute session, switch apps, lock the phone, then return through a link. Confirm the remaining balance resumes. Test expiry, More options, a fresh external launch, and switching back to elapsed reminders.

## Shortcuts and elapsed reminders

- Tap + Add to Home below the date. Choose an app or save an HTTPS address. Settings → Shortcuts lists installed WebAPKs, saved links and pinned shortcuts visible to Quiet Home. A different launcher’s shortcuts may need adding again.
- An opening pause now offers a session length after Continue. Pick 1, 5, 10, 15, 30 or a custom 1–180 minutes. Disable this per app in Launch rules.
- Tap the timer notification or return Home when time expires. Choose Leave app, Block for… or More options → +1, +5 or +10 minutes. This is a single elapsed timer. It continues while away and ends at midnight or reboot. Blocking applies only inside Quiet Home.
- Optional notification and precise alarm access enable timely reminders without overlays or app usage monitoring. Android can delay alerts without precise alarm access.
- Automatic update checks now also run on first eligible daily use. Check the last successful check time in App updates.

Preview release. Phone-specific Chrome integration and reminder timing still need device testing.

## Personalization

From All apps, swipe left for Settings and right from Settings to return. Pick Accent color or Preview sunrise. The unmarked ring alone shows charge remaining. The animated sky repeats every 20 seconds. Tap the time to open Clock or choose an app under Settings → Clock app. Home follows your system time format without AM or PM. Sunrise plays on the first unlocked Home visit from 4 AM until noon local time. Reduce motion disables it. Hold the space between the bottom icons to open Settings.

For browser shortcuts, set Quiet Home as default and use Add to Home screen in Chrome. Shortcuts created under other launchers may need to be added again. Browser shortcuts share rules with their host browser. Installed WebAPKs use their own package. Hold any label to rename it.

## Changes and limits

First preview adds personal app discovery, text favorites, local search, aliases, folders, hiding, appearance, gestures, priority, launch delays, intention choices, manual and weekly blocks, practice and recovery controls. The launcher works offline. The optional updater contacts GitHub for release files only. No third-party runtime dependencies.

The supplied acceptance checklist remains untested on devices. Not feature complete. Missing notification filtering, inbox and digest, presets and focus rounds, and backup/restore. Color correction links to system settings only and varies by device. Schedules are per app without named groups. Help and demo are limited. Appearance preview writes changes immediately and Cancel restores them, so interruption can retain changes. Full fallback handling, role-change detection while away, essential exemptions, accessibility, retention, rotation, speed and battery checks require further work or testing.

## Build

Use Linux, JDK 17+, Android SDK platform 35 and build tools 35.0.0, and zip. Set ANDROID_HOME and KEYSTORE to the SDK directory and your signing keystore file respectively. Run bash build.sh here. The signer prompts for the password. Keep keys outside the project. Optional ECJ points to an Eclipse compiler jar in environments without javac.

Run the standalone schedule test with the following commands.

    javac -d /tmp/qh-tests Schedule.java ScheduleTest.java Sky.java
    java -cp /tmp/qh-tests app.quiethome.launcher.ScheduleTest

Build verification covered APK v3 signature, manifest inspection and 5,760 local minute comparisons. No device or emulator run.

## Updates on phones

Install 0.11.0 once on each phone. In All apps → Settings → App updates, allow Quiet Home as an installation source and enable automatic updates. After returning from Android settings reopen App updates. An unmetered background check runs roughly twice daily when the battery permits. Scheduling resumes when Home opens after reboot. Android may require confirmation. Use Check and install latest while the launcher is open if prompted. To stop automatic checks disable the toggle. Revoke installation access in Android settings if desired.

The app requests Internet, network state and installer permissions. Network requests expose ordinary connection metadata to GitHub. No launcher preferences or app lists are uploaded. The installer verifies the exact package, increasing version code and matching certificate before submitting a full APK to Android. Updates may restart the launcher.

## Publish via GitHub Actions

The public Hrideshsrivastava/QuietHome repository hosts the source and GitHub Releases. Keep signing files outside the repository and back them up securely.

For first-time provisioning with owner GitHub CLI access, run bash setup-github.sh from this directory. It expects ../private-signing/QuietHome.p12 and ../private-signing/password, or set SIGNING_DIR to their directory. Back these up securely. The script sets SIGNING_KEY and STORE_PASS as encrypted repository secrets. The workflow publishes with the built-in GitHub Actions token. Restrict workflow and tag changes to trusted maintainers.

For later releases increase versionCode and versionName in AndroidManifest.xml, update RELEASE.md with public notes, commit and push main. Push the matching tag, for example git tag v0.11.0 followed by git push origin v0.11.0. Alternatively run Publish Quiet Home from Actions on main after changing the versions. The workflow tests, signs, verifies and publishes APK, checksum and version.txt. Do not reuse version codes. Roll back by releasing fixed code with a higher version.

Verify the Actions run, public release assets, and an upgrade on a test phone with saved favorites before broad deployment. Local tests cover schedule boundaries, signature continuity and simulated publication. Android installation still needs device verification.

When signing secrets are missing, Actions produces an unsigned offline-signing artifact instead of publishing. Only install signed APKs from Releases.
