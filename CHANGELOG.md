# Changelog

## Unreleased — widescreen / ultrawide

- Shader cache: added newly captured shaders compiled with the original d3dx9_31 (fixes the loading crash "D3DXCompileShader requires a compiled shader cache"). New tools/shader_sync.py collects, compiles and installs missing shaders over adb while playing.
- Launcher: Export game log button to share the runtime log for bug reports.

- Touch controls: Up/Down/Left/Right buttons are now circles; the Game Menu sidebar has a Control opacity slider (20–100%) that fades every on-screen control and is remembered.
- Launcher: landscape layout with a tab rail (Play, Graphics, GPU Driver, Display, Save Data) so settings no longer need scrolling; Graphics is split into Resolution and Effects cards.

- Touch controls: the "..." menu and Exit buttons moved to the top-right corner; Exit now asks "Do you want to quit the game?" (Yes / No) before leaving.

- Launcher: new Save data card to import a PC save (SaveGame0.Transformers_SavedGame) into the game's private Documents/ACTIVISION/Transformers folder and to export the newest save for backup.

- Added launcher option Graphics > Aspect ratio: 16:9 (original), Match screen, 21:9, 32:9. Base mode is 720 px high with a wider width (1280 / screen-matched / 1680 / 2560); the existing 360p/480p/720p scale still applies on top.
- Native bridge advertises one extra display mode and sets the game's own aspect setting (0x6EC2B4 = 3, real width/height) so the 3D projection follows the wider mode. Launcher passes the mode through game/widescreen-mode.txt; removed again for 16:9.
- Remaining Indonesian startup/error strings in the native runtime are now English (GameActivity prefixes updated to match).
- Untested on device: HUD/2D layout and Bink FMV at wide aspect need a gameplay check.

## Private build backup ? 0.5.35 / 2026-11-04

- Added the full frozen recompilation and current Android/runtime/build source.
- Added one active four-ABI native/core/backend set through Git LFS.
- Added pinned dependency Git bundles, a restore helper and file integrity manifest.
- Replaced the documentation-only README with software, restore, build and install instructions.
- Excluded original game assets/EXE, signing keys, local tests, object caches and old APKs.

## v0.5.17 — Android playable preview

- Fixed the large menu BACK button to send Backspace (VK 8 / DirectInput 0x0E).
- Preserved independent ENTER holds when BACK is pressed or released.
- Packaged ARM64, ARMv7, and universal download options with the same runtime
  content and development signing certificate.
- Added release checksums, build information, third-party notices, installation
  instructions, and a control layout diagram.

The update passed 19 touch replay tests. Public APK variants are signature,
alignment, ZIP, architecture, and runtime-content checked. Only ARM64 has
physical-device gameplay coverage.

## v0.5.16 — Decepticon Chapter 1 loading

- Captured and compiled 14 missing vertex/pixel shader requests.
- Expanded the bundled shader cache from 329 to 343 requests.
- Decepticon Chapter 1 reached playable gameplay in the tester's retry.
- Preserved the original shader inputs, flags, and profiles.

## v0.5.15 — English controls

- Translated control labels, overlay hints, and accessibility descriptions into English.

## v0.5.14 — Fullscreen and background sessions

- Added immersive status/navigation-bar handling and restoration on resume.
- Stopped closing the game simply because the Activity stopped or its surface disappeared.
- Retained the native session with a return notification and presentation recovery.
- Paused rendering, audio, and guest time while inactive.

## Earlier milestones

- Automatic menu/robot/vehicle profiles and mission-confirmation controls.
- Robot stick, vehicle steering pads/pedals, separate weapons, and Block.
- Native Direct3D 9/Vulkan rendering and launcher graphics settings.
- Gameplay music/dialogue/SFX through DirectSound/AAudio.
- BMP save/readback handling for the observed mission-completion transition.

This history summarizes implemented milestones. It does not establish full
campaign or all-device compatibility.
