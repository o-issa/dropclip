# DropClip

A small Android app that saves a video as MP3 or MP4, directly on the phone.
No server, no account, no ads.

## Use

1. In YouTube, tap **Share** and choose **DropClip**, or paste one or more links in the app.
2. Check the name and picture shown above the link.
3. Choose MP3, or MP4 with a maximum quality.
4. Tap **Add to queue**. Downloads run one by one and are saved in `Downloads/DropClip`.

A failed download doesn't stop the others; tap **Retry** to try it again. The queue is kept
only while the app is running.

Needs Android 10 or newer.

## Install

Download `DropClip.apk` from this repository's **Releases** page, open it on the phone,
and allow installing from that source.

Newer versions install over older ones. The exception is 0.2.0 and older: uninstall those
first (your downloaded files stay).

## Build

Open the folder in Android Studio, or with JDK 17, Gradle 8.13 and the Android SDK:

    gradle assembleDebug

GitHub Actions also builds the APK on every push to `main`. Pushing a tag such as `v0.1.0`
creates a release.

## How it works

- `MainActivity`: the screen and the Share menu entry
- `DownloadService`: works through the queue: downloads, converts, copies to Downloads
- `VideoPreview`: gets the name, channel and picture for a link
- `Links`: finds the links in shared text
- `DownloadQueue`: the list of downloads, shared between the service and the screen

Downloading is done by [yt-dlp](https://github.com/yt-dlp/yt-dlp) and conversion by
[FFmpeg](https://ffmpeg.org), through
[youtubedl-android](https://github.com/yausername/youtubedl-android).
The app updates yt-dlp from its official GitHub releases, at most once a day.

## Responsible use

Only save videos you own or have permission to download. YouTube's terms restrict
downloading, and copyright law applies. This project is not affiliated with YouTube or Google.

## License

[GPL-3.0](LICENSE)
