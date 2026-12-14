# GQwen Gallery · MobileLab 01
Fecha: 2026-12-14. Base de Gallery: `8b475525444c89edf543e3c1f1b7db25da5a18cd` en gqwen-android.
Se conserva main (Gallery original), app-gqwen (0.2.0) y todos los respaldos. Esta rama modifica directamente la copia de Gallery, no la aplicación Java independiente.
 
## Cambios iniciales
- AGP 9.1.1 incorpora Kotlin; se retira la declaración redundante del plugin Kotlin Android del Gradle raíz (no se aplica en app). No se actualizan versiones de dependencias. Referencia: https://developer.android.com/build/migrate-to-built-in-kotlin . El fallo anterior [49077129455](https://github.com/Aless-sz/GQwen/actions/runs/49077129455) fue resolución del marcador Kotlin 2.2.21; no demuestra que el plugin no exista. La solución es candidata hasta CI.
- Identificador com.alesssz.gqwen.gallery, etiqueta GQwen Gallery, para coexistir con las otras APK. La firma debug de CI no sirve como firma estable de distribución. No desinstalar aplicaciones existentes.
- Ajustes: diagnóstico explícito, local, sin permisos adicionales. ABI, SoC reportado, CPU disponibles, RAM sistema, PSS proceso, batería y estado térmico. Vulkan/NPU son indicadores declarados por Android, no comprobación de inferencia. No modelo, medición de GPU, NPU, temperatura CPU ni GPU, ni telemetría nueva. Sin acceso a claves.
- Pruebas JVM de porcentaje de batería. CI Linux estándar público, 30 min, sin secretos, SDK 37.1, APK debug y hash sólo si compila y pasa tests. No publicar releases ni ejecutar DDP de pago.
- Las funciones, dependencias, temas y motor LiteRT-LM preexistentes se conservan. La privacidad global de Gallery (permisos, backups, Firebase, OAuth) requiere auditoría independiente antes de distribuir. No se afirma que toda Gallery sea offline.
 
## Siguiente puerta
Comprobar CI, resolver fallos sin eliminar funciones, revisar manifiesto combinado y firma, probar UI real (incluido diagnóstico), luego sonda física ARM64 con consentimiento. No integrar aún llama.cpp/Gemma/LoRA/LearningCore, no cargar pesos. Límite neuronal laboratorio 5088 MiB; objetivo total 3072 MiB aspiracional. F1/F2/G CPU x86 verificados en laboratorio, no Android. No gastos, sin root, sin cambios de pesos, sin promoción. 
