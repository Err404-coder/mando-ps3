# Primera sincronización con la PS3

[English](README.md) · **Español**

Esto se hace **una sola vez**. Después el PC ya no hace falta: el móvil se conecta solo a la consola.

La PS3 no encuentra un móvil Android cuando busca mandos. Por eso el PC contesta en su lugar: durante unos minutos
usa la dirección Bluetooth de tu móvil, la PS3 la apunta como mando y, desde entonces, quien se conecta es el móvil.

## Qué necesitas

- Una PS3. No hace falta modificarla.
- Un móvil **Android**. Probado solo en un Samsung Galaxy A36 con Android 17; en otros puede no funcionar. En iPhone
  no es posible.
- Un PC con **Windows 11** y Bluetooth, cerca de la PS3. Probado solo con Bluetooth Intel (AX211). Otros adaptadores
  valen si dejan cambiar su dirección; el ensayo del paso 4 lo comprueba sin tocar la consola.
- Un mando normal para moverte por el menú de la PS3.

> Mientras dura el registro, el PC se queda sin Bluetooth. Si tu ratón, teclado o auriculares van por Bluetooth, ten
> a mano un ratón y un teclado con cable.

## 1. Prepara el PC

Abre PowerShell **como administrador** e instala los programas:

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

Reinicia el PC si te lo pide. Al abrir Ubuntu por primera vez te hará crear un usuario. Después, actualiza WSL e
instala lo que falta dentro de Linux:

```powershell
wsl --update
```

```powershell
wsl -d Ubuntu-24.04 -u root -e sh -c "apt update && apt install -y bluez zstd linux-firmware"
```

## 2. Permite prestar el Bluetooth a Linux

En PowerShell **como administrador**, busca la línea de tu adaptador Bluetooth y quédate con su número (`BUSID`, por
ejemplo `2-10`):

```powershell
usbipd list
```

Compártelo, cambiando `2-10` por el tuyo:

```powershell
usbipd bind --busid 2-10
```

## 3. Instala la app en el móvil

1. En el móvil, entra en **Ajustes › Acerca del teléfono › Información de software** y toca siete veces **Número de
   compilación**. En los que no son Samsung, el número suele estar directamente en **Acerca del teléfono**.
2. En **Ajustes › Opciones de desarrollador**, activa **Depuración USB**.
3. Conecta el móvil al PC por USB y acepta el aviso que sale en su pantalla.
4. Descarga el APK de la [última versión](https://github.com/Err404-coder/mando-ps3/releases/latest) e instálalo desde
   una ventana nueva de PowerShell, cambiando el nombre si el tuyo es otro:

   ```powershell
   adb install "$HOME\Downloads\mando-ps3-1.0.0.apk"
   ```

5. Abre la app y dale el permiso de Bluetooth.

En los Samsung, si no deja instalar, desactiva mientras tanto **Ajustes › Seguridad y privacidad › Bloqueador
automático**, y vuelve a activarlo al terminar.

Deja el móvil conectado al PC y con el Bluetooth encendido.

## 4. Haz un ensayo, sin la PS3

Descarga este repositorio con **Code › Download ZIP** y descomprímelo. Abre **PowerShell 7** (no hace falta que sea de
administrador) en esa carpeta:

```powershell
pwsh -ExecutionPolicy Bypass -File registro\registrar-ps3.ps1 -Ensayo
```

Tiene que aparecer `ENSAYO CORRECTO`. Si no sale, mira [Si algo falla](#si-algo-falla) antes de seguir.

## 5. Registra el móvil en la PS3

1. Enciende la PS3 y, en el PC, ejecuta:

   ```powershell
   pwsh -ExecutionPolicy Bypass -File registro\registrar-ps3.ps1
   ```

2. Espera a que el PC diga `Visible como mando BD. Inicia el registro en la PS3.`
3. En la PS3, entra en **Ajustes › Ajustes de accesorios › Registrar mando a distancia BD** e inicia el registro.
   La consola pedirá pulsar START y ENTER a la vez: **no toques nada**, lo hace el PC.
4. Cuando el PC diga que la PS3 ya tiene registrado tu móvil, **apunta la dirección que muestra**: es la de tu
   consola. Luego **apaga la PS3** desde su menú (vale con dejarla en reposo, con la luz roja) y pulsa Intro en el PC.
5. En el móvil saldrá un aviso para vincular **«PS3»**. Acéptalo.
6. Cuando el PC diga `Listo`, se abrirá la app con la dirección de tu consola ya puesta. Pulsa **Conectar**: la PS3
   debería encenderse y obedecer.

Ya puedes desconectar el móvil del PC.

## Después

- **PS3 apagada:** pulsa PS en la app.
- **PS3 ya encendida:** apaga el Bluetooth del móvil, pulsa cualquier botón en la app y, cuando conecte, vuelve a
  encenderlo si quieres. Necesita tener activada la búsqueda de dispositivos Bluetooth, en **Ajustes › Ubicación ›
  Servicios de ubicación**.
- **No borres «PS3»** de los dispositivos vinculados del móvil, aunque Android diga que ya no está vinculada. Si la
  borras, repite el paso 5.

Si no vas a repetir el registro, puedes dejar de compartir el Bluetooth del PC desde PowerShell de administrador, con
`usbipd unbind --busid` y tu número.

## Si algo falla

| Qué pasa | Qué hacer |
|---|---|
| `No encuentro adb` | Cierra PowerShell y ábrelo otra vez. Si sigue igual, repite `winget install Google.PlatformTools` |
| `No veo el móvil por ADB` | Revisa el cable, la depuración USB y el aviso del móvil. También puedes escribir su dirección a mano: `-Movil 00:11:22:33:44:55`. Está en **Ajustes › Acerca del teléfono › Información de estado** |
| `Dirección Bluetooth del móvil no válida` | Tu móvil no la da por ADB: pásala con `-Movil`, como arriba |
| `No encuentro el adaptador Bluetooth del PC` | Enciende el Bluetooth de Windows y comprueba que salga en `usbipd list` |
| `Falta compartir el adaptador` | Repite el paso 2 |
| `falta zstd` o `falta el firmware` | Repite el último comando del paso 1 |
| `Linux no ha reconocido el adaptador` | Ejecuta `wsl --update` y `wsl --shutdown`, y prueba otra vez. Si sigue igual, ese adaptador no es compatible |
| `cambiar la dirección: el adaptador responde error` | El adaptador no deja cambiar su dirección. Prueba con otro PC u otro adaptador USB |
| La PS3 no encuentra el mando | Acerca el PC a la consola y reinicia la búsqueda cuando salga otra vez `Visible como mando BD` |
| El móvil rechaza el emparejamiento o no sale el aviso | Comprueba que la PS3 esté apagada y el Bluetooth del móvil encendido. Si ya había una «PS3» vinculada, bórrala y repite el paso 5 |
| El PC sigue sin Bluetooth al acabar | Ejecuta `usbipd detach --busid` con tu número, o reinicia el PC. Su dirección original vuelve sola |
| La app conecta, pero la PS3 no hace caso | Ya estaba encendida: apaga el Bluetooth del móvil y pulsa un botón |

Si pides ayuda en público, **borra antes las direcciones** con forma `00:11:22:33:44:55` de los mensajes: identifican
tu móvil y tu consola.

## Qué está comprobado

Los dos registros (en la PS3 y en el móvil) funcionaron con una PS3 real, ejecutados por separado y con la consola
apagada en el segundo. El script que los encadena reproduce esas condiciones, pero todavía no se ha ejecutado entero de
una vez con una consola.
