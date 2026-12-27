# GestureZap

Buscador para Android. Dibuja letras con el dedo para encontrar aplicaciones y contactos. Todo el reconocimiento y la búsqueda se ejecutan en el dispositivo.

Creada por [l3utterfish](https://njump.me/npub1hzx74znq4g9t28w8tn0tp9spg0am3dls2gyec8n5dlcqv4lyl7rsjtyna7).

## Descargar

**[Descarga la última versión](https://github.com/l3utterfish-lab/gesturezap/releases/latest)**: abre el archivo `.apk` en tu móvil y acepta instalar aplicaciones de este origen. Android 6.0 o posterior.

También está en [Zapstore](https://zapstore.dev/apps/io.github.l3utterfishlab.gesturezap), la tienda de aplicaciones de Nostr.

## Cómo usarlo

1. Dibuja una letra de imprenta mayúscula sobre la lista. Si lleva varios trazos, dibújalos seguidos. Desliza desde la marca naranja del borde derecho para desplazar la lista. En el centro puedes dibujar una I con un solo trazo vertical.
2. Añade letras para acotar la búsqueda. Un deslizamiento horizontal largo hacia la derecha inserta un espacio y hacia la izquierda borra el último carácter. La barra inferior permite editar con el teclado o limpiar la búsqueda.
3. Pulsa un resultado para abrir la aplicación o la ficha de contacto. Activa los contactos desde la pantalla principal si quieres incluir tu agenda.

El reconocedor admite A–Z y Ñ. La app está en español, inglés, portugués, francés, italiano y alemán. Dibuja las letras sin tilde: la búsqueda ignora tildes, diéresis, cedillas y apóstrofos, encuentra la ß con SS y admite coincidencias en cualquier parte del nombre. Dentro de cada grupo de coincidencias, los resultados que más abres desde GestureZap aparecen primero. Los contadores se guardan localmente. Android 6.0 o posterior.

## Compilación

Con JDK 17, Gradle 8.14 y Android SDK 36 (Build Tools 35.0.0):

```sh
gradle :app:testPublicaDebugUnitTest :app:assemblePublicaRelease :app:lintPublicaDebug
```

En GitHub, [Actions](https://github.com/l3utterfish-lab/gesturezap/actions) compila y adjunta la APK de prueba a cada ejecución correcta.

El modelo de escritura se entrena con `tools/training`. Los datos utilizados se acreditan en [NOTICE.md](NOTICE.md).

## Ramas

- `main`: el código de la app.
- `gh-pages`: la [página de apoyo](https://l3utterfish-lab.github.io/gesturezap/) y la [política de privacidad](https://l3utterfish-lab.github.io/gesturezap/privacidad.html) publicadas. Son copias de `docs/index.html` y `docs/privacidad.html`: al cambiar una, hay que actualizar la otra.

## Publicación

1. Compila la versión `publicaRelease` y fírmala con la clave definitiva, como explica [FIRMA.md](FIRMA.md).
2. Adjunta la APK firmada a una GitHub Release cuyo tag sea la versión, por ejemplo `v1.1.0`.
3. Publica en Zapstore con `zsp` y la ficha de `zapstore.yaml`. [Guía de Zapstore](https://zapstore.dev/help/publish).

### Google Play

La versión `play` es la misma app sin la taza de café, porque Google Play no permite enlazar a otros medios de pago, y sin el modo de diagnóstico. Sube `versionCode` en cada entrega.

1. Guarda la clave en Base64 y su contraseña en los secretos `GESTUREZAP_KEY_BASE64` y `GESTUREZAP_KEY_PASSWORD` del repositorio.
2. En Actions, ejecuta «Google Play» y descarga `GestureZap-Google-Play`.
3. Sube el archivo `.aab` a Play Console.
