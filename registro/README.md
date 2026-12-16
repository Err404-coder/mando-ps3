# First-time setup with the PS3

**English** · [Español](README.es.md)

You only do this **once**. After that the PC is no longer needed: the phone connects to the console on its own.

The PS3 can't find an Android phone when it searches for remotes, so the PC answers for it. For a few minutes the PC
uses your phone's Bluetooth address, the PS3 registers it as a remote and, from then on, the phone is the one that
connects.

The script and the app show their messages in Spanish. This guide quotes them as they appear, with a translation.

## What you need

- A PS3. It doesn't need to be modified.
- An **Android** phone. Only tested on a Samsung Galaxy A36 with Android 17; it may not work on others. It isn't
  possible on iPhone.
- A **Windows 11** PC with Bluetooth, close to the PS3. Only tested with Intel Bluetooth (AX211). Other adapters will
  do if they allow their address to be changed; the rehearsal in step 4 checks this without touching the console.
- A regular controller to move around the PS3 menu.

> During the setup, the PC has no Bluetooth. If your mouse, keyboard or headphones use Bluetooth, keep a wired mouse
> and keyboard at hand.

## 1. Prepare the PC

Open PowerShell **as administrator** and install the programs:

```powershell
winget install Microsoft.PowerShell
```

```powershell
winget install dorssel.usbipd-win
```

```powershell
winget install Google.PlatformTools
```

```powershell
wsl --install -d Ubuntu-24.04
```

Restart the PC if asked. The first time you open Ubuntu it will ask you to create a user. Then update WSL and install
what's missing inside Linux:

```powershell
wsl --update
```

```powershell
wsl -d Ubuntu-24.04 -u root -e sh -c "apt update && apt install -y bluez zstd linux-firmware"
```

## 2. Allow Linux to borrow the Bluetooth adapter

In PowerShell **as administrator**, find the line for your Bluetooth adapter and note its number (`BUSID`, for example
`2-10`):

```powershell
usbipd list
```

Share it, replacing `2-10` with yours:

```powershell
usbipd bind --busid 2-10
```

## 3. Install the app on the phone

1. On the phone, go to **Settings › About phone › Software information** and tap **Build number** seven times. On
   non-Samsung phones it is usually directly in **About phone**.
2. In **Settings › Developer options**, turn on **USB debugging**.
3. Connect the phone to the PC by USB and accept the prompt on its screen.
4. Download the APK from the [latest release](https://github.com/Err404-coder/mando-ps3/releases/latest) and install it
   from a new PowerShell window, changing the name if yours is different:

   ```powershell
   adb install "$HOME\Downloads\mando-ps3-1.0.0.apk"
   ```

5. Open the app and grant the Bluetooth permission.

On Samsung phones, if the installation is blocked, temporarily turn off **Settings › Security and privacy › Auto
Blocker**, and turn it back on when you finish.

Leave the phone connected to the PC, with Bluetooth on.

## 4. Do a rehearsal, without the PS3

Download this repository with **Code › Download ZIP** and unzip it. Open **PowerShell 7** (not necessarily as
administrator) in that folder:

```powershell
pwsh -ExecutionPolicy Bypass -File registro\registrar-ps3.ps1 -Ensayo
```

You should see `ENSAYO CORRECTO` (rehearsal successful). If you don't, check [Troubleshooting](#troubleshooting) before
going on.

## 5. Register the phone on the PS3

1. Turn on the PS3 and run this on the PC:

   ```powershell
   pwsh -ExecutionPolicy Bypass -File registro\registrar-ps3.ps1
   ```

2. Wait until the PC says `Visible como mando BD. Inicia el registro en la PS3.` (visible as a BD remote, start the
   registration on the PS3).
3. On the PS3, go to **Settings › Accessory Settings › Register BD Remote Control** and start the registration. The
   console will ask you to press START and ENTER at the same time: **don't touch anything**, the PC does it for you.
4. When the PC says `La PS3 ya tiene registrado tu móvil` (the PS3 has registered your phone), **write down the address
   it shows**: it is your console's. Then **turn off the PS3** from its menu (standby, with the red light, is fine) and
   press Enter on the PC.
5. The phone will ask you to pair with **"PS3"**. Accept.
6. When the PC says `Listo` (done), the app opens with your console's address already filled in. Tap **Conectar**
   (Connect): the PS3 should turn on and obey.

You can now unplug the phone from the PC.

## Afterwards

- **PS3 off:** press PS in the app.
- **PS3 already on:** turn off Bluetooth on the phone, press any button in the app and, once it connects, turn
  Bluetooth back on if you want. This needs Bluetooth scanning to be enabled, in **Settings › Location › Location
  services**.
- **Don't remove "PS3"** from the phone's paired devices, even if Android says it is no longer paired. If you remove
  it, repeat step 5.

If you won't repeat the setup, you can stop sharing the PC's Bluetooth adapter from PowerShell as administrator, with
`usbipd unbind --busid` and your number.

## Troubleshooting

| What happens | What to do |
|---|---|
| `No encuentro adb` (adb not found) | Close PowerShell and open it again. If it still fails, repeat `winget install Google.PlatformTools` |
| `No veo el móvil por ADB` (phone not found over ADB) | Check the cable, USB debugging and the prompt on the phone. You can also type its address yourself: `-Movil 00:11:22:33:44:55`. It is in **Settings › About phone › Status information** |
| `Dirección Bluetooth del móvil no válida` (invalid phone address) | Your phone doesn't provide it over ADB: pass it with `-Movil`, as above |
| `No encuentro el adaptador Bluetooth del PC` (PC Bluetooth adapter not found) | Turn on Bluetooth in Windows and check that the adapter appears in `usbipd list` |
| `Falta compartir el adaptador` (adapter not shared) | Repeat step 2 |
| `falta zstd` or `falta el firmware` (zstd or firmware missing) | Repeat the last command in step 1 |
| `Linux no ha reconocido el adaptador` (Linux didn't recognise the adapter) | Run `wsl --update` and `wsl --shutdown`, then try again. If it still fails, that adapter isn't compatible |
| `cambiar la dirección: el adaptador responde error` (error changing the address) | The adapter doesn't allow its address to be changed. Try another PC or another USB adapter |
| The PS3 doesn't find the remote | Move the PC closer to the console and restart the search when `Visible como mando BD` appears again |
| The phone rejects the pairing, or the prompt doesn't appear | Make sure the PS3 is off and the phone's Bluetooth is on. If a "PS3" was already paired, remove it and repeat step 5 |
| The PC still has no Bluetooth at the end | Run `usbipd detach --busid` with your number, or restart the PC. Its original address comes back by itself |
| The app connects, but the PS3 ignores it | The console was already on: turn off the phone's Bluetooth and press a button |

If you ask for help in public, **remove any addresses** that look like `00:11:22:33:44:55` from the messages first: they
identify your phone and your console.

## What has been tested

Both registrations (on the PS3 and on the phone) worked with a real PS3, run separately and with the console off for
the second one. The script that chains them reproduces those conditions, but it hasn't yet been run from start to
finish with a console.
