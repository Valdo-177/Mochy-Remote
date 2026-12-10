<div align="center">

  <img src="docs/icon.png" width="128" height="128" alt="Mochy Remote icon"/>

  <h1>Mochy Remote</h1>

  <sub>un control remoto horizontal para Mochy en el PC · a landscape remote for Mochy Desktop</sub>
  <br/><br/>

<p align="center">
  <a href="https://github.com/Valdo-177/Mochy-Remote/stargazers">
    <img src="https://shieldcn.dev/github/stars/Valdo-177/Mochy-Remote.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logoColor=f9e2af" alt="Stars">
  </a>
  <a href="https://github.com/Valdo-177/Mochy-Remote/releases/latest">
    <img src="https://shieldcn.dev/github/release/Valdo-177/Mochy-Remote.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logoColor=cba6f7" alt="Release">
  </a>
  <a href="#instalación">
    <img src="https://shieldcn.dev/badge/Android-8.0%2B%20%C2%B7%20Horizontal-313244.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logo=android&logoColor=a6e3a1" alt="Android 8.0+, horizontal">
  </a>
  <a href="https://github.com/ryukeicii/Mochy-Desktop">
    <img src="https://shieldcn.dev/badge/Mochy%20Desktop-Get%20the%20app-313244.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logoColor=94e2d5" alt="Mochy Desktop">
  </a>
  <a href="https://github.com/realidkroo/Mochy-Music">
    <img src="https://shieldcn.dev/badge/Mochy%20Music-Android%20app-313244.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logoColor=fab387" alt="Mochy Music for Android">
  </a>
  <a href="LICENSE">
    <img src="https://shieldcn.dev/badge/License-GPL--3.0-313244.svg?mode=dark&radius=999&font=geist&split=true&height=28&fontSize=13&labelColor=1e1e2e&labelTextColor=ffffff&color=313244&valueColor=ffffff&logoColor=b4befe" alt="GPL-3.0">
  </a>
</p>

  <img src="docs/player.png" width="760" alt="Mochy Remote en un Moto G22"/>

</div>


> [!WARNING]
> Mochy Remote está en sus primeras versiones (v0.3), así que puede tener fallos. Reportarlos en [issues](../../issues) ayuda muchísimo.

---

## ¿Qué es?

La app de Mochy para Android solo funciona en vertical. Mochy Remote es una app aparte, ligera (unos 2 MB), que convierte un teléfono acostado en una pantalla de control para la música que suena en tu PC: portada grande, controles grandes y siempre a la vista, al lado del teclado o junto a un stream deck.

No reemplaza a Mochy: se **vincula con Mochy para PC** igual que la app oficial de Android y le manda las órdenes por la Wi-Fi. No hace falta modificar Mochy en el PC.

## Funciones

- **Pantalla completa y horizontal**, con la portada grande y el fondo teñido con el color de la portada, al estilo del reproductor de Mochy.
- **Controles:** reproducir/pausar, anterior, siguiente, barra de avance táctil, me gusta, aleatorio, repetir y volumen del PC.
- **"A continuación":** muestra la siguiente canción de la cola; al tocarla salta directamente a ella.
- **Letra sincronizada:** grande y con la línea que se canta resaltada, siguiendo la canción. Al tocar una línea, la canción salta a ese punto.
- **Cola:** la canción actual y las siguientes del PC; toca una para saltar a ella o quítala con la ✕.
- **Biblioteca:** tus playlists de Mochy, tus "Me gusta" y lo escuchado hace poco. Búscalas por nombre o busca canciones por título, artista o álbum; reprodúcelas en orden o en aleatorio, o añade canciones a la cola.
- **Estado del PC** siempre visible: conectado, Mochy cerrado, PC fuera de la red o control remoto desactivado.
- **Varios PCs:** vincula todos los que uses y cambia entre ellos tocando el nombre del PC, sin desvincular nunca. Con **"Seguir la música"**, si pones música en otro PC, o el actual se apaga o cierras Mochy, el remote se cambia solo.
- **Jam:** marca varios PCs y los botones (reproducir/pausar, siguiente, avanzar, poner una playlist) van a todos a la vez. Al unir un PC, empieza en la misma canción y en el mismo punto que el principal.
- **Vinculación con código de 6 dígitos**, con un teclado numérico grande. El PC aparece solo en la lista; si tu red lo oculta, puedes escribir su dirección.
- **Reconexión automática** si el PC cambia de dirección IP.
- **Pensada para un teléfono dedicado:** la pantalla nunca se apaga, sin barras del sistema, y opción de **abrirse sola al encender el teléfono**.

