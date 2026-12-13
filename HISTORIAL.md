# GQwen Local · Bitácora y continuidad

[Inicio](README.md) · [Cambios](https://github.com/Aless-sz/GQwen/commits/app-gqwen) · [Respaldo intacto 0.1.0](https://github.com/Aless-sz/GQwen/tree/respaldo/gqwen-0.1.0)

## 13 de diciembre de 2026 · 0.2.0

El prototipo 0.1 rechazaba cualquier modelo cuya huella no fuera una de las dos referencias. El nuevo índice de contenido separa importación de GGUF externo, verificación contra la huella publicada por Hugging Face y comprobación estricta de referencias. La clase histórica ModelFiles permanece para pruebas de regresión. La ruta en uso es Workspace → Library → Gguf → InferenceService. El identificador estable nuevo evita reemplazar una instalación con firma temporal. No migra el almacén cifrado anterior.

| Ejecución | Evidencia |
| --- | --- |
| [49174607961](https://github.com/Aless-sz/GQwen/actions/runs/49174607961) | Prueba real en Linux x86_64 del lector y motor llama.cpp con Qwen2.5 0.5B Instruct Q4_K_M sin LoRA. Resultado Paris, 1 token y 589680 KiB de RSS máximo. No es Android. |
| [49175170946](https://github.com/Aless-sz/GQwen/actions/runs/49175170946) | Fallo de compilación por importación faltante de JSONArray. Corregido antes de producir la APK. |
| [49175233079](https://github.com/Aless-sz/GQwen/actions/runs/49175233079) | La prueba de historial pulsaba el control homónimo detrás de la pantalla visible. Se oculta la capa cubierta al abrir una pantalla completa y se comprueba la vista superior. |
| [49175984049](https://github.com/Aless-sz/GQwen/actions/runs/49175984049) | Prueba de teclado y restauración cifrada en Android 16. |
| [49175984120](https://github.com/Aless-sz/GQwen/actions/runs/49175984120) | 32 controles de núcleo, metadatos reales, casos dañados, ARM64 y alineación. En API 36 x86_64 se abrió Archivos de Android, se importó el fichero público, se seleccionó y se confirmó tras reinicio. [12 capturas](docs/capturas/49175984120). |
| [49177013985](https://github.com/Aless-sz/GQwen/actions/runs/49177013985) | En otro emulador Android 16 x86_64 se compiló el motor para esa ABI, se importó el mismo GGUF y se ejecutó desde el chat a través del servicio aislado. Se obtuvo Paris, 1 token, 13,6 s y 635 MiB de pico. Incluye arranque y carga. La cifra de un token no predice el rendimiento sostenido en un teléfono. [Capturas](docs/capturas/49177013985). |

**Control de entrada** · [Qwen público](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF) · qwen2.5-0.5b-instruct-q4_k_m.gguf · 491400032 bytes · qwen2 · 291 tensores · SHA-256 `74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db`. Se fijó esa huella en la prueba para hacerla reproducible. No se exige en el importador general.

## Retomar desde el celular

> Continúa el trabajo de Aless en Aless-sz/GQwen, ramas app-gqwen y app-cuaderno-online. Lee README e HISTORIAL de cada rama y las últimas ejecuciones de Actions. El siguiente hito de GQwen es una prueba física ARM64 con un Qwen externo, una pregunta y otra de seguimiento, medir pico de memoria y estado térmico, confirmar historial al reabrir y probar vínculo sin copia con un documento regular. No publicar datos del usuario ni tocar el laboratorio. Preservar firmas por app y comparar los hashes privados con los documentados. No confundir la variante de prueba x86 con una medición ARM. Mantener separado el objetivo de Colab.

## Archivo histórico · versión 0.1.0

Los apartados siguientes corresponden al prototipo restringido y se conservan como registro, no como instrucciones actuales.

## 13 de diciembre de 2026 · Teclado y Android 16

**Prueba de escritura aprobada** · [Revisión de pruebas a186a0bb](https://github.com/Aless-sz/GQwen/commit/a186a0bba8f63a95b62ba0c442aedf7b588097bf) · [Actions 49084332309](https://github.com/Aless-sz/GQwen/actions/runs/49084332309) · [Prueba de teclado](.github/android16/g/keyboard.py)

Se activó AMOLED en el emulador Android 16 x86_64 y se escribió Hola_GQwen en el chat con el teclado en pantalla. Enviar sin modelo abrió el aviso correspondiente. Al volver, el borrador seguía en el campo. El primer pendiente es conservar datos entre versiones y probar la carga real en el teléfono con los archivos autorizados. La prueba x86_64 excluye el motor ARM64.

En el APK original se comprobó también la arquitectura con readelf. La biblioteca de GQwen es ARM64 y todos sus segmentos de carga tienen una alineación de al menos 16 KiB. Esta revisión de pruebas no cambió el código de la app ni reemplazó el APK firmado. Se puede volver al código probado desde la entrada 0.1.0.

- [08-teclado.png](docs/capturas/49084332309/08-teclado.png)
- [09-sin-modelo.png](docs/capturas/49084332309/09-sin-modelo.png)

## 13 de diciembre de 2026 · Versión 0.1.0 de prueba

Se conserva esta versión para comparar futuras pruebas. El código evaluado es [552c6d40](https://github.com/Aless-sz/GQwen/tree/552c6d40e3662da40399b64017f4a3a90710f0cb/Android/GQwen). Ver [Actions 49083075591](https://github.com/Aless-sz/GQwen/actions/runs/49083075591). Las revisiones exclusivamente de documentación no recompilan la app.

| Dato | Valor |
| --- | --- |
| APK de prueba | `GQwen-0.1.0-arm64.apk` |
| SHA-256 de este APK | `b807497455e47ae21ee64d92af14d5e9e44f7a175455bad92b936c37d523af7f` |
| Prueba visual | Android 14 x86_64, 1080 × 2388, 420 dpi, modo oscuro |
| Equipo pendiente | REDMAGIC 11 Pro ARM64 |

### Qué hay en el APK

- App nativa Java y C++ en `Android/GQwen`. Aplicación `com.alesssz.gqwen`, Android 12 o posterior, destino API 36. No requiere una cuenta.
- Inicio con tarjetas, menú lateral y ventanas animadas, temas Sistema, Claro, Oscuro y AMOLED. Notas, plantillas, avisos, estado del dispositivo, historial y calculadora decimal.
- Chat con selector Auto, Fast, Medium y Deep. Auto es el modo inicial. Los modos regulan el presupuesto de salida. El signo + permite adjuntar una nota, texto UTF-8 de hasta 3000 caracteres o un extracto web. El texto del adjunto se usa en ese turno. El historial puede guardar su etiqueta y lo que la respuesta reproduzca.
- Historial y notas locales con AES-GCM y Android Keystore. Sin copia automática. Único permiso declarado, INTERNET. Se consulta Wikipedia en español por acción explícita o se abre Google en otra aplicación. ChatGPT se abre aparte, sin pasar la conversación.
- Selección mediante Archivos de Android. Se comprueba el SHA-256 de cada binario antes de sustituir la copia privada. Únicamente se admiten la base exacta Gemma 4 E4B it Q4_K_M y el adaptador GQwen v0.3 de referencia. Se puede probar la base por separado. No se incluyen pesos ni rutas privadas.
- Motor experimental en un proceso distinto, CPU ARM64, llama.cpp fijado en `279ba5e94eafd82b0ef120dcfae8ba09af4ddc12`, contexto de 4096 tokens, cuatro hilos, carga mapeada, cancelación y guardas de memoria y temperatura. El umbral de RSS observado de 4992 MiB no garantiza el límite neuronal de 5 GiB. No hay módulos híbridos ni LearningCore en este APK.

### Qué pasó de verdad

- El APK ARM64 incluye `libgqwen.so`. Se comprobaron arquitectura, alineación de 16 KiB de los segmentos, firma del APK, empaquetado, permiso y SHA-256. Pasaron 32 comprobaciones de lógica en JVM, incluyendo rechazos de archivos incorrectos.
- Android 14 x86_64 ejecutó la interfaz sin la biblioteca exclusiva de ARM64. Se abrió la app, el panel lateral, los ajustes, el chat, los adjuntos y los modelos. La calculadora devolvió 90 para (24 + 6) × 3. El historial conservó ese resultado después del cierre forzado. El 90 corresponde al cálculo local.
- Pendientes de verificación física en REDMAGIC 11 Pro la instalación ARM64, la carga de los dos archivos válidos, la generación, el rendimiento, el control térmico y la navegación con teclado. No se midió calidad de IA. No se probó la red con consultas privadas. El conector de autenticación alojada está desactivado. No hay servidor, sincronización, inicio de sesión activo ni API de pago.

### Próximos pasos, por prioridad

1. Probar la experiencia de escribir con teclado, recuperar borradores y conservar conversaciones al cambiar de versión. Ensayar el flujo sin modelo. Repetirlo sobre Android 16.
2. En el teléfono, instalar una copia de prueba y comprobar en modo avión la calculadora y el historial tras cerrar. Después, con autorización para los modelos, importar los dos binarios por separado. Confirmar que una copia inválida no sustituya la válida.
3. Antes de promover el motor, medir carga fría, primer token, tokens/s, RSS máxima, PSS, temperatura, batería y cancelación. Comparar base frente a base con LoRA con entradas nuevas. Detener el ensayo si se supera el presupuesto neuronal de 5 GiB. No dar por validados los objetivos de 4 o 3 GiB.
4. Probar búsqueda y pérdida de red con consultas públicas. Para activar Google y correo hacen falta un cliente de identidad configurado, retorno registrado y pruebas de cancelación, sesión y cierre. El inicio local debe seguir funcionando sin conexión. Definir una firma de actualización bajo control del propietario antes de una distribución estable.
5. Integrar solo componentes del laboratorio aprobados y versionados, con una vía de reversión independiente. Mantener separados entrenamiento, validación y app.

## Cronología verificable

| Commit | Resultado y decisión | Prueba |
| --- | --- | --- |
| [33094e9d](https://github.com/Aless-sz/GQwen/commit/33094e9d0be816659c8f544d0c841caaadeb3cd1) | Se separó el identificador Android en la rama del ensayo de Gallery. | Ensayo |
| [deb3cd6c](https://github.com/Aless-sz/GQwen/commit/deb3cd6c9a1d027ae56ae11a43165e416b7c891d) | Se cambió el nombre del lanzador en ese ensayo. | Ensayo |
| [8b475525](https://github.com/Aless-sz/GQwen/commit/8b475525444c89edf543e3c1f1b7db25da5a18cd) | Se documentaron los requisitos para conservar el original. Esta rama quedó como referencia, separada de la nueva app. | Ensayo |
| [06740462](https://github.com/Aless-sz/GQwen/commit/067404625124cb61b52b8528fa8b4e6ec76c820b) | Falló la compilación de referencia de Gallery al resolver el complemento Kotlin 2.2.21. Se mantuvo intacto el árbol original y se eligió una app nativa independiente con el SDK de Android. | [49077129455](https://github.com/Aless-sz/GQwen/actions/runs/49077129455) |
| [1dab3d0b](https://github.com/Aless-sz/GQwen/commit/1dab3d0b0b91ed274bbf33f7deb6c3cd4803e60f) | Primer motor ARM64 con llama.cpp fijado. La compilación falló por diferencias en la API de carga y lotes. | [49080704209](https://github.com/Aless-sz/GQwen/actions/runs/49080704209) |
| [86ec9cea](https://github.com/Aless-sz/GQwen/commit/86ec9cea4809dfebe82e02c15095b1ce793cf1f1) | Se adaptaron mmap y los lotes tipados. Compiló la biblioteca ARM64. Aún sin inferencia. | [49080946051](https://github.com/Aless-sz/GQwen/actions/runs/49080946051) |
| [817f6173](https://github.com/Aless-sz/GQwen/commit/817f6173e840400b97fc0ad11589533a1b56e23f) | Primera integración de ventanas, chat, cifrado, adjuntos e importación. Falló la compilación Java por las firmas del ciclo de vida y el nombre del portapapeles. | [49082011221](https://github.com/Aless-sz/GQwen/actions/runs/49082011221) |
| [a9621dff](https://github.com/Aless-sz/GQwen/commit/a9621dffe42d9612271028020fb60b73e920b859) | Se corrigió la compilación. La ejecución acabó cancelada tras atascarse el emulador, sin evidencia visual válida. | [49082071020](https://github.com/Aless-sz/GQwen/actions/runs/49082071020) |
| [fa2afc9c](https://github.com/Aless-sz/GQwen/commit/fa2afc9c6c709e1b588fd7a600f2f9b4cbd404be) | Se limitó el adjunto al chat activo y se acotaron los tiempos de arranque y diagnóstico. El trabajo ARM64 pasó. El emulador no encontraba la definición del dispositivo virtual. | [49082569650](https://github.com/Aless-sz/GQwen/actions/runs/49082569650) |
| [91780017](https://github.com/Aless-sz/GQwen/commit/917800177aaacee5ec61d4635037725e42a7d255) | Se unificaron las rutas del emulador. La primera prueba visual mostró tarjetas comprimidas y un menú vacío. Se guardaron ambas capturas. | [49082858350](https://github.com/Aless-sz/GQwen/actions/runs/49082858350) |
| [552c6d40](https://github.com/Aless-sz/GQwen/commit/552c6d40e3662da40399b64017f4a3a90710f0cb) | Se corrigió la medición de tarjetas y opciones dentro de vistas desplazables. Pasaron la compilación ARM64, los 32 controles de lógica y la prueba visual con reinicio. | [49083075591](https://github.com/Aless-sz/GQwen/actions/runs/49083075591) |

## Evidencia visual

Los PNG proceden de la pantalla del emulador. Las [huellas SHA-256](docs/capturas/SHA256SUMS.txt) permiten comprobar cada original incluso cuando caduquen los archivos de Actions.

- [Inicio](docs/capturas/49083075591/01-inicio.png)
- [Menú](docs/capturas/49083075591/02-menu.png)
- [Configuración](docs/capturas/49083075591/03-ajustes.png)
- [Chat](docs/capturas/49083075591/04-chat.png)
- [Adjuntos](docs/capturas/49083075591/05-adjuntos.png)
- [Calculadora](docs/capturas/49083075591/06-calculo.png)
- [Modelos](docs/capturas/49083075591/07-modelos.png)
- [Inicio con fallo](docs/capturas/49082858350/GQwen-Inicio-inicial.png)
- [Menú con fallo](docs/capturas/49082858350/GQwen-Menu-inicial.png)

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
