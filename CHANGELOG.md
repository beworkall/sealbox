# Changelog

## 1.1.1

- Fixed the app closing when the cover tutorial appeared. The launcher-alias swap ran
  mid-setup, and disabling the alias that launched the current task tears the task down
  — `DONT_KILL_APP` protects the process, not the task. The disguise is now stored as a
  preference and reconciled in `onStop`, so the icon changes when you leave the app.
- Fixed the "that is your real lock" banner following the user onto the next setup step
  with a dead retry button.
- Added back navigation to setup. The system back gesture used to close the app and
  discard everything entered.
- Clarified that skipping the tutorial keeps the disguised icon and turns off only the
  cover.
- Added an About section with the author and licence.

## 1.1.0

- Added a cover tutorial that names the exact element to hold and requires the user to
  practise the gesture before the cover can be enabled. A cover you cannot open looks
  identical to one working correctly, so this is mandatory rather than optional.
- Reveal gesture raised to a deliberate 1.4 second hold, cancelled by lifting or
  dragging, with haptic confirmation. The previous 500 ms long press collided with the
  copy-text reflex.
- Disguise and cover became a single choice so the icon and the first screen always
  agree.
- All five covers rebuilt as working apps: calculator with memory keys and a result
  tape, clock with alarms, stopwatch and timer, notes with real editable entries where
  the user picks which note is the door, battery care with live device readings, and a
  system service status panel.

## 1.0.2

- Fixed a crash on finishing setup: `navigate()` was called before the `NavHost` had set
  its graph. Navigation no longer reacts to state changes at all.
- Fixed "delete original" silently doing nothing. `ContentResolver.delete()` returns 0
  for most picker URIs; the app now uses `DocumentsContract.deleteDocument` and falls
  back to the system `MediaStore.createDeleteRequest` dialog for gallery media.
- Replaced the four-digit panic PIN with a decoy secret of the same type as the real
  lock, and refused decoys that match the real secret.
- Disabled biometric unlock while the duress blackout is armed.

## 1.0.1

- Moved every key derivation off the main thread. PBKDF2 at 210,000 iterations was
  blocking the UI thread long enough for Android to kill the process.
- Guarded vault creation against double submission.
- Added a local crash reporter, readable in Settings.
- Stopped the file picker from locking the vault the moment it opened.
- Fixed the decoy cover being enablable without a code, which locked users out of their
  own app.

## 1.0.0

Initial release.
