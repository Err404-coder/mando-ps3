# Mando PS3 (PS3 remote for Android)

**English** · [Español](README.es.md)

A **free** Android app that works as the PS3's Bluetooth BD Remote Control, with all 51 buttons. No root, no Wi-Fi and
no extra hardware: the console accepts it as its own remote. No ads, no accounts and no internet connection.

<img src="docs/captura.png" width="260" alt="The app: the BD remote's buttons on the phone screen">

The remote's buttons are labelled in English, but the app's messages are only in Spanish for now.

## Download

1. Get the APK from the [latest release](https://github.com/Err404-coder/mando-ps3/releases/latest).
2. Follow the **[first-time setup guide](registro/README.md)**. You only do it once, with a Windows PC that has
   Bluetooth. Without it, the PS3 won't recognise the phone.

Only tested on a Samsung Galaxy A36 running Android 17. It may not work on other phones.

## How to use it

- **PS3 off:** press PS in the app and the console turns on.
- **PS3 already on: turn off Bluetooth on the phone**, then press any button in the app. With Bluetooth on, the app
  connects but the console ignores it; the app warns you and offers to turn Bluetooth off, then reconnects by itself.
  Once connected you can turn Bluetooth back on, and the remote keeps working.

To connect with Bluetooth turned off, Android's Bluetooth scanning must be enabled (Settings › Location › Location
services). That is what keeps the radio running.

While connected, a permanent notification keeps the connection alive.

**Don't remove "PS3" from the phone's paired devices**, even if Android says it is no longer paired: it stores the
record that makes the connection possible. If you remove it, you have to do the setup again.

## How it works

| Problem | Solution |
|---|---|
| The PS3 looks for its remote with a limited inquiry (LIAC), which Android doesn't answer | The PC answers it once, using the phone's address (`registrar_ps3.py`) |
| Android's HID profile requires authentication, which the PS3 doesn't answer | The app opens L2CAP channels 17 and 19 directly, without authentication (`HidChannel.kt`) |
| A PS3 that is already on checks the caller's Bluetooth class and rejects phones | Connect with Bluetooth turned off, which changes that class; or let the phone turn the console on, in which case it doesn't check |
| Android 17 only opens such channels, to devices without ERTM, if they advertise a certain service | The PC takes the PS3's address, advertises that service and pairs with the phone (`ficha_ps3.py`) |

## Requirements and limits

- Android 17, or an earlier version that includes `l2c_should_skip_ertm`. Only tested on a Galaxy A36.
- `createInsecureL2capSocket` is not a public function: the app couldn't be published on Google Play, and a future
  Android version could remove it.
- It isn't possible on iPhone.

## Building

```powershell
$env:JAVA_HOME="$env:ProgramFiles\Android\Android Studio\jbr"; .\gradlew.bat testDebugUnitTest assembleDebug
```

For the signed version, add a `firma=path/firma.properties` line to `local.properties` and use `assembleRelease`. That
file contains `archivo` (keystore file), `alias` and `clave` (password). Without it, `assembleRelease` leaves the APK
unsigned.

## Code

- `protocol/`: the remote's buttons and reports.
- `bluetooth/`: channels and connection.
- `ui/`: remote and dialogs.
- `registro/`: setup from the PC.

## Tested with the PS3

With the same address and the same reports, the console replies `49 01 10 00` (GET_REPORT) and obeys class `0x00250C`,
but ignores `0x5A020C`, the phone's class. When the app turns the console on, it asks the phone the same thing and the
menu responds. The 51 buttons have not all been checked one by one yet.

The console only rejects one bit of that class: the *Capturing* service bit (`0x080000`). Testing from the PC with the
PS3 already on, `0x40020C`, `0x10020C` and `0x02020C` were accepted and `0x08020C` was not.

Android clears that bit when it stops the A2DP audio profile, which happens when Bluetooth is turned off. If Bluetooth
scanning is enabled, the radio keeps running (`BLE_ON` state), advertises `0x52020C` and still lets apps open the
channels. On 2026-12-16, with a video playing on a PS3 that was already on, the console obeyed PAUSE and PLAY in that
state without sending GET_REPORT first, so in that case the app doesn't treat its absence as being ignored. The
connection survives turning Bluetooth back on: the console only checks the class when connecting.

Sources: [remote protocol (Fedora)](https://fedoraproject.org/wiki/Features/PlayStationBDRemote),
[limited inquiry and unauthenticated connection (harmony-ng)](https://github.com/avias8/harmony-ng/pull/1).

## License

Freeware: you may use, modify and share it for free, but **you may not sell it or use it commercially**. It comes with
no warranty. The full terms are in [LICENSE.md](LICENSE.md) (PolyForm Noncommercial 1.0.0).

The app includes AndroidX, Jetpack Compose and the Kotlin libraries, under the
[Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0) license.

This is an independent project, not affiliated with Sony Interactive Entertainment. "PlayStation" and "PS3" are
trademarks of Sony and are mentioned only to indicate compatibility.
