# Firma de las versiones publicadas

Android solo permite actualizar una app si la nueva versión lleva la misma firma. Si se pierde la clave o su contraseña, no se podrá actualizar la app ya instalada.

- **Clave:** `gesturezap-firma.p12` (PKCS12, alias `gesturezap`). Nunca se sube al repositorio.
- **Custodia:** en el gestor de contraseñas del responsable del proyecto, junto con la contraseña y la huella SHA-256 del certificado.
- **Recuperación:** descarga el archivo del gestor. Si se guardó como texto, decodifícalo de Base64 a `gesturezap-firma.p12`.
- **Firmar:** `apksigner sign --ks gesturezap-firma.p12 --ks-key-alias gesturezap --out GestureZap.apk app-release.apk`
- **Comprobar:** `apksigner verify --print-certs GestureZap.apk` debe mostrar la misma huella que la versión anterior.

Pasar de una versión de pruebas (rc) a una con la firma definitiva obliga a desinstalar primero la de pruebas.