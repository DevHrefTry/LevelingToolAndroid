# Leveling Tool

**Leveling Tool** is a mobile terrain-measurement app for recording survey-staff readings, comparing point heights against a reference, defining a terrain boundary, and estimating soil removal and fill volumes.

Projects are saved automatically in a local SQLite database, so you can close a project and return to it later.

## Features

### Projects and measurement

- Create, reopen, and manage measurement projects.
- Automatically save project data in SQLite.
- Set a zero/reference point using a staff reading.
- Add measurement points by tapping the interactive grid.
- Record point positions using GPS, with live GPS accuracy information.
- Enter coordinates manually or refresh a point's GPS position.
- Edit staff readings and point positions, delete points, and lock points to prevent accidental changes.
- Undo and redo supported changes.

### Terrain analysis

- View measurement points on an interactive map/grid with a distinct zero-point marker.
- See each point's relative height compared with the reference reading.
- Define a boundary automatically or select its points manually.
- Include points inside the selected boundary automatically; tap perimeter points in order and tap again to remove them.
- Calculate the boundary area and estimate separate soil-removal and soil-fill volumes.
- Choose a target plane based on the zero point, lowest point, highest point, or an individual measured point.
- Inspect the terrain in an interactive 3D view and drag to rotate the model.

### Data, units, and preferences

- Import and export project data using CSV files.
- Work with centimetres and decimal feet for readings, and cubic metres, cubic feet, or cubic yards for volume values.
- Choose light or dark appearance, or follow the system appearance.
- Use the app in seven languages: English, Czech, Polish, German, French, Spanish, and Italian. A system-default language option is also available.

## Typical workflow

1. **Create a project** and give it a name.
2. **Set the zero point** by entering its staff reading. This becomes the reference for the relative-height calculations.
3. **Add measurement points** around the area. Record each staff reading and use GPS positioning or enter coordinates manually.
4. **Review the readings.** The point list shows the relative height of each point compared with the zero point. Edit, lock, or remove points as needed.
5. **Define the terrain boundary.** Use the automatic outline or select the perimeter points manually.
6. **Choose a target plane** (zero, lowest, highest, or a selected point) to calculate the estimated amount of soil to remove or add.
7. **Review the results** in the boundary view or interactive 3D terrain view, then export the data to CSV if needed.

## Screenshots

The screenshots below show the main project flow and the available measurement, calculation, and settings interfaces.

### Main screens

<table>
  <tr>
    <td align="center"><strong>Home screen</strong><br><img src="docs/screenshots/01-home-screen.webp" alt="Leveling Tool home screen with recent projects and project actions" width="220"></td>
    <td align="center"><strong>Measurement workspace</strong><br><img src="docs/screenshots/02-measurement-workspace.webp" alt="Measurement workspace showing the zero point, GPS accuracy, and measured points" width="220"></td>
  </tr>
  <tr>
    <td align="center"><strong>Boundary results</strong><br><img src="docs/screenshots/05-boundary-results.webp" alt="Boundary view with measured points and area and volume calculations" width="220"></td>
    <td align="center"><strong>3D terrain view</strong><br><img src="docs/screenshots/07-three-dimensional-terrain.webp" alt="Interactive three-dimensional terrain model" width="220"></td>
  </tr>
  <tr>
    <td align="center"><strong>Results and CSV export</strong><br><img src="docs/screenshots/08-results-and-csv-export.webp" alt="Terrain results with soil volumes, area, boundary, and CSV export" width="220"></td>
    <td align="center"><strong>Project settings</strong><br><img src="docs/screenshots/10-project-settings.webp" alt="Project settings for project name and measurement units" width="220"></td>
  </tr>
</table>

### Editing and calculation dialogs

<table>
  <tr>
    <td align="center"><strong>Edit a point</strong><br><img src="docs/screenshots/03-edit-point.webp" alt="Edit point dialog with staff reading, position, GPS refresh, manual positioning, and delete actions" width="220"></td>
    <td align="center"><strong>Set the zero point</strong><br><img src="docs/screenshots/04-set-zero.webp" alt="Set zero dialog for entering the reference staff reading" width="220"></td>
  </tr>
  <tr>
    <td align="center"><strong>Select a target plane</strong><br><img src="docs/screenshots/06-target-plane-selection.webp" alt="Target plane options including zero, lowest, highest, and individual points" width="220"></td>
    <td align="center"><strong>Project menu</strong><br><img src="docs/screenshots/09-project-menu.webp" alt="Project menu with export, settings, help, surface lock, and delete actions" width="220"></td>
  </tr>
  <tr>
    <td align="center"><strong>App settings</strong><br><img src="docs/screenshots/11-app-settings.webp" alt="App settings for language, appearance, and measurement help" width="220"></td>
    <td align="center"><strong>Language selection</strong><br><img src="docs/screenshots/12-language-selection.webp" alt="Language selection dialog with system default and seven available languages" width="220"></td>
  </tr>
</table>

## Prebuilt Android APK

A prebuilt release APK is available in the repository at:

[Open the Android release APK folder](app/release/)

Open the folder, download the release `.apk` file to your Android device, and tap the downloaded file to install it. Android may ask you to allow the app you used to download or open the APK to install unknown apps. Only enable this permission for a source you trust.

The app requires **Android 10 (API level 29) or later**.

## Accuracy and intended use

GPS positioning on a phone is approximate and can be off by several metres. The app displays the reported GPS accuracy, but this does not make a phone a precision surveying instrument. Terrain areas and soil volumes are estimates based on the recorded points, readings, and selected boundary and target plane.

**Verify positions, dimensions, and calculated quantities with appropriate measuring equipment before using the results to move soil or make construction decisions.** Do not treat the app as a replacement for professional surveying where precise measurements are required.

## Installation and development

### Android configuration

The Android application module is configured with the following values:

| Setting | Value |
|---|---|
| Application ID / namespace | `com.levelingtool.android` |
| Minimum Android version | Android 10 (API 29) |
| Compile SDK | 37 |
| Target SDK | 37 |
| Android Build Tools | 37.0.0 |
| Java source / target compatibility | Java 11 |
| Version name | `1.0` |
| Version code | `1` |

### Build a release APK

The following command uses the Gradle wrapper from the Android project directory. Run it from the repository root in PowerShell:

```powershell
cd .\LevelingToolAndroid
.\gradlew.bat :app:assembleRelease
```

On macOS or Linux, run:

```bash
cd LevelingToolAndroid
./gradlew :app:assembleRelease
```

When the release build completes, the APK output is placed in:

```text
LevelingToolAndroid/app/build/outputs/apk/release/
```

The release build may require a release signing configuration, depending on how the project is configured. Use a properly signed APK for distribution.
