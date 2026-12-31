# Changelog

All notable changes to FluidLauncher, generated from its Conventional Commits by
[git-cliff](https://git-cliff.org). Versions follow [Semantic Versioning](https://semver.org/).

## [0.1.10] - 2026-12-31


### Features

- wallpaper: One grid, a large view to crop, fit, trim and color any wallpaper, and GIFs (f739078)
- mockup: Ask where a wallpaper shows, home screen, lock screen or both (8b8fb1a)
- wallpaper: A wallpaper of its own for the lock screen, asked for when one is set (1f0ef2b)

### Fixes

- mockup: Turn the picture inside the crop frame when the angle changes (950659b)
- wallpaper: No thin line next to a picture that almost fills the screen (7099d5e)

### Docs

- mockup: An editor for wallpaper photos, videos and GIFs (54c0bae)
- mockup: One editor for every wallpaper, with a single blur (4d2845b)
- mockup: Picking any wallpaper opens its own full page (d824a4f)
- mockup: Start the wallpaper screens over with one grid and one small bar (c5caa52)

### Other

- The lock screen's wallpaper and the GIF fixture compile (5b416ca)
- wallpaper: A flipped picture in the middle stays exactly in the middle (50e2ac9)

## [0.1.9] - 2026-12-31


### Features

- tidy: Tick several ways to tidy up, and choose which group an app is in (f2210df)
- wallpaper: Light and dark backgrounds, moving ones, and your own photos and videos (ff28e0c)
- wallpaper: Sets of your own, and a page of its own in the settings (17b1415)
- wallpaper: One simple list to choose from instead of five (612bc0c)
- tidy: Choose the most icon rows per page (a0e412d)
- wallpaper: See the final result on your home screen while you change it (58cb9b5)
- wallpaper: One list for light, dark and both, with adding and removing (0dad568)
- tidy: Limit widgets per page and put the most used apps lowest (be6beea)

### Fixes

- apps: Sort apps into better groups, with one for IT tools, and leave unsure ones alone (4be2acd)
- tidy: A second tidy up never moves anything again (007db65)
- wallpaper: Build errors (c994082)
- wallpaper: Say am or pm for the times of light and dark (3ca51ea)
- wallpaper: Videos play as the phone's moving wallpaper, photos without a name in letters get one (cfa27ea)
- wallpaper: Build error (db0e801)
- tidy: Fill the bottom row first, so gaps are above the icons (a376c1a)
- wallpaper: A moving wallpaper stops soon after something covers it, on slow phones too (60777d7)

### Docs

- mockup: Backgrounds by time, video and fitting, several tidy up ways, app groups (e7faab2)
- mockup: Much simpler backgrounds and tidy up (103c3aa)
- mockup: One background that never changes, and moving ones easy to find (6ce7fd5)
- release: Notes for 0.1.9 (f7ebec1)

### Other

- tidy: Fix a syntax error (d0299e6)
- screens: Read the screen anew before every tap (15ed749)

## [0.1.8] - 2026-12-31


### Features

- Tidy up the home screen, and new apps get an icon by themselves (3009f01)

### Fixes

- icons: Web apps and one-picture icons follow every style (fd62090)
- icons: Web apps get the same colors as other apps in the dark look (c9b655f)
- tidy: Make the sorting compile (3aa8c6e)
- tidy: Tidying up twice changes nothing the second time, and no new app is missed (da84912)
- settings: Fade out when there is no icon on the page to go back into (7a6464a)

### Docs

- mockup: Tidy up and new apps on the home screen, for review (b9ba4c8)
- readme: Tell the story, add app cards and why it exists (6906bbe)
- readme: Shorten features, add an animation (4ef327a)

### Other

- Merge branch 'main' of github.com:Lin8x/FluidLauncher (8a61df5)
- Merge branch 'main' of github.com:Lin8x/FluidLauncher (3b261db)

## [0.1.7] - 2026-12-30


### Features

- folders: Fixed or fitting grid, sizes, and looks for a single folder (d8a4fde)
- icons: Details for every effect (a2a301f)

### Fixes

- Find apps again, and no download signs on apps that open (8e77bef)
- A syntax error in the bubble effect (9a0514f)
- icons: A look that was only tried out no longer replaces the kept icon (df052cd)

### Other

- A PIN check that can't fail by chance, and a syntax error (cf93045)
- Come back to the launcher without it being the home app (32ec4bb)
- Don't wait for the window's focus after coming back (c9d55a9)

## [0.1.6] - 2026-12-30


### Features

- The music widget takes the colors of the cover (70b9c45)
- Smooth pages, icons that keep their size, more for single apps, one swipe down for the phone's panel (c5cc20b)

### Fixes

- Livelier colors for the music widget (d0200f3)
- A quick page swipe counts even on a slow frame (a01b8b6)
- A swipe during a page turn counts without a known speed (f739060)

### Performance

- Pages move as one picture each (9a8325a)
- Keep built pages, and drop moving them as pictures (35fde60)

### Other

- Measure page swipes (9aa9f4d)
- See what a page swipe spends its time on (5ea0bf4)
- Measure page swipes by processor time (cb03630)
- Compare pages built ahead with pages built on the way (e3394b3)

## [0.1.5] - 2026-12-29


### Features

- A wallpaper you pick becomes the phone's wallpaper too (ece53d2)
- Editable widgets page, icon effects, previews of every style and pack (1e5db26)

### Fixes

- Icon effects build, and the mockup shows the new icon settings (73ff1cb)
- Keep icons that were drawn for another screen first; test on three emulators at once (1c23bf4)

### Performance

- Show icons and names right away after a restart; name the city from a list in the app (f36e15e)

### Other

- Compare icons only once the screen is still (b308bbe)

## [0.1.4] - 2026-12-29


### Features

- Glass follows light and dark mode, checks the wallpaper behind it and blurs more (b5813d4)

### Fixes

- Updates say so, and updates that are only waiting don't show on icons (2b72e86)
- White names never get a white shadow, and light glass looks lighter (d52d299)

## [0.1.3] - 2026-12-29


### Fixes

- Icons are never stuck on a stand-in; icons and widgets go anywhere, widgets of any size stack (a772724)
- Apps aren't called "Not installed" before they have been read (bb9b1fe)

## [0.1.2] - 2026-12-29


### Features

- Calmer dragging, and swiping down can open the phone's quick settings (f6863de)

### Fixes

- One home window, setup that carries on, imports that keep their grid and wallpaper, install progress on icons (faa2e31)
- Turning pages no longer vibrates unless you turn that on (5286da2)
- Outlines sit exactly around dock icons, copying recognizes the dock, clearer counts (60af4fa)
- Outlines stay whole and centered while editing; tests ignore the emulator's own freezes (412a79d)
- A quick swipe counts from where it began, also on a slow frame (83039ec)

### Other

- An install as a store does it, with its size (9047677)
- Close freeze windows of the emulator's own apps (becc80d)
- Split a line the compiler can't read (7991010)
- Run the drag and swipe tests, restart the emulator's launcher first (16189f9)

## [0.1.1] - 2026-12-29


### Features

- icon: New app icon, home tile lifted off the grid (8981681)

### Fixes

- setup: Buttons work with a moving finger, show the app icon at once, and add animations (53cf5ed)
- Draw symbols and the setup icon correctly (c57087b)
- scripts: Release.sh looks at the build of the commit, not at an emulator run (cc2a561)
- settings: Draw the hue slider as a picture, which a graphics driver can't trip over (07912c3)

### Docs

- Mention the new icon in the 0.1.1 notes, and check it in the setup test (62f2447)
- Mention the settings page fix in the 0.1.1 notes (0ad9158)

### Other

- Say why the app didn't open in the setup test (6f4c5c0)
- Check the icon colors on their own, on two Android versions (2d23f57)

## [0.1.0] - 2026-12-29


### Features

- mockup: Full-page settings, icon editor and widget drag-out (9eb7243)
- mockup: Swipe up for all apps, icon packs and icon fitting (8a6fd40)
- mockup: Add app locks and decoy mode (b015156)
- mockup: Add first-run setup and permissions (d073d33)
- core: Add settings, animation engine, layout grid, search, PINs, icon fitting and layout import (5b7a46e)
- Build the launcher from the approved mockup (b4b54ba)
- Copy the home screen of any launcher on the phone (d967a08)

### Fixes

- core: Treat a plain bar or dot as a see-through picture (548895d)
- scripts: Read the mockup list from the status report (7912a34)
- Compile errors in one-line helpers (ed1aaa7)
- Rename the edit switch so it compiles (ff1d3df)

### Docs

- mockups: Add clickable launcher mockup and icon concepts (e014a51)
- mockups: Record approval of the launcher mockup (c3ac49d)
- Add README, security, architecture and build guides; fix lint findings (733be8e)

### Build

- Build, test and release on GitHub (29cbdeb)

### Other

- First commit (dfb61c2)
- Add project files, scripts, signing certificates and app icon (a4a1de1)

