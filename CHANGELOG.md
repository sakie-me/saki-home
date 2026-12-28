# Changelog

## 0.3.0 (December 2026)

### New
- **Save your settings to a file, and restore them.** In OPTIONS, under BACKUP. The file holds your apps, folders, names, panel, options, theme and language. Android's permissions and the wallpaper are not in it. Nothing is saved on its own, and no permission was added.

### Safer
- The list of your apps is written in one go: a phone that shuts down in the middle no longer leaves half a list.
- When `entrees.txt` is replaced from outside, the former list is kept in `entrees-avant.txt`.
- When Android refuses to give the state of the network or the battery, Saki Home keeps the last one instead of closing.

### Fixed
- App names that start with `#`, and names with `=` inside a folder, are kept.
- An all-day event from the day before no longer stays on the home screen.
- Renaming or numbering an app right after putting it in a folder, or while the list changes, applies to the right one.
- Removing a folder that holds uninstalled apps works.
- The calculator no longer answers "-0".
- A slider no longer freezes after an interrupted gesture.
- A permission request closed without an answer no longer counts as a refusal the first time.
- Memory is freed after each switch between light and dark mode.

## 0.2.1 (December 2026)

### New
- **Add an app to your home screen from the search.** Long press a result, then tap ADD TO HOME. If the app is already there, or in a folder, the same line takes you to it.
- **Battery level on the home screen**, next to the clock. It changes colour at 20% or less, and shows a small bolt when plugged in.

### Changed
- **Folders go where you want.** Long press a folder to move it up, down or to a number, like any app. They no longer sort themselves at the bottom of the list. Your current order doesn't change when you update.
- The Tailscale icon is gone. The VPN padlock already covers it, and you still get the RESTART line when Tailscale is off.

### Fixed
- On first launch, in French, the invites for the next event and for notifications were printed on top of each other.

## 0.2.0 (December 2026)

### New
- **Themes:** Ink, Night, Amber and Paper (a light theme), chosen from tiles in OPTIONS.
- **Search by function:** typing "photo", "mail", "alarm", "files" or "bank" also finds the apps that do it, in all seven languages. See [TESTING.md](TESTING.md).
- **Shared with Saki Phone:** when you change the theme, Saki Home offers to apply it to Saki Phone too. The other app updates in the background, so it's ready when you switch to it.

### Changed
- When notification access is off, a short invite takes the music player's place on the home screen. One tap opens the right Android setting.
- Before Android's wallpaper preview opens, Saki Home explains in one line what the matching wallpaper does.
- **Matching wallpaper** (was "Black wallpaper") is now a live wallpaper in the colour of your theme. You turn it on once from Android's wallpaper screen, and it follows the theme from then on.
- Changing the theme no longer makes Android restart every open app.

### Permissions
- Saki Home no longer asks for **Set wallpaper**.
