## What's new in AniTenshi 1.0.32

- **Downloads**: a finished video is kept when it can't be saved, for example with the storage full. The next try only saves it, without downloading it again (from Animetail).
- **Download queue**: cancelling or moving an episode or a chapter no longer starts the other downloads over (from Animetail).
- **Several downloads at once**: they no longer fail because of the progress notification (from Animetail).
- **Playback**: when a server fails for a moment, the player waits and gets the missing part instead of jumping ahead (from Animetail). A server that's down is still left for the next one after a few seconds. Settings › Anime player › Internal player › Advanced.
- **Expired links**: a download whose link expired asks the same server for a new one before trying another server (from Animetail).
- **Servers sheet**: a server that never answers no longer keeps it loading; after 30 seconds it shows as failed (from Animetail).
- **More sources play and download**: videos that an extension serves from the device itself, and streams whose parts are disguised as web pages or fonts (from Animetail).
- **Stuck videos**: when a video shows no progress for 30 seconds while it starts, the player moves on to the next one (from Animetail).
- **Failed servers**: when a server sends something that isn't a video, or limits the requests, its other videos are skipped too instead of being tried one by one (from Animetail).
- **Server names with a comma** keep their place in the server priority (from Animetail).
- **Player rotation on tablets**: the orientation setting and the rotate button work again on tablets with Android 16 or later. Some tablets, such as Samsung's, may still keep the screen as it is: the rotate button now tells you and no longer stops the screen from turning with the tablet. The button lasts only until you close the player and no longer changes the setting (from Animetail).
- **Changing episode** with the servers sheet open no longer mixes the servers of the two episodes or closes the app (from Animetail).
- **Closing the player** right after a video starts no longer risks closing the whole app (from Animetail).
- **Downloads in sync**: the audio of some downloaded videos no longer ends up seconds out of sync (from Animetail).
- **Kitsu**: anime added before the site changed its API update again, and an expired login now says so (from Animetail).
- **Simkl**: updating the progress keeps the dates of the episodes you had already watched (from Animetail).
- **Trackers**: an entry shows as completed in the app right after the last episode or chapter (from Mihon).
