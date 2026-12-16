# Mando PS3

[English](README.md) · **Español**

App Android **gratuita** que funciona como el mando BD Bluetooth de la PS3, con sus 51 botones. Sin root, sin wifi
y sin hardware añadido: la consola la acepta como su propio mando. Sin anuncios, sin cuentas y sin conexión a internet.

<img src="docs/captura.png" width="260" alt="La app: los botones del mando BD en la pantalla del móvil">

## Descarga

1. Baja el APK de la [última versión](https://github.com/Err404-coder/mando-ps3/releases/latest).
2. Sigue la **[guía de primera sincronización](registro/README.es.md)**: hace falta una sola vez, con un PC con Windows y
   Bluetooth. Sin ella, la PS3 no reconoce el móvil.

Probada solo en un Samsung Galaxy A36 con Android 17. En otros móviles puede no funcionar.

## Uso

- **PS3 apagada:** pulsa PS en la app y se enciende.
- **PS3 ya encendida: apaga el Bluetooth del móvil** y pulsa cualquier botón. Con el Bluetooth encendido conecta
  pero la consola no hace caso; la app lo avisa y ofrece apagarlo, y al hacerlo conecta sola. Una vez conectado se
  puede volver a encender: sigue obedeciendo.

Para conectar con el Bluetooth apagado, en Android tiene que estar activada la búsqueda de dispositivos
Bluetooth (Ajustes › Ubicación › Servicios de ubicación), que es lo que mantiene la radio en marcha.

Mientras dura la conexión hay una notificación fija que la mantiene viva.

**No elimines «PS3» de los dispositivos vinculados del móvil**, aunque Android avise de que ya no está
vinculada: ahí se guarda la ficha que permite conectar. Si se borra, hay que repetir el registro.

## Cómo funciona

| Problema | Solución |
|---|---|
| La PS3 busca su mando con una búsqueda limitada (LIAC) que Android no contesta | El PC la contesta una vez usando la dirección del móvil (`registrar_ps3.py`) |
| El perfil HID de Android exige autenticación y la PS3 no la contesta | La app abre directamente los canales L2CAP 17 y 19, sin autenticación (`HidChannel.kt`) |
| Una PS3 encendida mira la clase Bluetooth de quien conecta y descarta a un teléfono | Se conecta con el Bluetooth apagado, que cambia esa clase; o la enciende el móvil, y entonces no la mira |
| Android 17 solo abre canales así, hacia equipos sin ERTM, si anuncian cierto servicio | El PC adopta la dirección de la PS3, lo anuncia y se empareja con el móvil (`ficha_ps3.py`) |

## Requisitos y límites

- Android 17, o uno anterior que incluya `l2c_should_skip_ertm`. Probado solo en un Galaxy A36.
- `createInsecureL2capSocket` no es una función pública: no se podría publicar en Google Play y una versión
  futura de Android podría quitarla.
- No es posible en iPhone.

## Compilar

```powershell
$env:JAVA_HOME="$env:ProgramFiles\Android\Android Studio\jbr"; .\gradlew.bat testDebugUnitTest assembleDebug
```

Para la versión firmada, añade a `local.properties` una línea `firma=ruta/firma.properties` y usa `assembleRelease`.
Ese archivo lleva `archivo`, `alias` y `clave`. Sin él, `assembleRelease` la deja sin firmar.

## Código

- `protocol/`: botones e informes del mando.
- `bluetooth/`: canales y conexión.
- `ui/`: mando y diálogos.
- `registro/`: registro desde el PC.

## Comprobado con la PS3

Con la misma dirección y los mismos informes, la consola contesta `49 01 10 00` (GET_REPORT) y obedece a la
clase `0x00250C`, e ignora a `0x5A020C`, la del móvil. Encendida desde la app, pregunta lo mismo al móvil y
el menú responde. Falta repasar uno a uno los 51 botones.

Lo que la consola rechaza es un solo bit de esa clase: el de servicio *Capturing* (`0x080000`). Probando
desde el PC con la PS3 ya encendida, `0x40020C`, `0x10020C` y `0x02020C` fueron aceptadas y `0x08020C` no.

Android quita ese bit cuando para el perfil de audio A2DP, y eso ocurre al apagar el Bluetooth. Si la búsqueda
de dispositivos está activada, la radio sigue en marcha (estado `BLE_ON`), anuncia `0x52020C` y deja abrir los
canales. El 2026-12-16, con un vídeo puesto en la PS3 ya encendida, obedeció a PAUSE y PLAY en ese estado, sin
pedir antes el GET_REPORT: por eso ahí la app no usa su ausencia como señal de que la ignoran. Al volver a
encender el Bluetooth la conexión se mantiene: la consola solo mira la clase al conectar.

Fuentes: [protocolo del mando (Fedora)](https://fedoraproject.org/wiki/Features/PlayStationBDRemote),
[búsqueda limitada y conexión sin autenticar (harmony-ng)](https://github.com/avias8/harmony-ng/pull/1).

## Licencia

Freeware: puedes usarla, modificarla y compartirla gratis, pero **no venderla ni darle un uso comercial**. Se ofrece
sin garantía. Los términos completos, en inglés, están en [LICENSE.md](LICENSE.md) (PolyForm Noncommercial 1.0.0).

La app incluye AndroidX, Jetpack Compose y las bibliotecas de Kotlin, con licencia
[Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0).

Proyecto independiente, sin relación con Sony Interactive Entertainment. «PlayStation» y «PS3» son marcas de Sony y se
mencionan solo para indicar la compatibilidad.