## Capturas

<table>
  <tr>
    <td align="center"><img src="docs/lyrics.png" width="400" alt="Letra sincronizada"/><br/><b>Letra sincronizada</b></td>
    <td align="center"><img src="docs/queue.png" width="400" alt="Cola"/><br/><b>Cola</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/library.png" width="400" alt="Biblioteca"/><br/><b>Biblioteca</b></td>
    <td align="center"><img src="docs/playlist.png" width="400" alt="Una playlist"/><br/><b>Una playlist</b></td>
  </tr>
  <tr>
    <td align="center" colspan="2"><img src="docs/computers.png" width="400" alt="Tus PCs"/><br/><b>Tus PCs: cambiar de PC, jam y seguir la música</b></td>
  </tr>
</table>

## Requisitos

- **Mochy para PC** abierto, en la misma red Wi-Fi que el teléfono.
- Android 8.0 o superior. Probada en un Moto G22 con Android 12.

## Instalación

1. Abre la [última release](https://github.com/Valdo-177/Mochy-Remote/releases/latest).
2. Descarga **`Mochy-Remote-<versión>.apk`** desde el teléfono.
3. Ábrelo e instálalo. Android te pedirá permitir instalar apps desde el navegador o el gestor de archivos: acéptalo solo para esto.

| Tu teléfono | Descarga |
|---|---|
| **Android 8.0 o superior** | `Mochy-Remote-<versión>.apk` |
| **Desde el PC, por cable** | `adb install -r Mochy-Remote-<versión>.apk` |

> [!TIP]
> Descarga Mochy Remote solo de la página de releases de este repositorio. Un APK sacado de otro sitio podría estar modificado.

> [!NOTE]
> Para actualizar, instala el APK nuevo encima del anterior: se mantiene la vinculación con tu PC.

### Abrir sola al encender el teléfono

Android solo deja que una app se abra sola al arrancar si tiene el permiso "Mostrar sobre otras apps". Actívalo en *Ajustes › Apps › Mochy Remote › Mostrar sobre otras apps*, o por adb:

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

Para añadir más PCs, toca el nombre del PC arriba a la izquierda › **+ Vincular otro PC**. Desde esa misma ventana eliges cuál controlar, armas una jam u olvidas un PC.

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
4. Pregunta `/now` cada segundo mientras la pantalla está visible, y manda las órdenes a `/control`, `/jump`, `/remove`, `/play` y `/queue`.
   La biblioteca llega de `/library.json`, lo mismo que el PC comparte con la app de Android.
5. Si el PC deja de responder, lo vuelve a encontrar por su id en `_mochylink._tcp`.

El código de seguridad y de búsqueda de dispositivos viene de la app oficial, para que el protocolo sea idéntico.

## Hoja de ruta

- ~~**v0.2:** cola, letra sincronizada y biblioteca con búsqueda.~~ ✅
- ~~**v0.3:** varios PCs, cambio automático y jam.~~ ✅
- **v0.4:** buscar en todo YouTube Music desde el remote.
- Integración con stream deck / OBS.

¿Ideas o fallos? Abre un [issue](../../issues).

## Créditos

Mochy Remote existe gracias a **Mochy**, un cliente libre de YouTube Music:

- **[Mochy Music](https://github.com/realidkroo/Mochy-Music)** (Android), de [realidkroo](https://github.com/realidkroo). De aquí vienen, adaptados, el protocolo de vinculación y firma (`LinkAuth`), la búsqueda de dispositivos por mDNS, el formato de `/now`, la paleta oscura, la fuente Inter y el icono.
- **[Mochy Desktop](https://github.com/ryukeicii/Mochy-Desktop)** (Windows), de [ryukeicii](https://github.com/ryukeicii). Es el reproductor que esta app controla.

Mochy Remote es un proyecto independiente de la comunidad. No es oficial de Mochy ni está afiliado a YouTube o Google.

La letra viene de **[LRCLIB](https://lrclib.net)**, la misma base de datos libre que consulta Mochy en el PC.

Fuente [Inter](https://rsms.me/inter/) de Rasmus Andersson, bajo la licencia SIL Open Font License 1.1.

Desarrollado por [Valdo-177](https://github.com/Valdo-177).

## Licencia

Como Mochy, este proyecto es software libre bajo la **[GNU General Public License v3.0](LICENSE)**: puedes usarlo, estudiarlo, modificarlo y compartirlo, siempre que lo que distribuyas siga siendo GPL-3 y con su código disponible.
