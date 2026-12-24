# DropClip

A small Android app that saves a video as MP3 or MP4, directly on the phone.
No server, no account, no ads.

## Use

1. In YouTube, tap **Share** and choose **DropClip** (or paste a link in the app).
2. Check the name and picture shown above the link.
3. Choose MP3, or MP4 with a maximum quality.
4. Tap **Download**. Files are saved in `Downloads/DropClip`.

Needs Android 10 or newer.

## Install

Download `DropClip.apk` from this repository's **Releases** page, open it on the phone,
and allow installing from that source.

These are test-signed builds: to move to a newer one, uninstall the old one first.
Your downloaded files stay.

## Build

Open the folder in Android Studio, or with JDK 17, Gradle 8.13 and the Android SDK:

    gradle assembleDebug

GitHub Actions also builds the APK on every push to `main`. Pushing a tag such as `v0.1.0`
creates a release.

## How it works

- `MainActivity`: the screen and the Share menu entry
- `DownloadService`: runs the download, converts it, copies it to Downloads
- `VideoPreview`: gets the name, channel and picture for a link
- `Links`: finds the link in shared text
- `DownloadState`: progress shared between the service and the screen

Downloading is done by [yt-dlp](https://github.com/yt-dlp/yt-dlp) and conversion by
[FFmpeg](https://ffmpeg.org), through
[youtubedl-android](https://github.com/yausername/youtubedl-android).
The app updates yt-dlp from its official GitHub releases, at most once a day.

## Responsible use

Only save videos you own or have permission to download. YouTube's terms restrict
downloading, and copyright law applies. This project is not affiliated with YouTube or Google.

## License

[GPL-3.0](LICENSE)
