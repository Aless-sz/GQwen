# Cuaderno Online 0.2.2 — incremento experimental

Base conservada: app-cuaderno-online, commit 26af9f7a4773fbef54d1e293644e6c03720c0d3c (0.2.1).
Rama experimental: app-cuaderno-online-v022.

Evidencia física 0.2.1 aportada por Aless: cuenta Google, entorno CPU,
canal Jupyter, cálculo 56088 y 60 s de ejecución comprobados. Al cambiar a
ChatGPT se perdió el canal, pero al reconectar la variable 987654 y la
iteración 12 seguían en el kernel. Las salidas intermedias no se recuperaron.
Máquina liberada, cero entornos visibles. Cuaderno-Testing creado localmente.

Cambios en este incremento:
- Panel lateral izquierdo Material 3, agrupado por cuaderno, servicios y
  preferencias, estado visible, conserva tema AMOLED y menús existentes.
- Copiar código y salida textual almacenada; límite de 400 KiB por operación;
  el portapapeles se marca sensible donde Android admite esa marca.
- Identificador de ejecución preservado al perder el canal; deduplicación
  acotada; no se reenvía código ni continúa automáticamente una cola cortada.
- Reconexión acotada al mismo kernel, al volver o durante una ejecución.
- Si el servidor confirma idle pero faltan mensajes, estado incierto,
  no éxito inventado. El servidor puede no conservar salidas.
- Servicio privado foreground dataSync, solo durante transferencia de
  resultados iniciada por el usuario; no crea máquinas, no usa wake locks,
  no intenta impedir los límites de Colab. Android puede limitarlo.

Pendiente: CI, revisión de APK y firma original, pruebas físicas de 120 s
en segundo plano, reconexión y pérdida real de red, mensajes duplicados,
notificaciones y consumo. No se declara resuelto el problema de segundo plano.
Android puede matar el proceso; Colab puede liberar la máquina. No se
garantiza continuidad ilimitada ni recuperación de toda salida perdida.

Pendientes posteriores: varios cuadernos con guardado independiente,
sincronización Drive con consentimiento por archivo y conflictos, métricas
reales del entorno y cuota cuando estén disponibles, navegación y posición.
No tocar GQwen, pesos, respaldos, main ni ramas ajenas. No usar Colab en CI.
