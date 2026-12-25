# GestorArchivos / FileManager

> Un gestor de archivos Android limpio y ligero, con papelera, previsualizaciones enriquecidas, archivos recientes e interfaz bilingüe.

[![Release](https://img.shields.io/github/v/release/fraugz/FileManager)](https://github.com/fraugz/FileManager/releases/latest)
[![Android](https://img.shields.io/badge/Android-11%2B-green)](https://github.com/fraugz/FileManager/releases/latest)
[![License](https://img.shields.io/github/license/fraugz/FileManager)](LICENSE)
[![Language](https://img.shields.io/badge/language-Java-orange)](https://github.com/fraugz/FileManager/search?l=java)

---

| Idioma   | Documento |
|----------|-----------|
| English  | [README.md](README.md) |
| Español  | [README.es.md](README.es.md) |

---

## Capturas de pantalla

<p align="center">
  <img src="screenshots/1_storage_dark.jpg" width="160"/>
  <img src="screenshots/2_recents_dark.jpg" width="160"/>
  <img src="screenshots/3_multiselect_light.jpg" width="160"/>
  <img src="screenshots/4_trash_light.jpg" width="160"/>
  <img src="screenshots/6_breadcrumb_light.jpg" width="160"/>
</p>
<p align="center">
  <img src="screenshots/5_settings_dark_es.jpg" width="160"/>
  <img src="screenshots/5_settings_light_en.jpg" width="160"/>
</p>

---

## Funcionalidades

- 📁 Navegación por carpetas con breadcrumb y acceso directo al inicio
- 🕐 Archivos recientes ordenados por fecha de acceso, con separadores de día y soporte de anclaje
- ☑️ Selección múltiple con acciones de copiar, mover, compartir (las carpetas se envían en ZIP), eliminar e información
- 🗜️ Ficheros ZIP: ver lo que contienen, abrir los ficheros de dentro y extraerlos, también al abrirlos desde otra app
- 🗑️ Papelera con restauración y eliminación permanente
- 🖼️ Previsualizaciones enriquecidas: miniaturas de imágenes, fotogramas de vídeo, portadas de audio, iconos de APK
- 🔍 Búsqueda con cancelación, por texto o por expresión regular, con las últimas búsquedas a mano
- 🔌 Unidades USB y tarjetas SD: se exploran desde Almacenamiento o desde la notificación «Explorar» del sistema
- 📤 Destino de compartir: recibe archivos de otras apps y guárdalos en cualquier carpeta
- 🎨 Ajustes de apariencia: tema oscuro/claro, escala de interfaz (4 tamaños), idioma
- 🌐 Soporte bilingüe completo: español e inglés
- 📱 Android 11 mínimo (API 30)

---

## Descarga

**[⬇️ Descargar último APK](https://github.com/fraugz/FileManager/releases/latest)**

> Envío a F-Droid planificado.

---

## Documentación

| Documento | Descripción |
|-----------|-------------|
| [Guía Rápida](QUICK_GUIDE.es.md) | Tareas comunes y consejos para usuarios |
| [Quick Guide (EN)](QUICK_GUIDE.md) | Common tasks and tips (English) |
| [Guía de Desarrollo](DEVELOPMENT.es.md) | Arquitectura, comportamiento, changelog, testing, problemas comunes |
| [Development Guide (EN)](DEVELOPMENT.md) | Same content in English |

---

## Compilar desde el código fuente

### Android Studio (recomendado)

1. Clona el repositorio.
2. Abre el proyecto en Android Studio.
3. Espera a que Gradle sincronice.
4. Ejecuta en un dispositivo o emulador (API 30+).

### Línea de comandos

> **Nota:** El repositorio incluye el wrapper de Gradle, así que no hace falta una instalación local de Gradle. En Windows usa `.\gradlew.bat` en lugar de `./gradlew`.

```bash
./gradlew :app:assembleDebug
```

Salida: `app/build/outputs/apk/debug/app-debug.apk`

**Requisitos:** Android Studio, JDK compatible con AGP, Android SDK 34.

---

## Feedback y comunidad

¿Encontraste un bug o tienes una idea? Hay tres formas de contactar:

- 🐛 **Bug o crash** → [Abre un Issue](https://github.com/fraugz/FileManager/issues) con los pasos para reproducirlo
- 💡 **Ideas o preguntas** → [Únete a las Discussions](https://github.com/fraugz/FileManager/discussions)
- 📬 **Contacto directo** → [satin-speed-friday@duck.com](mailto:satin-speed-friday@duck.com)

Todo el feedback es bienvenido — el proyecto está en desarrollo activo.

---

## Versiones & changelog
**Aviso de instalación para la v1.5.0:** esta versión usa una clave de firma nueva. Android no la instalará sobre una versión anterior; primero hay que desinstalar la app antigua. La desinstalación borra los ajustes y el historial local de la app; copia antes fuera de ella los archivos que quieras conservar.

- **v1.5.0** — Vista en mosaico: un botón junto a la lupa y al de ordenar en Almacenamiento alterna entre la lista y mosaicos con miniaturas grandes; las miniaturas respetan la orientación de la foto (lo que también corrige la vista de lista). La búsqueda es más ágil: los resultados aparecen mientras busca y se ordenan al final. La confirmación de borrado muestra tres opciones apiladas con icono (Cancelar, Mover a la papelera, Eliminar definitivamente) y el icono de la papelera es un cubo rectangular. En la primera pantalla, Atrás avisa de que hay que pulsarlo otra vez para salir. Renombrar, «Guardar como» y el nombre del ZIP usan campos separados para nombre y extensión, y el aviso de cambio de extensión indica si cambia solo la extensión o también el nombre. Nuevo ajuste «Mostrar archivos ocultos» (desactivado por defecto) que muestra archivos y carpetas con punto, también en la búsqueda. De la v1.4.1, que no llegó a publicarse: todos los botones con texto comparten un mismo aspecto según los niveles de énfasis de Material (rellenos para la acción principal, con borde para las secundarias, solo texto en los diálogos sin mayúsculas y borde rojo para lo destructivo) y los botones de icono miden 48 dp; la barra de selección queda en Mover, Copiar, Renombrar, Eliminar; Info muestra el tamaño total de una carpeta con su contenido (o el tamaño conjunto de varios elementos seleccionados); una flecha Atrás junto a Seleccionar todo en Almacenamiento permite navegar con el ratón; el actualizador descarga el APK pero ya no abre el instalador por sí solo, así que se instala desde la notificación de descarga o la carpeta Download.
- **v1.4.0** — Búsqueda: expresiones regulares con el botón `.*` y una guía breve; la búsqueda se lanza con la lupa o la tecla de búsqueda del teclado en lugar de mientras se escribe, y las 10 últimas búsquedas se ofrecen bajo el campo de búsqueda vacío. Los resultados llevan el título "Resultados", y al volver de una carpeta abierta desde ellos se regresa a ellos; al volver a cualquier carpeta se recupera su posición. Enviar funciona con carpetas: la selección se comprime en un único ZIP con nombre, que al volver se conserva o se borra. Los ficheros ZIP se pueden previsualizar, abrir sus ficheros sin extraer y extraer en una carpeta nueva (el ZIP entero o solo la carpeta que se está viendo), también cuando el ZIP llega por "Abrir con…" desde otra app. Las unidades USB y tarjetas SD aparecen arriba en Almacenamiento y desde la notificación "Explorar" del sistema; sus ficheros se pueden abrir y compartir, y borrar ahí es definitivo. Actualizador: el instalador se abre al volver a la app si la descarga terminó con la app cerrada o en segundo plano. Recientes ya no muestra dos veces un fichero al que se llega por dos rutas.
- **v1.3.10** — Los elementos fijados de Recientes quedan siempre arriba, en su propia sección "Fijados", y ya no cuentan para el límite de 50 recientes, así que debajo siguen apareciendo los recientes por muchos elementos que se fijen. Burbuja de desplazamiento rápido: cuando muchos nombres comparten la primera palabra (`La…`, `El…`) ya no muestra la letra de la segunda palabra; la etiqueta empieza siempre por el comienzo del nombre (`LA C`, o `F…E` en series largas).
- **v1.3.9** — Nueva barra de desplazamiento rápido en el borde derecho de Almacenamiento, Recientes y Papelera: una barra fina que se arrastra por las listas largas, con una burbuja que muestra la inicial, la fecha o el tamaño según el orden; cuando muchos ficheros empiezan igual (`IMG_`, `PXL_`, `Screenshot_`, `20261114-`) muestra la fecha escrita en el nombre o la primera parte que cambia. Renombrar ya no sustituye a otro fichero con el mismo nombre. "Guardar como" conserva completos los nombres largos y cancelarlo ya no descarta el pegado pendiente. Los accesos directos de carpeta funcionan con la app ya abierta. Actualizador: el instalador vuelve a abrirse tras la descarga, una comprobación fallida se avisa en lugar de decir "al día" y una versión descartada se vuelve a ofrecer en la comprobación manual. Las copias canceladas no dejan ficheros a medias; eliminar un único elemento se hace en segundo plano.
- **v1.3.8** — Corrección: la actualización automática desde la app ahora funciona correctamente en dispositivos con Android 13+ (flag `RECEIVER_EXPORTED` añadida al receptor de DownloadManager).
- **v1.3.7** — Al guardar un único fichero compartido o al pegar un único fichero del portapapeles, aparece un diálogo "Guardar como" para confirmar o editar el nombre de destino antes de ejecutar la operación. El nombre base queda preseleccionado para teclear uno nuevo de inmediato. Las operaciones con varios ficheros no se ven afectadas.
- **v1.3.6** — La app ya no aparece en "Abrir con…" para tipos de fichero arbitrarios (solo intents de compartir y selector de archivos). Contador de elementos seleccionados encima de la barra de acciones. Botones "Seleccionar todo" y "Seleccionar por día" en Recientes; seleccionar todo alterna (segundo toque deselecciona, icono de verificación cuando todo está seleccionado). Menú contextual de carpeta con opción de añadir acceso directo al escritorio. Diálogo de actualización con tres opciones: Descargar APK, Recordar más tarde, Descartar actualización. La descarga usa DownloadManager para una descarga directa en la app con apertura automática del instalador al completarse.
- **v1.3.5** — Recientes descubre automáticamente archivos de otras apps (WhatsApp, cámara, navegador, Telegram, etc.) con una consulta única a MediaStore, sin rutas hardcodeadas. Gesto de deslizar hacia abajo en Recientes para forzar el escaneo. Volver al tab Recientes tras más de 30 s también lanza un escaneo automático. Corregida la caché de miniaturas (estaba limitada a 20 KB, menos que una miniatura). Corregido el bucle de redescubrimiento que obligaba a pulsar varias veces para abrir un archivo. Corregido el gesto de actualizar en carpetas vacías.
- **v1.3.4** — La app ahora aparece en "Abrir con…" desde otras apps; el fichero se registra en Recientes y el explorador navega a su carpeta. La app ahora aparece como selector de archivos cuando otras apps piden adjuntar o subir un fichero. Recientes ya no hace autodescubrimiento ni escaneo de MediaStore; solo aparecen ficheros abiertos manualmente o anclados. Volver a abrir un fichero desde Recientes mantiene su posición estable sin subirlo al principio.
- **v1.3.3** — La papelera del sistema se detecta mediante consulta a MediaStore (igual que Google Photos), solucionando elementos ausentes en Papelera. El recuento de carpeta incluye papelera del sistema y de la app. En Recientes solo aparecen carpetas ancladas automáticamente. Icono de papelera visible en Almacenamiento y Recientes. Nuevo comprobador de actualizaciones (diálogo una vez al día).
- **v1.3.2** — Corrección crítica: los archivos ahora se mueven correctamente a la papelera en lugar de eliminarse. Selección múltiple corregida. Soporte de selección múltiple en la pantalla de papelera. Miniaturas de media usando el nombre original. Las carpetas visitadas aparecen en Recientes.
- **v1.3.1** — Papelera rediseñada con miniaturas, apertura por tap, barra de acciones por pulsación larga, secciones siempre visibles, confirmación conjunta al vaciar, cuenta atrás de auto-eliminación.
- **v1.3.0** — Recientes rediseñado con selección, Localizar, Fijar, separadores de día, conservar anclados al limpiar, encabezado de Almacenamiento compactado, breadcrumb de ancho completo, envío de carpetas, guardado de texto compartido.
- **v1.2.9** — Nombre de app localizado por idioma, selector Abrir ampliado, acción Info para elemento único (incluye carpetas), Renombrar oculto en multiselección, enlaces a guía rápida y GitHub en Ajustes.
- **v1.2.8** — Nombres de playlist más descriptivos, importar desde hoja de compartir (Guardar aquí), archivos movidos se eliminan de Recientes.
- **v1.2.7** — Ajustes de UX en app por defecto y barra de selección.
- **v1.2.6** — Playlists multiarchivo, seleccionar todo, etiqueta dinámica Mover/Pegar, barra de progreso, cancelación real, confirmación de eliminar definitivamente.
- **v1.2.5** — Acción directa de app por defecto, selector de apps buscable, previsualizaciones enriquecidas (audio/vídeo/APK).
- **v1.2.0–v1.2.4** — Interfaz bilingüe, selector de idioma, correcciones de estabilidad y mejoras incrementales de UX.
- **v1.1.0** — Cambio de branding y paquete.
- **v1.0.0** — Baseline inicial.

---

## Hoja de ruta

- Migración a Storage Access Framework para mejor compatibilidad con Android 11+
- Vista dual: lista y cuadrícula con ordenación persistente
- Previsualizaciones en la propia app (PDF, vídeo, texto)
- Favoritos y colecciones inteligentes (Descargas, Imágenes, Documentos)
- Tests de UI instrumentados para flujos críticos
- Mejora de accesibilidad: descripciones de contenido, contraste, navegación por teclado

---

## Contribuir

- Abre un issue con contexto y pasos de reproducción
- Una rama por función o corrección
- Commits pequeños y enfocados
- Incluye capturas para cambios visuales
- Describe cómo validaste los cambios antes de abrir un PR

Para detalles técnicos e información de desarrollo, consulta **[DEVELOPMENT.es.md](DEVELOPMENT.es.md)**.

---

## Licencia

Distribuido bajo la licencia MIT. Consulta [LICENSE](LICENSE) para más detalles.
