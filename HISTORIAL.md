# Cuaderno · Historial y continuidad

[Volver al inicio](README.md) · [Cambios de la rama](https://github.com/Aless-sz/GQwen/commits/app-cuaderno) · [Flujo de pruebas](.github/workflows/cuaderno-android.yml)

## Retomar desde el celular

> Continúa las dos apps de Aless-sz/GQwen. Lee README.md e HISTORIAL.md en app-gqwen y app-cuaderno. Compara los últimos commits y Actions con el último hito confirmado, retoma el primer pendiente y añade resultados y capturas al historial de cada rama. Conserva main y los respaldos. Sin gastos, contraseñas ni cambios en el candidato del laboratorio.

## 13 de diciembre de 2026 · Teclado y Android 16

**Edición, ejecución y reinicio aprobados** · [Revisión de pruebas b351caef](https://github.com/Aless-sz/GQwen/commit/b351caefd2b97fb1efeba5785346d351a33c88d1) · [Actions 49084333918](https://github.com/Aless-sz/GQwen/actions/runs/49084333918) · [Prueba de teclado](.github/android16/c/keyboard.py)

En un emulador Android 16 x86_64 se creó una celda desde la barra, se escribió 12345 con el teclado visible y se guardó. CPython evaluó esa expresión. Tras un cierre forzado aparecieron tanto la entrada como la salida. Probar a continuación los borradores dañados, detener una ejecución y exportar una copia de prueba en el teléfono real.

En el APK original se comprobó también la arquitectura con readelf. Las 72 bibliotecas nativas son ARM64 y todos sus segmentos de carga tienen una alineación de al menos 16 KiB. Esta revisión de pruebas no cambió el código de la app ni reemplazó el APK firmado. Se puede volver al código probado desde la entrada 0.1.0.

- [08-edicion.png](docs/capturas/49084333918/08-edicion.png)
- [09-ejecucion.png](docs/capturas/49084333918/09-ejecucion.png)

## 13 de diciembre de 2026 · Versión 0.1.0 de prueba

Se conserva esta versión para comparar futuras pruebas. El código evaluado es [c84a2a2c](https://github.com/Aless-sz/GQwen/tree/c84a2a2c0ce508ddcc508eafc21b8123ff35d7ae/Android/Cuaderno). Ver [Actions 49082889692](https://github.com/Aless-sz/GQwen/actions/runs/49082889692). Las revisiones exclusivamente de documentación no recompilan la app.

| Dato | Valor |
| --- | --- |
| APK de prueba | `Cuaderno-0.1.0-arm64-v8a.apk` |
| SHA-256 de este APK | `4c4611b048469371fb0a022592bc1dfa03f845c9adb5451fa196492f52a5c896` |
| Prueba visual | Android 14 x86_64, 1080 × 2388, 420 dpi, modo oscuro |
| Equipo pendiente | REDMAGIC 11 Pro ARM64 |

### Qué hay en el APK

- App Android independiente en `Android/Cuaderno`, identificador `com.alesssz.cuaderno`, Android 12 o posterior, destino API 36. Interfaz nativa en Java, puente C y CPython 3.14.11 integrado. No se usa una WebView para el editor.
- Celdas de Python y texto, vista previa con color, edición a pantalla completa con teclas de apoyo, copiar, duplicar, mover, borrar con confirmación, índice, plegado y limpieza de salidas, ejecución individual o de todo el cuaderno y reinicio.
- Proceso aislado de Python. No se ejecuta nada al importar. No hay permisos declarados. Las variables se comparten durante la sesión y se pierden al reiniciar Python. Solo ejecutar código revisado y de confianza. Tiempo local por celda de 40 s. Captura de salida limitada a 30 000 caracteres.
- Importación de .ipynb v4 mediante Archivos, hasta 8 MiB, 500 celdas y 60 000 caracteres por celda. Se mantiene un borrador privado y se exporta una copia, con opción de excluir las salidas. El proveedor de documentos puede ser Drive si está disponible en Android. El editor presenta texto y conserva los datos enriquecidos compatibles en el archivo.
- Paneles animados independientes para Ajustes de Cuaderno y Google Colab. Tema Sistema, Claro, Oscuro o AMOLED, tamaño, ajuste de línea, resaltado, animación y exportación. La ventana de Colab ofrece exportar, abrir el servicio en el navegador y consultar ayuda.

### Qué pasó de verdad

- Se comprobaron los SHA-256 de la distribución Python de cada arquitectura. El APK ARM64 pasó firma, alineación del paquete, permisos y SHA-256.
- Android 14 x86_64 ejecutó dos celdas reales de Python. La primera sumó 8, 13, 21 y 34 para obtener 76. La segunda usó esa variable y devolvió 19.0. Se navegaron el menú, las dos ventanas de configuración y las opciones de celda. Tras cerrar el proceso y reabrir se conservó la salida. La prueba no implica persistencia del intérprete.
- Se revisó el editor público de Colab como referencia. Esta aplicación es independiente de Google. El cálculo local no incluye sesiones de Colab, GPU, PyTorch, instalación de paquetes, colaboración en vivo ni una montura directa de Drive. No se inició una máquina remota ni se ejecutaron los cuadernos del laboratorio.

### Próximos pasos, por prioridad

1. Reforzar la recuperación del borrador ante interrupciones y datos dañados, y comprobar edición, parada y reinicio en Android 16. Usar únicamente datos sintéticos.
2. Probar en REDMAGIC 11 Pro la instalación ARM64, teclado, rotación y ejecución en modo avión. Verificar ida y vuelta de una copia .ipynb por Archivos y Drive. Comparar metadatos, código y salidas con un archivo de control. Probar exportar sin salidas, cancelar y recuperar tras reinicio.
3. Medir memoria, tiempo de inicio y fluidez con documentos pequeños y grandes. Probar sintaxis incorrecta, límite de tiempo y ejecución detenida. Revisar los límites antes de abrir copias de cuadernos extensos.
4. Estudiar la integración oficial de [Colab](https://developers.google.com/colab/api/reference/mcp) con autenticación delegada y consentimiento. Mantener la opción local. No solicitar credenciales, iniciar cómputo remoto, montar Drive ni incurrir en gastos de forma implícita.
5. Definir una firma de actualización bajo control del propietario. Revisar accesibilidad y paridad visual de ventanas, menús y edición con capturas físicas antes de marcar una versión estable.

## Cronología verificable

| Commit | Resultado y decisión | Prueba |
| --- | --- | --- |
| [2e3f45ad](https://github.com/Aless-sz/GQwen/commit/2e3f45ad049fb1e61e49ffc7553e882b1c717f5a) | Se fijaron las distribuciones de CPython 3.14.11 para ARM64 y x86_64, con sus SHA-256 y el puente nativo. Se comprobó la preparación de ambas arquitecturas. | [49082307559](https://github.com/Aless-sz/GQwen/actions/runs/49082307559) |
| [c84a2a2c](https://github.com/Aless-sz/GQwen/commit/c84a2a2c0ce508ddcc508eafc21b8123ff35d7ae) | Se integraron editor por celdas, ejecución en un proceso aislado, guardado local, ajustes nativos y ventana de Colab. Pasaron el empaquetado ARM64 y la ejecución de dos celdas en emulador. | [49082889692](https://github.com/Aless-sz/GQwen/actions/runs/49082889692) |

## Evidencia visual

Los PNG proceden de la pantalla del emulador. Las [huellas SHA-256](docs/capturas/SHA256SUMS.txt) permiten comprobar cada original incluso cuando caduquen los archivos de Actions.

- [Editor](docs/capturas/49082889692/01-editor.png)
- [Primera celda](docs/capturas/49082889692/02-primera-celda.png)
- [Python local](docs/capturas/49082889692/03-python.png)
- [Menú](docs/capturas/49082889692/04-menu.png)
- [Colab web](docs/capturas/49082889692/05-colab.png)
- [Ajustes de Cuaderno](docs/capturas/49082889692/06-ajustes.png)
- [Menú de celda](docs/capturas/49082889692/07-opciones.png)

## Recuperación y próximos registros

1. Leer primero este archivo y consultar los commits posteriores al código probado. Contrastar cada resultado con el SHA exacto y sus trabajos en Actions. Una ejecución fallida se investiga antes de repetirla. Revisar la memoria técnica y bitácora del laboratorio antes de cambiar el motor.
2. Para comparar o recuperar el código, abrir el enlace al commit probado en una copia independiente. No retroceder la rama a la fuerza. Los APK de Actions se retienen 14 días y se firman con una clave temporal en cada compilación. La huella publicada identifica únicamente este binario. Una compilación nueva puede requerir desinstalar la anterior. Conservar los datos importantes antes de hacerlo.
3. En cada hito añadir al principio una entrada fechada con rama, cambio, motivo, SHA de código, ejecución, dispositivo o emulador, resultados, capturas, incidencias, forma de volver y primer pendiente. Actualizar el resumen del README, conservar esta cronología y omitir claves, archivos privados y conversaciones personales.

## Las dos ramas de trabajo

| Rama | Dónde continuar |
| --- | --- |
| [app-gqwen](https://github.com/Aless-sz/GQwen/tree/app-gqwen) | Chat, modelos y herramientas locales · [Historial](https://github.com/Aless-sz/GQwen/blob/app-gqwen/HISTORIAL.md) |
| [app-cuaderno](https://github.com/Aless-sz/GQwen/tree/app-cuaderno) | Cuadernos .ipynb y Python en Android · [Historial](https://github.com/Aless-sz/GQwen/blob/app-cuaderno/HISTORIAL.md) |

`main` conserva la referencia de Google AI Edge Gallery. `gqwen-android` documenta el primer ensayo sobre Gallery. `gqwen-dev` y `cuaderno-android` son puntos anteriores en la historia de las ramas activas. Hay seis nombres y dos aplicaciones en desarrollo. Se conservaron todas las referencias.
