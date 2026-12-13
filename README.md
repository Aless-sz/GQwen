# GQwen Local · Android

**0.2.0 de prueba · Android 12 o posterior · ARM64 · rama app-gqwen**  
Un chat local con biblioteca de modelos GGUF de texto. Se abre directamente en el chat. No incluye pesos ni el candidato del laboratorio.

<img alt="Chat local" src="docs/capturas/49175984120/07-teclado.png" width="30%"> <img alt="Modelo externo" src="docs/capturas/49175984120/11-modelo.png" width="30%"> <img alt="Ajustes de Qwen" src="docs/capturas/49175984120/12-detalle.png" width="30%">

[Bitácora](HISTORIAL.md) · [Capturas de Android 16](docs/capturas/49175984120) · [Motor y app](Android/GQwen) · [Paquete híbrido propuesto](docs/PAQUETE-GQWEN.md) · [Respaldo 0.1.0](https://github.com/Aless-sz/GQwen/tree/respaldo/gqwen-0.1.0)

## En el teléfono

1. Instala la APK firmada **GQwen-0.2.0-arm64.apk** de la entrega privada. El artefacto de compilación de Actions carece de firma de distribución. Conserva la aplicación anterior. La 0.2 usa el identificador `com.alesssz.gqwen.local` y una clave estable distinta de la temporal del prototipo. Sus datos quedan en espacios separados. Para no perder datos en futuras actualizaciones, mantener paquete, firma y almacenamiento, sin desinstalar.
2. Pulsa **Elegir modelo → Importar GGUF**. Desde Descargas, Drive u otros proveedores, elige **Copia privada**. Para usar un archivo ya presente sin copiarlo, selecciona **Vincular sin copiar** y abre el almacenamiento interno de Android. Si Android no ofrece acceso persistente a un archivo regular, usa la copia. No muevas ni edites un archivo vinculado.
3. Toca el modelo para revisar su arquitectura, cuantización, huella y estimación de RAM. Empieza en Auto con 2K y cuatro hilos, o 1K si escasea la memoria. Pulsa **Usar en el chat**. El primer mensaje carga el motor. Si la plantilla del GGUF falla, elige la que indique el autor.
4. El LoRA es opcional. Puedes importar uno en GGUF, elegirlo en el modelo compatible y volver a **Sin adaptador**. Las opciones bajo **Referencias oficiales de GQwen** son exclusivamente para las dos referencias conocidas y exigen su huella exacta. Para un Qwen externo usa siempre el botón general.
5. Desde **+** puedes adjuntar texto o una nota. La búsqueda web es opcional. El historial y las notas se mantienen cifrados en este teléfono. Las conversaciones no se envían a un proveedor de IA. Consulta **Menú → Más herramientas** para el resto de pantallas.

## Matriz de funciones

| Área | Evidencia y alcance |
| --- | --- |
| Biblioteca | Archivos de texto GGUF 2 y 3 little endian de una pieza. Modelos identificados por SHA-256, sin lista fija de arquitecturas. La metadata por sí sola no garantiza compatibilidad. Se probó Qwen2.5 0.5B Q4_K_M. Gemma, Llama, Mistral, DeepSeek y otras dependen de llama.cpp y de memoria, plantilla y cuantización. |
| Seguridad | Comprobación de cabecera, límites, tensores, longitud, hash y escritura atómica. Huella completa antes de cada uso de un archivo vinculado. La huella de un archivo externo sin referencia independiente no prueba la identidad de su autor. Usa fuentes fiables. Motor en servicio Android aislado con descriptores de solo lectura. |
| Almacenamiento | Índice multimodelo, selección persistente, configuración por modelo y prevención de duplicados por contenido. La ruta de copia privada puede necesitar espacio temporal completo. Un vínculo que Android revoque requiere volver a importar. |
| Recursos | Estimación de pesos, caché y trabajo. Comprobación de RAM libre, batería y estado térmico de Android, hilos de CPU, contexto y tokens/s. El motor muestrea el pico RSS y corta a 4992 MiB y a 150 segundos. No garantiza un límite instantáneo, temperatura de la CPU en grados ni que un modelo de 5 GiB quepa. |
| Hugging Face | Consulta manual de repositorios públicos con metadatos LFS, revisión fija, HTTPS y comprobación de SHA-256. Sin credenciales. Pendiente validar la descarga completa dentro de la app en el teléfono. |
| Interfaz | Chat, adjuntos, selector, modos Auto, Fast, Medium y Deep, menú lateral, temas, animaciones y restauración probados en emulador. Los modos ajustan el presupuesto de respuesta. No acreditan razonamiento híbrido. El acceso a ChatGPT abre el servicio externo. |
| Pendiente | Medición física en ARM64, perfiles térmicos largos, comparación de familias, LoRA, importación dividida, migración de datos de 0.1 y paridad con el sistema híbrido. Sin cuenta de Google obligatoria ni sincronización de chats. |

[Prueba de inferencia desde el chat de Android 16 x86_64](docs/capturas/49177013985/03-inferencia.png) · Proceso aislado sin LoRA con el modelo externo. El tiempo de una sola respuesta en el emulador no mide el rendimiento del RedMagic.

## Verificación de la entrega

- Versión compilada a partir de [9d3d9e2](https://github.com/Aless-sz/GQwen/commit/9d3d9e28c7920bb7891e11e18ad411b837e1f3cf). [Compilación y prueba de importación](https://github.com/Aless-sz/GQwen/actions/runs/49175984120).
- SHA-256 de la APK firmada `9158fe1c5e7bfca65c8c6297fe2ac2714edfe8ccd40750fc184731c0eaca70ef`.
- SHA-256 del certificado de distribución `8d2270a323ce3329456424bbc0d1880f72ee7d2cf147e6f970a3f199aa74c94b`.
- Si Android muestra una incompatibilidad, no desinstales ni borres el almacenamiento. Comprueba que abriste el archivo firmado, el nombre del paquete y la versión.
