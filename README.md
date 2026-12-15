# PacePilot

PacePilot is an Android running tracker built with Kotlin and Jetpack Compose. It records outdoor runs with the phone's GPS and keeps tracking in a foreground service while the screen is off.

## Features

- Track run duration, distance, current and average pace, and speed.
- Pause and resume runs, then review the route and kilometre splits.
- Browse saved runs and their details.
- Learn separate walking and running stride estimates from runs recorded with the phone. Use steps and time to estimate distance for a phone-free workout.
- Save workout history on the device.

GPS distance and stride-based distance are estimates. The app does not currently read heart-rate data from a watch.

## Open in Android Studio

1. Clone this repository or download its source.
2. In Android Studio, choose **Open** and select the PacePilot project folder (the folder containing `settings.gradle.kts`).
3. Install Android SDK Platform 37 if Android Studio requests it, then let Gradle sync.
4. Connect an Android device or start an emulator, select the `app` run configuration, and press **Run**.

The Gradle wrapper is included. The app's minimum Android version is API 26 (Android 8.0).

## Run tracking permissions

Allow precise location when prompted and turn on Location on the phone before starting an outdoor run. PacePilot uses a location foreground service to continue tracking with the screen off. Android may also ask for notification permission. Activity recognition is used for phone step counts where available.

## Tech stack

- Kotlin
- Jetpack Compose and Material 3
- Android Location APIs and a location foreground service
- Gradle version catalog and wrapper
