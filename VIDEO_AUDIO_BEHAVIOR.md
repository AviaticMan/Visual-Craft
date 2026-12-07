

Visual Craft client audio
-------------------------
The independent video-audio level is available in Options > Music & Sounds as
"Visual Craft". It is stored in config/visualcraft-client.json.

In singleplayer, opening the Escape pause menu pauses active Visual Craft media;
playback resumes when returning to the world. The player uses WATERMeDIA's
streaming/buffering behavior after the media locator resolves the source.
A fixed 20-30 second prefetch window is not exposed by the public WATERMeDIA
3.0.4 API used by this project, so this build does not fake a chunked-download
mode or delay playback waiting for the whole file.
