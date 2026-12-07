Visual Craft - YouTube startup and buffering notes
=================================================

This build keeps YouTube playback on WATERMeDIA 3.0.4 and moves player
construction/startup off Minecraft's render thread. MRL resolution is already
asynchronous inside WATERMeDIA; Visual Craft polls its status and only creates
the MediaPlayer after the MRL reaches LOADED.

Why there is no fixed 20-30 second preload:
------------------------------------------------
WATERMeDIA 3.0.4 exposes player status, playback time and buffered state, but
does not expose a public setting to download exactly the first 20-30 seconds
before playback. YouTube media can be delivered as separate audio/video
streams or segmented streams. FFmpeg handles streaming/buffering while the
player runs. A fixed byte or time preload would be unreliable across different
resolutions, bitrates and network speeds.

Optional WATERMeDIA startup tuning:
------------------------------------------------
WATERMeDIA's generated config is normally:

  config/watermedia.toml

In its [codecs.ffmpeg] section, the documented defaults are:
  analyzeDuration = 7000
  probeSize = 10

These values are milliseconds and MiB respectively. Larger values can make
startup slower because FFmpeg spends longer probing the input. For an initial
test, try:

  [codecs.ffmpeg]
  analyzeDuration = 2500
  probeSize = 4

Restart Minecraft after changing the file. If some YouTube videos fail to open,
show missing streams, or behave inconsistently, increase the values again
(e.g. 4000 ms and 6 MiB, or restore the defaults). Lower values trade some
format-detection robustness for faster startup; they cannot guarantee a
particular start time.

Caching note:
------------------------------------------------
WATERMeDIA's FFmpeg response cache is not used for every media response and
does not cache HLS/DASH inputs. Therefore a larger cache is not a guaranteed
solution for YouTube startup, and this build does not alter WATERMeDIA's global
cache settings.

Quality note:
------------------------------------------------
Visual Craft keeps WATERMeDIA's default first resolved source (source index 0)
rather than forcing a fixed resolution. WATERMeDIA resolves source variants,
but its public player factory does not document a network-adaptive bitrate
controller that can be configured by this mod. "Auto" here means using the
default resolved source, not guaranteeing automatic quality changes during
playback.

Troubleshooting:
------------------------------------------------
For diagnostics, set the WATERMeDIA logger to DEBUG in the logging config and
check the WaterMedia log for source resolution and FFmpeg startup errors.


Audio-engine isolation (Visual Craft integration):
------------------------------------------------
Visual Craft now prefers WATERMeDIA's Java Sound engine when the installed
WATERMeDIA API exposes it. The OpenAL engine binds to the OpenAL context that
was current when it was created, and later engine calls must use that context
on the calling thread. Visual Craft updates volume from the Minecraft client
tick, which is not a safe place to call an OpenAL-bound engine. Java Sound is
thread-safe and does not share Minecraft's OpenAL context. If the installed
WATERMeDIA build does not provide Java Sound, Visual Craft falls back to
OpenAL for compatibility.

Sound settings placement:
------------------------------------------------
The Visual Craft volume control is now inserted as a real row in Minecraft's
Sound Options list, immediately after the vanilla sound-category rows. It is
no longer a floating widget positioned over the screen. It uses the same
OptionsList layout, hit testing, narration and scrolling behavior as vanilla
settings.

Long-video startup limitation:
------------------------------------------------
The video duration itself is not downloaded in full before playback. The
remaining startup delay for long YouTube videos is normally caused by YouTube
source resolution and FFmpeg stream probing. WATERMeDIA resolves the MRL
source list before Visual Craft can construct the MediaPlayer. The public API
does not expose a supported partial-source player or a fixed 20-30 second
prebuffer control. The lower analyzeDuration/probeSize values above remain an
optional user-side experiment; they can make some videos fail stream detection.
