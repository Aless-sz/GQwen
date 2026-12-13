# GQwen Android — plan de integración

Base: Google AI Edge Gallery, Apache-2.0. Rama `main` reservada para la copia original; cambios en `gqwen-android`. Conservar licencia, atribuciones y avisos de terceros; revisar licencias independientes de modelos y recursos antes de distribuir.

## Estado

- Identificador de aplicación independiente: `com.alesssz.gqwen`.
- Etiqueta del launcher: `GQwen`.
- Namespace Kotlin original conservado; no modificar UI, animaciones, temas ni flujos de funciones en esta fase.
- Compilación, instalación paralela y paridad funcional: pendientes de verificación.

## Puertas de avance

1. Compilar APK de prueba con SDK y dependencias originales. No publicar APK de producción con firma debug. Verificar arranque e instalación junto a Gallery.
2. Verificar chat, importación local, descargas, Agent Skills, Mobile Actions, Decision Lab, búsqueda multimedia, audio, imágenes, video, temas y animaciones. Registrar regresiones y no eliminar funciones silenciosamente.
3. Revisar OAuth de Hugging Face (ProjectConfig y manifest placeholders), enlaces profundos, identificadores de servicios, Firebase, permisos, copias de seguridad, conexiones y marcas gráficas. No incluir credenciales. Mantener funcionalidad original cuando sea compatible con privacidad y autorización; distinguir funciones offline de las que requieren red.
4. Integrar GQwen como motor independiente mediante interfaz de backend después de consolidar su versión estable. Medir calidad, razonamiento, generalización, latencia, RAM total y memoria neuronal; comparar contra referencia, sin asumir paridad. Objetivo neuronal: <= 5 GiB. Medir CPU/GPU/NPU según compatibilidad real.
5. MemoryCore: primero optimización de recursos propios y monitorización ligera; acciones sobre otras apps únicamente con permisos explícitos, opt-in, límites y protección de datos; no borrar datos ni cerrar procesos críticos.
6. Integración con WM Keyboard tras estabilidad. Preservar privacidad offline y pruebas de regresión.

No se declara ninguna puerta aprobada sin resultados verificables.
