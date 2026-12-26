# Changelog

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
