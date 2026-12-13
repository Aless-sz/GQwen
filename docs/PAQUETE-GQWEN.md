# Distribución de GQwen en un archivo

Decisión de diseño para Android · 13 de diciembre de 2026 · propuesta para validación. Sin cambio en pesos, LoRA, experimentos, memoria de aprendizaje ni candidato.

## Qué habría dentro

Un archivo GGUF transporta tensores, metadatos y, según el modelo, vocabulario y plantilla. El lector genérico de llama.cpp no convierte reglas, verificadores, recuperación de información y módulos adaptativos en cómputo neuronal. La fusión de un LoRA puede modificar los pesos, dificulta desactivar el adaptador y depende de compatibilidad, precisión y cuantización. Ni esa fusión ni cambiar la extensión conservan por sí solas el sistema híbrido.

La opción recomendada para el teléfono es un paquete **.gqwen** versionado con todos los datos redistribuibles y módulos declarativos. Se instala con un gesto y mantiene separadas la base, las extensiones y la memoria personal. El intérprete de operaciones permitidas y los módulos nativos verificados se distribuyen dentro de la APK firmada. Si un módulo aún requiere Python del laboratorio, bloquear la declaración de paridad hasta portarlo y verificarlo. No ejecutar Python, DEX, bibliotecas nativas o scripts recibidos en el paquete.

| Componente | Tratamiento propuesto |
| --- | --- |
| Manifiesto y firma | JSON canónico o CBOR determinista con esquema, identificador, versión, versión mínima de app y motor, lista cerrada de componentes, bytes, SHA-256, dependencias, licencias y límites. Firmar esos bytes con una clave de distribución independiente. |
| Base y plantilla | GGUF sin alterar. Fijar hash, formato de conversación y referencia de tokenización. Comprobar con entradas y tokens de referencia. |
| LoRA | Opcional para modelos externos. Si un perfil oficial lo necesita para reproducir un resultado concreto, declarar esa dependencia y sus dos hashes. No aplicar sobre otra base. |
| Lógica híbrida | Declarar grafo de módulos nativos conocidos, rutas Auto, Fast, Medium y Deep, políticas de memoria, índices, verificadores y datos de configuración. Sin ejecución de contenido arbitrario. |
| LearningCore | Sólo valores iniciales aprobados y versionados. Estado privado, notas, historial y aprendizaje posterior fuera del paquete. Sin tokens, cuadernos privados, material reservado de evaluación ni rutas de Drive. |

## Cómo importarlo

1. Contenedor ZIP64 sin cifrado de transporte adicional, pesos sin compresión y directorio acotado. Validar firma, versión, cuota por componente y conjunto, nombres, entradas repetidas, desplazamientos y solapamientos. Rechazar rutas absolutas, segmentos de escape, enlaces, nombres ambiguos y componentes desconocidos.
2. Leer por bloques. Comprobar cada SHA-256 sin cargar el archivo entero en RAM. Reutilizar contenido ya verificado por huella y mantener contador de referencias. Quien proporciona el paquete no decide el destino en disco.
3. El descriptor de archivo actual del motor espera un GGUF desde el byte cero. Para un ZIP habría que implementar y probar un lector acotado por offset y longitud o materializar cada GGUF una sola vez en almacenamiento privado. No prometer cero copias de un archivo ZIP con el motor actual.
4. Activar el nuevo perfil mediante un único cambio de índice tras verificar todos los componentes. Conservar la versión anterior, poder revertir y tolerar falta de espacio, cierre forzado y permisos revocados. Una licencia que impida redistribución obliga a obtener la base del titular y verificarla localmente. En ese caso el paquete único no sería autosuficiente.

## Pruebas antes de anunciar GQwen completa

Congelar la versión aprobada y producir un inventario desde una copia de sólo lectura autorizada. Comparar el sistema de referencia, la base, la base con LoRA y el paquete completo con las mismas entradas. Verificar orden y salida de cada módulo, decisiones de ruta, trazas deterministas, tokens, métricas de tareas y tolerancias numéricas prefijadas. Mantener los casos reservados fuera del paquete. Registrar PSS y RSS, picos, latencia al primer token, tokens/s, batería y nivel térmico real. Probar el techo neuronal de 5 GiB de manera independiente de la memoria total del proceso. No reducir cuantización sin repetir la validación. Exigir pruebas de alteración de firma, corte de importación, actualización y reversión. Sin evaluación no se afirma equivalencia.

## Fuentes primarias

- [Formato GGUF de ggml](https://github.com/ggml-org/ggml/blob/master/docs/gguf.md) y [guía de GGUF en Hugging Face](https://huggingface.co/docs/hub/gguf).
- [PEFT y limitaciones de merge_and_unload](https://huggingface.co/docs/peft/developer_guides/checkpoint).
- [Android y archivos ZIP](https://developer.android.com/privacy-and-security/risks/zip-path-traversal) y [carga de código dinámico](https://developer.android.com/privacy-and-security/risks/dynamic-code-loading).
- [Revisión de llama.cpp usada en esta aplicación](https://github.com/ggml-org/llama.cpp/tree/279ba5e94eafd82b0ef120dcfae8ba09af4ddc12).
