# NOTICE

अहम् Music
Copyright (C) 2026 Dharmendra

This program is free software: you can redistribute it and/or modify it under the terms
of the GNU General Public License as published by the Free Software Foundation, either
version 3 of the License, or (at your option) any later version.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
See the GNU General Public License for more details: <https://www.gnu.org/licenses/>.

The full licence text is in `LICENSE`.

## Upstream

अहम् Music is a fork of **Melo** (<https://github.com/aarush-io/melo>), Copyright the Melo
contributors, licensed GPL-3.0. The playback engine, source integrations, lyrics pipeline
and large parts of the interface originate there. Modifications in this fork cover the
application identity (name, icon, splash, wordmark, package), the removal of the bundled
analytics SDK and presence telemetry, and copy changes throughout the resources.

Upstream and this fork are both distributed under the same licence; the fork does not add
restrictions of its own.

## Bundled assets

- **SF Pro Display** font files under `app/src/main/res/font/` are carried over from the
  upstream project. They remain the property of Apple Inc. and are redistributed here as
  part of the upstream sources. Anyone preparing a public build should confirm their own
  right to redistribute them, or replace them with an open-licensed family.
- **Doto** (SIL Open Font License 1.1) is used for the dot-matrix display face.
- The **अ** mark is drawn from the platform Devanagari face and converted to vector paths;
  it is not a font redistribution and carries no separate licence.
- The butterfly artwork under `app/src/main/res/drawable-nodpi/recap_*.jpg` — the backgrounds
  for the AHAM RECAP cards and the onboarding welcome image — is **decorative imagery collected
  by the developer from wallpaper posts on social platforms**, not created for this project and
  not licensed to it. The original authors are unattributed and have not granted a licence.
  The GPL covers the code; it does not license these files. **Anyone preparing a public or
  commercial build of a fork must delete them or replace them with art they have the right to
  redistribute** — the app falls back to procedurally drawn scenes in
  `presentation/components/AhamScenery.kt` when they are absent, so removal is a resource swap
  and not a code change.

## Trademarks

Spotify is a trademark of Spotify AB. YouTube and YouTube Music are trademarks of Google
LLC. Discord is a trademark of Discord Inc. No affiliation or endorsement is implied.
