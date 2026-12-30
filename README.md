# FEI Desktop Pet 2.5 — Rig Motion Refinement

## What's new
- Tail mesh deformation: the tail root stays anchored while the outer section follows a soft wave.
- Independent left/right ear timing and recoil.
- Separate shoulder and hip motion channels for idle, walk, happy, jump, and sleep states.
- Dragging switches the rig into a walk-like gait; releasing returns it to idle.
- Existing sleep pose remains available; rig movement is kept subtle during normal idle.
- Existing overlay controls, drag, transform form, and source assets are retained.

## Build
This is an Android Studio project. Open `fei-pet-main`, use JDK 17 and Gradle 8.9 or compatible Android Gradle Plugin tooling, then build `:app:assembleDebug`.

The project uses 2D cut-out layers and bitmap-mesh deformation, not a full 3D or deformable skeletal model. Inspect the APK on-device for alignment and seam quality before replacing a known-good release.


## FEI Pet 2.6
- Added subtle gaze catchlight tracking while dragging the pet.
- Added occasional independent ear flicks with eased recovery.
- Added a happy expression mouth overlay.
- Kept original transformation artwork and existing overlay controls.

Build: `gradle assembleDebug` with JDK 17 and Gradle 8.9.


## FEI Pet 2.7 — Face and Expression Refinement
- Added separate pupil-core redraws so gaze can shift inside each iris instead of moving only catchlights.
- Added neutral, happy, curious, surprised, and sleepy mouth overlays.
- Mapped idle, walk, happy, jump, and sleep motion modes to matching face expressions.
- Kept the original base artwork and transformation artwork unchanged.

Build: JDK 17 + Gradle 8.9; run `gradle assembleDebug`. Inspect pupil alignment and muzzle color on the target device before replacing a known-good APK. This remains a 2D layered rig, not a full 3D skeletal model.


## FEI Pet 2.8 — Mouth & Interaction Animation

- Adds a short, smoothly pulsing mouth animation when Fei reacts to a tap or jump.
- Uses a small tongue accent during wider mouth openings.
- Stops the speaking animation when Fei enters sleep or changes form.
- Keeps the existing 2D cut-out rig, tail mesh, gaze, blink, ear and limb animation.

Build status: source updated; Android APK build must be verified by GitHub Actions.


## FEI Pet 2.9 — Emotion & Mood Loop

- Adds an autonomous idle mood cycle for the Q-form character.
- Recent touch/drag actions take priority over idle mood changes.
- Idle moods transition between neutral, curious, happy, and sleepy.
- Dragging encourages a curious expression; taps/happy actions and jumps trigger matching expressions.
- Ear sway amplitude responds subtly to the current facial emotion.
- Transformed form keeps its original artwork and palette; autonomous Q-form mood changes are paused while transformed.
- Version: 2.9 (versionCode 9).

Build verification: source package prepared; Android APK compilation must be confirmed by GitHub Actions.


## FEI Pet 3.0 — Action State Machine

- Introduces one central action controller for idle, walk, run, happy, jump, sleep, transform and reaction states.
- Drag velocity selects walk or run; release returns to idle before gesture-specific actions.
- The 2D rig receives coordinated mode changes for gait, tail mesh strength, ear motion and expression.
- Existing Q-form rig and transformed-form artwork/palette are retained. The transformed artwork remains a single image and does not gain independent part animation in this version.
- Version: 3.0 (versionCode 10).

Build verification: source package prepared and ZIP integrity checked; run GitHub Actions to verify Android compilation and inspect animation alignment on device.


## FEI Pet 3.1 — Interaction Polish

- Adds velocity-smoothed drag movement and bounded inertial glide after release.
- Cancels glide immediately when the user touches the pet again.
- Keeps the sleep pose persistent until the next touch wakes the pet.
- Prevents a queued idle timer from overwriting the sleep state.
- Keeps the existing Q-form rig, transformed artwork, action states, and overlay controls.
- Android version: 3.1 (versionCode 11).

Build status: source package prepared. Run the GitHub Actions workflow to verify Android compilation and install the resulting APK on the target device.


## FEI Pet 4.0 — Release Candidate

### Finalization and reliability pass
- Fixes sleep/wake form preservation: entering sleep no longer toggles the selected form behind the scenes.
- Waking restores the exact form selected before sleep.
- Prevents the idle pose scheduler from replacing poses while dragging or while a fling is active.
- Adds accessibility descriptions and keyboard focusability to overlay controls.
- Keeps existing idle, walk/run, happy, jump, transform, gaze, blink, mouth, tail and limb animation systems.
- App version: 4.0 (versionCode 20).

### Release validation
This source package has been structurally packaged and ZIP integrity checked. It has **not** been compiled or device-tested in this environment. Treat 4.0 as a release candidate until GitHub Actions succeeds and the APK is tested on the target Android tablet.
