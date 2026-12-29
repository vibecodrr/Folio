# Folio

Folio is an Android mock-location tool disguised as a small file explorer. It opens on the file browser. Quickly tap the **purple folder icon at the top left three times** to open the interactive map.

[Download the latest APK](https://github.com/vibecodrr/Folio/releases/latest) · Android 9 or newer · No root or map API key required

<p>
  <img src="docs/files.png" alt="Folio file browser with a storage meter, file categories and folder shortcuts" width="300">
  <img src="docs/route.png" alt="Interactive map with numbered route points and speed and loop controls" width="300">
</p>

These previews show the bundled interface with example storage data and a route in London. Map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright).

## Set up Android

1. Install the APK from Releases. Android may ask you to allow installation from the browser or file manager you use to open it.
2. Enable Developer options. On most phones, tap **Settings → About phone → Build number** seven times. Some devices put Build number under Software information.
3. In **Developer options → Select mock location app**, choose **Folio**. Turn on device location.
4. Open Folio and tap its folder logo three times within 1.5 seconds. If prompted, allow notifications so you can stop playback from the notification shade.

Android identifies the simulated fixes as mock. Apps can ignore these fixes, rely on other location sources, or refuse to operate with mock locations enabled. Use on devices you control and for tests you have permission to run.

## Use the map

- **Pin** holds one location. Tap the map, enter a latitude and longitude such as `51.5074, -0.1278`, or search by place name. Tap **Set location**.
- **Route** connects up to 500 points in tap order. Drag a point to move it, or tap the marker to edit its coordinates or remove it. Undo also recovers a cleared route. Paths follow direct geographic segments between points. Add bends manually to follow streets.
- **Speed** offers walking, cycling and driving presets and accepts 1–300 km/h. **Loop** adds a return segment to the first point. Distance and duration include that segment.
- **Save** stores named pins and routes on the device. Reopen them with the bookmark in the header. The last draft is saved automatically.
- **Pause** holds the current location. A completed route holds its last point. Leaving the map keeps playback running. Use **Stop** in the map or notification to remove the test providers. Swiping Folio away also requests cleanup. To turn off mock access entirely, select **None** in Developer options.

Folio uses Android’s test provider API for GPS and tries the network and fused providers when available. Background restrictions or battery savers on some phones can interrupt updates. The app uses a foreground service and a partial wake lock only during playback, including when holding a pin.

## Browse files

Tap **Internal storage** to browse shared device storage directly in Folio. Android 11 and newer will ask you to review **All files access**. Android 9 and 10 use a storage read permission. Once enabled, the four category buttons use Android’s media index. Search the current folder or sort by name, size or date. Folio sends a selected file to a compatible viewer with read access.

You can also keep access limited. Use **Add folder** or **Open file** to select individual items with Android’s document picker. The × on the home screen releases a saved shortcut permission and leaves the original intact.

Tap the **settings icon** in the top bar to manage device access, choose a light, dark or system theme, show hidden files and set the default sort order.

## Data and permissions

- Device access is optional. Android’s All files access permission is broad. Folio uses it only to list and open files in shared internal storage. It has no file upload, modification or deletion functions. Android still restricts private app directories. Folio does not request permission to read your physical location.
- Map tiles load over HTTPS from OpenStreetMap when the map opens. Its tile server receives requests for the viewed area. Place searches use Android’s geocoder, which can send queries to the configured provider. Some devices have no geocoder. Coordinate entry and playback work without a network connection.
- Route drafts and bookmarks stay in app storage. There is no analytics service or Folio account. [Leaflet 1.9.4](https://leafletjs.com/) is bundled with its [license](app/src/main/assets/LEAFLET-LICENSE.txt).

## Build and test

Use JDK 17, Android SDK Platform 35 and Build Tools 35.0.0. Set `ANDROID_HOME` or configure the SDK in Android Studio.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The tests cover geographic interpolation and use Robolectric with a recording location manager to check playback and permission changes on Android 11 and Android 15. The first run downloads the corresponding Android runtime jars.

The installable debug build is in `app/build/outputs/apk/debug/app-debug.apk`. Use `./gradlew assembleRelease` and sign the unsigned APK with your own Android keystore for distribution. Android requires the same signing key to install an update over an existing build.

### Android provider test

On a dedicated Android 11 emulator with USB debugging enabled, install the debug app and the test APK. Select Folio as the mock location app and turn on location before running the last command. This test changes the emulator’s mock position and checks Android’s location service, pause, resume and cleanup. The test runner lives in the separate test APK.

```sh
./gradlew assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w io.github.vibecodrr.folio.test/app.folio.ProviderCheck
```
