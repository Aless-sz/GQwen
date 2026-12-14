# Firma y descarga directa de Cuaderno Online

La 0.2.2 se compila y prueba sin claves. La opción de firma en CI está
desactivada por defecto y limitada a app-cuaderno-online-v022. El firmador
offline original de tools/offline/Sign.java sigue disponible.

**No generar otra clave:** la actualización Android y OAuth necesitan el
certificado original. Primero localizar el PKCS12 existente y verificar su
identidad frente a la APK instalada; no enviar la clave o contraseña por chat,
ni incluirlas en commits, logs, artefactos o archivos públicos.

Configuración opcional de un solo uso, solo por el propietario autorizado:

1. Crear el entorno de GitHub Actions cuaderno-signing, restringir despliegues a
   app-cuaderno-online-v022 y habilitar revisión manual si está disponible.
2. En ese entorno, registrar los secretos CUADERNO_KEYSTORE_B64 (PKCS12 original
   codificado base64) y CUADERNO_KEY_PASSWORD. El alias original es android.
   No crear secretos de repositorio de acceso general. Mantener copia segura
   de la clave fuera de GitHub.
3. Registrar la variable de entorno CUADERNO_CERT_SHA1 con el SHA-1 de la APK
   instalada, comprobado en Conexión / Revisar configuración de Google. No
   asumir la huella de una APK anterior sin comprobar.
4. Solo tras revisar la configuración, activar la variable de repositorio
   CUADERNO_ENABLE_SIGNED_DRAFT=true. Una nueva ejecución exitosa de CI en
   esta rama podrá preparar la APK firmada.
5. El flujo verifica identidad, firma v2/v3, alineación, paquete y ABI;
   genera SHA256SUMS.txt y crea un release **borrador** con Cuaderno-Online.apk
   como archivo descargable directamente por usuarios con acceso al borrador.
   Nunca publica el release ni reemplaza uno existente. No usa Colab.

La firma en CI requiere confiar en el runner y controlar la rama y el entorno.
Si no se autoriza trasladar la clave al entorno protegido, utilizar el firmador
offline; no cambiar la clave ni desinstalar Cuaderno. La configuración de
secretos y la prueba de firma real están pendientes. No afirmar que existe una
APK firmada o que se comprobó la instalación hasta disponer de evidencia.
