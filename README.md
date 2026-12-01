# GestureZap

Buscador para Android. Dibuja letras con el dedo para encontrar aplicaciones y contactos. Todo el reconocimiento y la búsqueda se ejecutan en el dispositivo.

## Cómo usarlo

1. Dibuja una letra de imprenta mayúscula sobre la lista. Si lleva varios trazos, dibújalos seguidos. Desliza desde la marca naranja del borde derecho para desplazar la lista. En el centro puedes dibujar una I con un solo trazo vertical.
2. Añade letras para acotar la búsqueda. Un deslizamiento horizontal largo hacia la derecha inserta un espacio y hacia la izquierda borra el último carácter. La barra inferior permite editar con el teclado o limpiar la búsqueda.
3. Pulsa un resultado para abrir la aplicación o la ficha de contacto. Activa los contactos desde la pantalla principal si quieres incluir tu agenda.

El reconocedor admite A–Z. La búsqueda ignora tildes y admite coincidencias en cualquier parte del nombre. Dentro de cada grupo de coincidencias, los resultados que más abres desde GestureZap aparecen primero. Los contadores se guardan localmente. Android 6.0 o posterior.

## Compilación

Con JDK 17, Gradle 8.9 y Android SDK 35 (Build Tools 34.0.0):

```sh
gradle :app:assembleDebug :app:lintDebug
```

En GitHub, [Actions](https://github.com/l3utterfish-lab/gesturezap/actions) compila y adjunta la APK de prueba a cada ejecución correcta.

## Publicación en Zapstore

1. Genera una APK de lanzamiento con Android Studio (**Build → Generate Signed Bundle / APK → APK**) y firma con el keystore que conservarás para las actualizaciones.
2. Adjunta esa APK como asset de una GitHub Release con el tag `v0.1.0`.
3. Ejecuta `zsp` (versión 2 o posterior), usa la GitHub Release y verifica la identidad de publicación con tu pubkey y el certificado de la APK siguiendo el asistente. Guarda el `zapstore.yaml` resultante en el repositorio.

[Guía de publicación de Zapstore](https://zapstore.dev/help/publish)
