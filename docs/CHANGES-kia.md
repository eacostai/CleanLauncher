# Proyecto Eddy Sorento: rediseño del launcher para la Kia Sorento 2012 (rama `redesign/kia-sorento-ui`)

Base: `main` en `e4170d4` («Build portable, CI y nuevas funciones»).

## Qué cambió

| Commit | Cambio | Archivos |
|---|---|---|
| Quitar Pico y Placa | Se eliminan el interruptor de la configuración, la preferencia, la frase de texto a voz, el clip grabado y la mención en el README. | `GreeterService.java`, `Profile.java`, `SetupActivity.java`, `Speech.java`, `res/raw/v_picoplaca.mp3` (borrado), `README.md` |
| Saludo | La pantalla principal muestra «¡Bienvenido, EDDY!». Usa el nombre del perfil en mayúsculas; por defecto es Eddy. El subtítulo solo dice «Buenos días / Buenas tardes / Buenas noches». | `Profile.java`, `MainActivity.java`, `SetupActivity.java` (ejemplo del campo nombre) |
| Tema grafito | El tema oscuro pasa a fondo grafito `#0B0D10`, paneles `#151A21` y acento azul eléctrico `#1E90FF`, y es el tema por defecto. El tema claro no cambia. El morado del anillo, dial, deslizadores, ecualizador y aviso de volumen pasa a azul. | `Ui.java`, `res/values/styles.xml`, `res/values/colors.xml` (nuevo), `RingView.java`, `DialView.java`, `LevelSlider.java`, `VolumeOverlay.java`, `EqActivity.java`, `RadioActivity.java`, `BtActivity.java`, `BtDevicesActivity.java`, `OilActivity.java` |
| Pantalla principal | Barra superior con la foto propia del carro, el saludo y los indicadores reales (teléfono BT, red, clima, aceite). Reproductor a la izquierda; reloj, radio FM, Bluetooth y volumen a la derecha; dock con etiquetas. La foto incluida del Optra ya no se muestra. | `MainActivity.java`, `AndroidManifest.xml` (`ACCESS_NETWORK_STATE`), `res/drawable/ic_wifi.xml` (nuevo) |
| Volver a la distribución original | A pedido, la pantalla principal vuelve a las tarjetas originales (saludo con foto y clima, reloj y aceite, radio FM, música, dock). Se revierte el commit anterior. | `MainActivity.java`, `AndroidManifest.xml`, `res/drawable/ic_wifi.xml` (borrado) |
| Foto de la Sorento | Kia Sorento recortada y en gris grafito, con versión de faros encendidos para el efecto de luces. Reemplaza las fotos del Optra. | `res/drawable-nodpi/sorento*.png` (nuevas), `optra*.png` (borradas), `Profile.java`, `MainActivity.java` |
| Música, mapa y velocímetro | La tarjeta de Radio FM pasa a ser la de Música: muestra lo que suena en cualquier fuente (Bluetooth, USB o apps como YouTube, YouTube Music o Spotify), con anterior, reproducir y siguiente, y una fila con las apps de música instaladas. Donde estaba la música va un mapa con tu posición y el botón «Navegar con Google Maps». Encima del auto, un velocímetro con la velocidad real del GPS. La radio FM sigue en el dock. | `MainActivity.java`, `MusicApps.java`, `MapView.java`, `SpeedView.java` (nuevos) |
| Mapa de Google y animación Kia | El mapa de la pantalla principal pasa a ser el mapa de Google (el que se inserta en páginas web, sin clave), movible con el dedo; sus enlaces abren Google Maps. El velocímetro dice por qué no hay velocidad (buscando GPS, ubicación apagada, falta permiso) y al tocarlo ofrece arreglarlo. Animación de inicio con el logo de Kia al encender el carro o la pantalla y al abrir el launcher. | `MapView.java`, `SpeedView.java`, `MainActivity.java`, `SplashActivity.java` (nueva), `GreeterService.java`, `AndroidManifest.xml`, `res/drawable-nodpi/kia_logo.png` (nueva) |
| Mapa en marco y SORENTO | El mapa de Google se carga dentro de un marco, como en una página web (cargado directo salía vacío). Debajo del auto aparece «SORENTO» con letras espaciadas. | `MapView.java`, `MainActivity.java`, `Profile.java` |
| Música dentro de su tarjeta | La tarjeta muestra la app que suena (su icono, nombre, carátula de fondo, título, barra de progreso con tiempo) sin salir del inicio, con anterior, reproducir y siguiente. Tocar el icono de una app reanuda su música desde el inicio cuando la app lo permite; si no, la abre (mantener pulsado la abre siempre). Si falta el permiso para ver la música de otras apps, la tarjeta lo dice y lleva a activarlo. | `MainActivity.java`, `NowPlaying.java`, `MusicApps.java`, `LevelBar.java` (nueva) |
| Colores estilo Tesla | Se descarta la distribución estilo Tesla y vuelve la pantalla anterior con todas sus funciones; solo se aplican sus colores: fondo casi negro liso `#0C0D0F`, paneles carbón planos `#1A1C20`, bordes `#2A2D33`, texto `#F0F2F5` / `#8C929C` y un único azul `#3E82F7`. | `Ui.java`, `MainActivity.java`, `SplashActivity.java`, `MapView.java`, `VolumeOverlay.java`, `res/values/colors.xml` |
| Luces de la Sorento | Al encender las luces del carro (cable ILL de la radio NWD: aviso `com.nwd.ACTION_ILL_STATE_CHANGE` y el estado guardado en `mcu_no_source_device_state`) la foto pasa a la versión con faros encendidos, ahora con más brillo en faros y neblineros. Mantener pulsado el auto muestra las luces 5 s para probarlo sin el cable. | `MainActivity.java`, `res/drawable-nodpi/sorento_lights.png` |
| Inicio estilo boceto día/noche | Un panel de vidrio con el logo KIA arriba. Izquierda: hora, fecha, saludo según la hora con el nombre ("BUENAS NOCHES / EDDY ¿A dónde vamos esta noche?") y la música que suena con los iconos de las apps de música, sobre un mapa tenue en vivo (oscuro de noche). Centro: la Sorento con su sombra y S O R E N T O, y un velocímetro ancho en curva (0–140, relleno azul hasta la velocidad, línea roja fija en el límite de 100 km/h; el número se pone rojo al pasarlo). Derecha: clima (ciudad, temperatura, sensación, máx/mín, humedad, viento), luego en filas pequeñas la ruta de hoy (km), el tiempo en movimiento (min, o h al pasar de 60) y los km que faltan para el mantenimiento (toca para abrirlo), botón de tema y controles anterior/pausa/siguiente con progreso. | `MainActivity.java`, `GaugeView.java` (nueva, reemplaza `SpeedView.java`), `MapView.java`, `LevelBar.java`, `Odometer.java` |
| Barra con iconos | La barra inferior vuelve a sus iconos (sin palabras), con el color del tema: mapa, Bluetooth, radio, música, apps (anillo azul), video (YouTube), ecualizador, apagar pantalla y ajustes. | `MainActivity.java` |
| Luces automáticas y al tocar | Los faros se encienden solos con las luces del carro o desde las 6 p. m. hasta las 6 a. m.; tocar la Sorento los enciende o apaga a mano hasta que cambie la regla automática. Mantener pulsado abre el perfil. | `MainActivity.java`, `Ui.java` |
| Tema automático a las 6 p. m. | El tema automático pasa a noche desde las 18:00 (o con las luces del carro) y ahora es el predeterminado. El botón del inicio cambia entre AUTO, DÍA y NOCHE. | `Ui.java`, `MainActivity.java` |
| Sorento en alta calidad, verde oliva | Fotos del auto rehechas a 1600 px desde la imagen de mayor resolución: más nitidez y contraste, borde limpio; faros encendidos con brillo más natural. La carrocería está pintada en gris oliva `#6f7262` conservando reflejos y sombras (el capó sigue negro como en la foto original). Se quitó la brújula. | `res/drawable-nodpi/sorento.png`, `res/drawable-nodpi/sorento_lights.png` |
| Icono de la app | Icono nuevo: la Sorento con faros encendidos sobre un velocímetro azul, en fondo grafito (`res/mipmap-*/ic_launcher.png`). | `AndroidManifest.xml`, `res/mipmap-*` |
| Lunas polarizadas | Parabrisas y ventanas de la Sorento oscurecidos como polarizado (casi no se ve el interior, se conservan reflejos suaves), con faros apagados y encendidos. El espejo queda igual. | `res/drawable-nodpi/sorento.png`, `res/drawable-nodpi/sorento_lights.png` |
| WiFi en lugar de Radio | El botón de radio de la barra pasa a WiFi y abre directo la configuración de WiFi (o la de redes inalámbricas si la radio no la tiene). La pantalla de radio sigue en el sistema, solo sale de la barra. | `MainActivity.java`, `res/drawable/ic_wifi.xml` (nuevo) |
| Pantalla gloss estilo Tesla (Proyecto Eddy Sorento) | Nueva pantalla principal según el boceto aprobado: fondo degradado limpio; barra superior delgada con hora y fecha, logo KIA al centro, WiFi, Bluetooth y la píldora AUTO · NOCHE/DÍA. Tarjeta gloss a la izquierda con el saludo, el nombre y el clima (máx/mín, humedad, viento). Tarjeta HOY pequeña a la derecha, ajustada al texto, con ruta de hoy, tiempo en movimiento y mantenimiento alineados a la derecha y líneas azules que se desvanecen. Debajo, el mapa en vivo como fondo tenue, sin marco ni gloss, con bordes que se funden y el texto «Tu ubicación»; al tocarlo abre Google Maps. La Sorento más grande y centrada, separada de las tarjetas, con reflejo en el piso. Reproductor gloss abajo a la izquierda (portada, título, artista, barra de avance, botón azul de reproducir y apps de música), el velocímetro con LÍMITE 100 y la barra de iconos en gloss. Todas las funciones y accesos siguen igual. | `MainActivity.java`, `MapView.java` |
| Recorrido de hoy | El odómetro GPS guarda también los km del día, el tiempo en movimiento y la velocidad máxima; se reinicia a medianoche. | `Odometer.java` |
| Voz al abrir | El saludo por voz suena también al abrir el launcher (5 s después; máximo uno por minuto). Usa texto a voz para decir el nombre y, si la radio no tiene voz en español, los clips grabados. | `GreeterService.java`, `MainActivity.java` |
| SOAT y revisión técnica (v7) | Nueva pantalla «Documentos del vehículo» con placa, SOAT (aseguradora, n.º de póliza, vencimiento) y revisión técnica (centro CITV, n.º de certificado, vencimiento), todo editable. Cada uno muestra los días que faltan y su estado (vigente, por vencer, urgente, vencido); «Renové hoy» pone el vencimiento a un año. Avisos con 7, 15, 30 (por defecto) o 60 días de anticipación: píldora naranja o roja en la barra superior, fila nueva en la tarjeta HOY y frase en el saludo por voz (una vez al día). | `Docs.java`, `DocsActivity.java` (nuevos), `MainActivity.java`, `GreeterService.java`, `Speech.java`, `AndroidManifest.xml`, `res/drawable/ic_shield.xml`, `ic_inspection.xml`, `ic_edit.xml`, `ic_bell.xml`, `ic_warning.xml` |
| WiFi automático (v7) | Servicio que recuerda la última red conectada y, al dar contacto, al encender la pantalla o si se corta, enciende el WiFi y se reconecta a esa red apenas aparece en el escaneo (cada 10 s los primeros 4 minutos, luego cada minuto). Los iconos de WiFi abren una pantalla propia con el estado, la «red de siempre», los interruptores «Conectar automáticamente» y «Encender el WiFi solo», «Conectar ahora» y «Elegir otra red» (ajustes del sistema). | `WifiKeeper.java`, `WifiActivity.java` (nuevos), `MainActivity.java`, `GreeterService.java`, `AndroidManifest.xml` (`ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `ACCESS_NETWORK_STATE`), `res/drawable/ic_wifi_off.xml` |
| Clima con vida (v7) | El clima de la tarjeta del saludo va sobre un cielo animado que sigue el tiempo real: sol con rayos que giran, luna y estrellas que titilan, nubes que se mueven, lluvia, neblina, nieve y relámpagos; el color del cielo cambia de día, al amanecer/atardecer y de noche. Chips con máx/mín, humedad y viento; filas de sensación térmica, probabilidad de lluvia e índice UV (con color), y un consejo para manejar. Se actualiza cada 15 minutos. | `WeatherSkyView.java` (nuevo), `Weather.java`, `MainActivity.java` |
| Acentos naranja (v7) | El azul de acento pasa a naranja `#FF7A1A` (como el interior de la Sorento) en todo el launcher: velocímetro, reproductor, tarjeta HOY, anillo de apps, interruptores, pantallas de aceite, ecualizador, radio, Bluetooth y animación de inicio. | `Ui.java`, `GaugeView.java`, `MainActivity.java`, `OilActivity.java`, `SetupActivity.java`, `SplashActivity.java`, `VolumeOverlay.java` |
| Pantalla de vidrio con mapa de Perú sin conexión (v8) | Nueva pantalla principal según el boceto aprobado, sin fondo de ciudad: paneles de vidrio sobre un fondo liso con brillos suaves. Izquierda: velocímetro deportivo redondo (0–220, aro metálico, fondo de fibra de carbono, anillo de luces amarillo → naranja → rojo, zona roja desde 180, triángulo en 100, aguja con brillo, número grande en cursiva, píldora LÍMITE 100 que se pone roja al pasarlo) y la Sorento vista desde arriba con techo sólido y capó de fibra de carbono (faros encendidos de noche o al tocarla). Centro: mapa de Perú sin conexión estilo Tesla, inclinado en 3D y girando con el sentido de marcha, con las 25 regiones, las carreteras principales y los pueblos y ciudades incluidos en la app; sigue el GPS en vivo, dibuja el recorrido del día, dice el lugar más cercano, se mueve con el dedo, acerca/aleja, «Ver todo Perú», «Seguir mi posición» y botón «Navegar con Google Maps». Derecha: clima compacto con cielo animado y la tarjeta MANTENIMIENTO solo con SOAT, Revisión técnica, Mantenimiento, Km recorridos hoy y Horas recorridas hoy. Abajo: barra de música y barra de iconos. | `MainActivity.java`, `SportGaugeView.java`, `PeruMapView.java` (nuevas), `res/raw/peru_map.txt`, `res/drawable-nodpi/sorento_top*.png`, `res/drawable/ic_clock.xml`, `ic_gps.xml`, `ic_remove.xml`, `ic_road.xml`, `ic_wrench.xml`, `AndroidManifest.xml` (versión 8.0) |
| Gloss, placa y Organic Maps (v9) | Según el boceto aprobado: Sorento vista desde arriba más grande, con techo del color de la carrocería y protector oscuro brillante sobre el capó; logo KIA arriba al centro; saludo con el nombre en negrita; clima y MANTENIMIENTO más compactos (solo SOAT, Revisión técnica y Mantenimiento, con su fecha de vencimiento o «Cambio de aceite») y el mapa más ancho; tarjeta «Mi vehículo» con la placa dibujada como placa peruana (bandera, PERU, sticker, pernos), C4O-211 por defecto y editable en Documentos; barra de botones del mismo tamaño que la de música; vidrio con brillo gloss; mapa sin conexión con colores estilo Waze; botón «Navegar» que abre Organic Maps (o Waze si no está, o Google Maps). | `MainActivity.java`, `PeruMapView.java`, `PlateView.java` (nueva), `Docs.java`, `DocsActivity.java`, `res/values/ids.xml`, `res/drawable-nodpi/sorento_top*.png`, `AndroidManifest.xml` (versión 9.0) |
| Foto al centro (v10) | Nueva pantalla principal según el boceto aprobado: la Sorento gris al centro con la placa peruana C4O-211 montada en el parachoques delantero y reflejo suave en el piso; logo KIA arriba; a la izquierda saludo «Eddy Maicol» y clima dinámico (cielo animado, sensación térmica, lluvia, índice UV o viento, próximas horas y consejo) sobre la tarjeta de música; a la derecha la tarjeta HOY sin marco gloss (km de hoy, tiempo en movimiento, días del SOAT, revisión técnica y km para el mantenimiento) y debajo el mini mapa sin conexión sin marco, con «Tu ubicación» (al tocarlo abre Organic Maps); velocímetro en línea larga hasta el borde derecho con LÍMITE 100; barra de accesos de borde a borde. La pantalla se diseña a 1280 de ancho y se escala a la resolución de la radio. | `MainActivity.java`, `CurveSpeedView.java`, `MirrorView.java`, `ScaledFrame.java` (nuevas), `PeruMapView.java`, `Weather.java`, `res/drawable-nodpi/sorento_front*.png` (nuevas), `AndroidManifest.xml` (versión 10.0) |

Sin cambios: `RadioClient`, `BtClient`, `SoundClient`, `NowPlaying`, `MediaListener`, `MusicBean`, `BTDevice`,
`ScreenOffActivity`, `Odometer`, `Weather`, `EqAuto`, `build.sh`, el flujo de CI y `backup/`.

Se conserva todo lo que añadió `e4170d4` en la pantalla principal: la configuración inicial, los accesos
para radios que no son NWD (radio, Bluetooth, ecualizador y ajustes de la propia radio), el cambio
automático de tema con las luces y la recarga al cambiar el nombre o la foto.

## Mapa y velocímetro

- El velocímetro usa el GPS (una lectura por segundo). Muestra 0 por debajo de 2 km/h para no marcar el
  temblor del GPS estacionado. Sin lectura en 5 segundos indica el motivo: «buscando GPS» (bajo techo
  es normal), «activa la ubicación», «toca para permitir» o «sin GPS» si el equipo no tiene receptor.
- Google Maps como app no se puede meter dentro de otra app, así que la tarjeta muestra el mapa de Google
  para páginas web, centrado en tu posición. Se recarga al avanzar unos 250 m (como mucho cada 20 s) y
  necesita internet. El botón «Navegar con Google Maps» abre la app para la navegación guiada.

## Animación de inicio

Logo de Kia con una línea de luz azul, brillo que lo recorre y el saludo; dura unos 3 segundos y se
salta tocando la pantalla. Aparece al dar contacto, al encenderse la pantalla y al abrir el launcher,
una vez cada 30 segundos como máximo. En Android 10 o más nuevo (por ejemplo, una tablet de prueba)
el sistema solo deja mostrarla al encender la pantalla si el launcher tiene el permiso de superposición.

## Saludo por voz

Suena al dar contacto y al abrir el launcher. Usa el motor de texto a voz de la radio para decir
«¡Buenas tardes, Eddy! Bienvenido.» junto con el clima y los avisos. Si la radio no tiene voz en español,
usa los clips grabados del dueño original, que no dicen tu nombre.

La foto de la Sorento queda incluida en las dos variantes (`sh build.sh` y `VARIANT=share sh build.sh`).

## Pruebas hechas (sin hardware)

- Compila sin errores con los mismos pasos que `build.sh` (aapt2 → javac `--release 8` → dex → zipalign →
  apksigner, minSdk 25, targetSdk 28). Diferencias del entorno: android.jar de API 23 en lugar de 33, y
  retrolambda + `dx` en lugar de `d8`.
- Sin referencias a «pico», «placa» ni «Jhon» en código, recursos ni README.
- El texto «¡Bienvenido, » y la conversión a mayúsculas están en el `classes.dex` generado.

No se probó en una radio ni en un emulador: el aspecto final y las funciones con hardware están sin verificar.

## Cómo probarlo en la radio

1. Compila en tu PC con `sh build.sh` o `VARIANT=share sh build.sh` (sin `install`).
2. Guarda antes una copia del APK que tienes instalado.
3. Instálalo solo cuando lo decidas, y revisa:
   - Pantalla principal: saludo, hora, indicadores, que nada quede cortado en tu resolución.
   - Radio FM: frecuencia visible, anterior/siguiente desde la tarjeta, pantalla de radio.
   - Música: Bluetooth, USB y apps (Spotify, YouTube Music); play/pausa y saltar.
   - Bluetooth: nombre del teléfono en la barra y en la tarjeta; marcador y dispositivos.
   - Volumen: aviso flotante al girar la perilla o con el volante; número en la tarjeta.
   - Pantalla apagada: se apaga, los botones del volante siguen funcionando, se despierta con reversa o al tocar.
   - Al dar contacto: vuelve la última fuente de audio y suena el saludo, sin Pico y Placa.
   - Configuración (Apps → Configurar): ya no aparece el interruptor de Pico y Placa.
   - Dock: navegación, apps, ecualizador y ajustes abren su pantalla.

## Reversión

- Código: `main` no se tocó. Basta con no fusionar la rama o revertir el commit concreto.
- Radio: reinstala el APK guardado, o elige el launcher de fábrica como aplicación de inicio en Ajustes.

## Firma del APK (v7)

La v7 está firmada con una clave nueva (la anterior se perdió con el entorno donde se compiló).
La primera vez hay que **desinstalar la versión anterior** antes de instalar la v7; después se pueden
instalar las siguientes versiones encima. La clave queda guardada junto al APK para las próximas versiones.


## Mapa sin conexión (v8)

Los datos del mapa vienen de Natural Earth (dominio público) y de los límites departamentales del INEI: regiones, carreteras principales y unas 90 ciudades y pueblos. No incluye calles de ciudad; para navegar calle por calle sigue el botón «Navegar con Google Maps» (necesita internet).

## Navegación sin internet (v9)

El botón «Navegar» abre Organic Maps (gratis, sin anuncios, Android 5 o más). Instálala y, con WiFi, descarga una vez el mapa de Perú dentro de la app; desde ahí navega calle por calle con voz sin internet. Si no está instalada abre Waze (que necesita internet).
