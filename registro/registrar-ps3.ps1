#requires -Version 7
# Registra el móvil en la PS3 como mando BD. Se hace una sola vez, en dos pasos seguidos:
#   1. La PS3 apunta la dirección del móvil como mando (registrar_ps3.py).
#   2. El móvil guarda una ficha de la PS3 con la que Android acepta conectar (ficha_ps3.py).
# Presta el Bluetooth del PC a Linux (WSL) unos minutos y al acabar lo devuelve a Windows.
#   -Ensayo   comprueba que todo funciona, sin la PS3
param([switch]$Ensayo, [string]$Distro = 'Ubuntu-24.04', [string]$Movil)

$ErrorActionPreference = 'Stop'
$env:WSL_UTF8 = 1
$adb = (Get-Command adb -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1).Source
if (-not $adb) { $adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" }
if (-not (Test-Path $adb)) { throw 'No encuentro adb. Instálalo con «winget install Google.PlatformTools» y abre otra ventana.' }

$serie = (& $adb devices) -match '\tdevice$' -notmatch '^emulator' | ForEach-Object { ($_ -split '\t')[0] } | Select-Object -First 1
if (-not $Movil) {
    if (-not $serie) { throw 'No veo el móvil por ADB. Conéctalo, o pasa su dirección Bluetooth con -Movil.' }
    $Movil = (& $adb -s $serie shell settings get secure bluetooth_address).Trim()
}
if ($Movil -notmatch '^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$') { throw "Dirección Bluetooth del móvil no válida: $Movil" }

$linea = (usbipd list) -match 'Bluetooth' | Select-Object -First 1
if (-not $linea) { throw 'No encuentro el adaptador Bluetooth del PC.' }
$bus = ($linea.Trim() -split '\s+')[0]
if ($linea -match 'Not shared') { throw "Falta compartir el adaptador. En un PowerShell de administrador: usbipd bind --busid $bus" }

$carpeta = (wsl -d $Distro -e wslpath -a ($PSScriptRoot -replace '\\', '/')).Trim()
$preparar = @'
set -e
systemctl stop bluetooth 2>/dev/null || true
# El kernel de WSL no abre firmware comprimido con zstd; se deja una copia sin comprimir.
for f in /lib/firmware/intel/ibt-*.zst; do
  [ -e "$f" ] || { echo "Aviso: falta el firmware de Intel en Linux (apt install linux-firmware)"; break; }
  [ -e "${f%.zst}" ] || zstd -dqk "$f" || { echo "Aviso: falta zstd en Linux (apt install zstd)"; break; }
done
modprobe vhci_hcd; modprobe btusb
'@ -replace "`r", ''
wsl -d $Distro -u root -e bash -c $preparar
if ($LASTEXITCODE) { throw 'No se ha podido preparar Linux.' }

try {
    if ($serie -and -not $Ensayo) {
        # Móvil y PC no pueden usar a la vez la misma dirección. La app se cierra antes porque en
        # algunos Samsung apagar el Bluetooth con el mando en marcha lo deja atascado.
        & $adb -s $serie shell am force-stop com.ps3remote.app
        Start-Sleep 2
        & $adb -s $serie shell cmd bluetooth_manager disable | Out-Null
        'Bluetooth del móvil apagado mientras dura el registro.'
    }
    usbipd attach --wsl $Distro --busid $bus
    if ($LASTEXITCODE) { throw 'Windows no ha prestado el adaptador Bluetooth.' }
    wsl -d $Distro -u root -e bash -c 'for i in $(seq 30); do [ -e /sys/class/bluetooth/hci0 ] && break; sleep 1; done; sleep 4; systemctl stop bluetooth 2>/dev/null; [ -e /sys/class/bluetooth/hci0 ]'
    if ($LASTEXITCODE) { throw 'Linux no ha reconocido el adaptador Bluetooth. Mira los avisos de arriba y registro/README.md.' }
    $extra = if ($Ensayo) { '--ensayo' } else { '--minutos=10' }
    wsl -d $Distro -u root -e python3 -B -u "$carpeta/registrar_ps3.py" $Movil $extra | Tee-Object -Variable salida
    $ps3 = $salida | Select-String '^PS3=(.+)$' | ForEach-Object { $_.Matches[0].Groups[1].Value } | Select-Object -First 1
    if ($ps3) {
        "La PS3 ya tiene registrado tu móvil. Su dirección es $ps3"
        # El PC va a usar la dirección de la PS3: encendida, contestarían los dos.
        Read-Host 'Apaga la PS3 desde su menú (en reposo vale) y pulsa Intro' | Out-Null
        if ($serie) { & $adb -s $serie shell cmd bluetooth_manager enable | Out-Null }
        else { Read-Host 'Enciende el Bluetooth del móvil y pulsa Intro' | Out-Null }
        Start-Sleep 6
        'Ahora saldrá en el móvil un aviso para vincular «PS3»: acéptalo.'
        wsl -d $Distro -u root -e python3 -B -u "$carpeta/ficha_ps3.py" $ps3 $Movil
        $ficha = -not $LASTEXITCODE
    }
}
finally {
    usbipd detach --busid $bus
    if ($serie -and -not $Ensayo) { & $adb -s $serie shell cmd bluetooth_manager enable | Out-Null }
}

if ($ficha) {
    'Listo. El PC ya no hace falta.'
    Start-Sleep 5
    if ($serie) { & $adb -s $serie shell am start -n com.ps3remote.app/.MainActivity --es ps3 $ps3 | Out-Null }
}
