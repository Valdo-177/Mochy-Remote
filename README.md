<div align="center">

# Mochy Remote

**Un control remoto horizontal para [Mochy en el PC](https://github.com/ryukeicii/Mochy-Desktop), pensado para un teléfono fijo en un soporte.**

*A landscape remote for Mochy Desktop, made for a phone on a stand.*

![Mochy Remote en un Moto G22](docs/player.png)

</div>

---

## ¿Qué es?

La app de Mochy para Android solo funciona en vertical. Mochy Remote es una app aparte, ligera (unos 2 MB), que convierte un teléfono acostado en una pantalla de control para la música que suena en tu PC: portada grande, controles grandes y siempre a la vista, al lado del teclado o junto a un stream deck.

No reemplaza a Mochy: se **vincula con Mochy para PC** igual que la app oficial de Android y le manda las órdenes por la Wi-Fi. No hace falta modificar Mochy en el PC.

## Funciones

- **Pantalla completa y horizontal**, con la portada grande y el fondo teñido con el color de la portada, al estilo del reproductor de Mochy.
- **Controles:** reproducir/pausar, anterior, siguiente, barra de avance táctil, me gusta, aleatorio, repetir y volumen del PC.
- **"A continuación":** muestra la siguiente canción de la cola; al tocarla salta directamente a ella.
- **Estado del PC** siempre visible: conectado, Mochy cerrado, PC fuera de la red o control remoto desactivado.
- **Vinculación con código de 6 dígitos**, con un teclado numérico grande. El PC aparece solo en la lista; si tu red lo oculta, puedes escribir su dirección.
- **Reconexión automática** si el PC cambia de dirección IP.
- **Pensada para un teléfono dedicado:** la pantalla nunca se apaga, sin barras del sistema, y opción de **abrirse sola al encender el teléfono**.

## Requisitos

- **Mochy para PC** abierto, en la misma red Wi-Fi que el teléfono.
- Android 8.0 o superior. Probada en un Moto G22 con Android 12.

## Instalación

No está en Play Store. Compila el APK (ver más abajo) o descárgalo de [Releases](../../releases) si hay uno publicado, e instálalo:

```sh
adb install -r app-release.apk
```

Para que se abra sola al encender el teléfono, Android necesita que tenga el permiso "Mostrar sobre otras apps". Por adb:

```sh
adb shell appops set com.valdo.mochyremote SYSTEM_ALERT_WINDOW allow
```

### Teléfono como pantalla fija (opcional)

Si el teléfono va a estar siempre en un soporte, conectado al cargador, estos ajustes por adb ayudan:

```sh
# la pantalla no se apaga mientras está conectado (USB + cargador + inalámbrico)
adb shell settings put global stay_on_while_plugged_in 7
# sin pantalla de bloqueo (solo si no tiene PIN ni patrón)
adb shell locksettings set-disabled true
# horizontal fijo
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
```

## Cómo vincular

1. En Mochy para PC: **Settings › Device integration › Add device**.
2. En Mochy Remote, toca tu PC en la lista de la izquierda.
3. Escribe el código de 6 dígitos que muestra el PC y toca **Vincular**.

En el PC aparece como **"Mochy Remote · \<nombre del teléfono\>"**. Esta app no comparte biblioteca ni archivos, así que puedes desactivar "compartir biblioteca" para ese dispositivo en el PC; si no lo haces, el PC puede mostrar que la sincronización falló, y no pasa nada.

## Compilar

Necesitas JDK 17 o superior y el Android SDK (API 37).

```sh
git clone https://github.com/Valdo-177/Mochy-Remote.git
cd Mochy-Remote
./gradlew assembleRelease
# APK en app/build/outputs/apk/release/app-release.apk
```

El build de release se firma con la clave de depuración, para poder instalarlo por adb sin keystore. Si vas a distribuirlo, firma con tu propia clave.

**Stack:** Kotlin, Jetpack Compose y Material 3, el mismo de la app oficial de Mochy para Android, sin otras dependencias. Las portadas se cargan y se colorean sin librerías externas.

## Cómo funciona

Mochy para PC trae un pequeño servidor para los dispositivos vinculados (el puerto 47802 para vincular y el 47801 para el control). Mochy Remote:

1. Busca por mDNS los PCs que tienen abierta la ventana de añadir dispositivo (`_mochytv._tcp`).
2. Se vincula con intercambio de claves ECDH (P-256) mezclado con el código de 6 dígitos: la clave compartida nunca viaja por la red.
3. Firma cada petición con HMAC-SHA256 (hora + nonce), así que una orden copiada de la Wi-Fi no sirve para nada.
4. Pregunta `/now` cada segundo mientras la pantalla está visible, y manda las órdenes a `/control`, `/jump`…
5. Si el PC deja de responder, lo vuelve a encontrar por su id en `_mochylink._tcp`.

El código de seguridad y de búsqueda de dispositivos viene de la app oficial, para que el protocolo sea idéntico.

## Hoja de ruta

- **v0.2:** cola completa (ver, saltar, quitar), letra sincronizada en grande y búsqueda.
- **v0.3:** playlists y biblioteca; varios PCs.
- Integración con stream deck / OBS.

¿Ideas o fallos? Abre un [issue](../../issues).

## Créditos

Mochy Remote existe gracias a **Mochy**, un cliente libre de YouTube Music:

- **[Mochy Music](https://github.com/realidkroo/Mochy-Music)** (Android), de [realidkroo](https://github.com/realidkroo). De aquí vienen, adaptados, el protocolo de vinculación y firma (`LinkAuth`), la búsqueda de dispositivos por mDNS, el formato de `/now`, la paleta oscura, la fuente Inter y el icono.
- **[Mochy Desktop](https://github.com/ryukeicii/Mochy-Desktop)** (Windows), de [ryukeicii](https://github.com/ryukeicii). Es el reproductor que esta app controla.

Mochy Remote es un proyecto independiente de la comunidad. No es oficial de Mochy ni está afiliado a YouTube o Google.

Fuente [Inter](https://rsms.me/inter/) de Rasmus Andersson, bajo la licencia SIL Open Font License 1.1.

Desarrollado por [Valdo-177](https://github.com/Valdo-177).

## Licencia

Como Mochy, este proyecto es software libre bajo la **[GNU General Public License v3.0](LICENSE)**: puedes usarlo, estudiarlo, modificarlo y compartirlo, siempre que lo que distribuyas siga siendo GPL-3 y con su código disponible.
