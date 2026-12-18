# Android Pickleball Voice Scoreboard

A simple, one-screen Android Java app for tracking **Doubles Pickleball** games with two main rally buttons, crisp sporty sound effects, and live referee **Text-to-Speech** announcements.

## Features
- **Two-Button Rally Tracking**: Giant **Team A** and **Team B** court cards with official Doubles Pickleball scoring (`0 - 0 - 2` start, Server 1 / Server 2 rotation, Side-Out, and win-by-2 at 11+ points).
- **Official 3-Number Voice & Display Call**: Shows and announces `Serving - Receiving - Server #` after every tap, with a tap-to-repeat score badge.
- **Per-Team Score Indicators**: Dedicated score pill and 11-segment progress meter inside each team card.
- **Selectable First Server**: Switch who serves first (`SERVE 1ST`) before the opening rally or choose on **New Game**.
- **Customizable Team Colors & Names**: 10 sporty color presets + custom hue slider and team rename support.
- **Visual FX & Audio**: Procedural `SoundPool` effects, referee `TextToSpeech`, point ripple bursts, arcing Side-Out pickleball animation, and confetti win celebration.

## Install on an Android Phone
1. Download the `.apk` from **[Releases](../../releases/latest)**.
2. Open the downloaded `.apk` on your Android device (allow *Install unknown apps* if prompted).

## Run in Android Studio
1. Clone this repository and open the folder in **Android Studio**.
2. Wait for Gradle sync (`compileSdk 37`, `minSdk 24`, Java 17) and click **Run**.
