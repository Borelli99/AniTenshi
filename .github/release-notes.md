## What's new in AniTenshi 1.0.25

This version brings AniTenshi up to date with the inner workings of Animetail and Mihon.

- **Under the hood**: screens now move with Android's new navigation (Navigation 3) instead of the old Voyager library, the app's parts are wired together without Injekt, and the libraries the app is built on are up to date. Nothing should look different, but every screen was touched: if something behaves oddly, please report it.
- **Extensions**: uninstalling an extension that was installed inside the app asks with its icon and name, like Android's own prompt, also from the extension's page.
- **Lists**: the fast scroll bar follows long lists more closely, a tall header at the top no longer throws it off.
- **"Upcoming" with real dates**: the calendar (Updates › calendar icon) now shows when the next episode of each anime you follow really airs, with day and time from AniList, for the whole library and not only the anime you opened. On phones the next seven days are at the top (tap the month for the whole month); each day is a card, and an episode that's already on its source has a "Watch" button. Days still guessed from how often the source updates say "about".
- **New episodes found sooner**: after an episode airs, its anime is checked now and then for a few hours (12 by default), and the usual "New episodes found" notification comes as soon as it's on the source, not at the next library update. Settings › Tracking › Dates and releases.
- **"Airing today" in Home**: under "Continue watching", the episodes airing today, with "Ready" once you can watch them. It can be turned off in the same settings.
- **Manga downloads without network**: like anime downloads, they no longer fail when the connection drops. For up to 2 minutes the chapter waits and goes on by itself, and the queue and the notification say it's waiting for the network. After that the queue stops and starts again as soon as the network (or the Wi-Fi, if downloads are Wi-Fi only) is back, going on from the pages already saved.
- **What's new link**: "What's new in this version" now opens the right page in beta versions too.
- **Reader settings**: "Flash on page change" no longer appears twice; it's in the E-Ink section.
