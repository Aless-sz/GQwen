package com.google.ai.edge.gallery.ui.home

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.style.TextAlign
import android.content.ClipData
import android.content.ClipboardManager
import com.google.ai.edge.gallery.R
import com.google.ai.edge.gallery.ui.common.SendButton
import com.google.ai.edge.gallery.ui.common.chat.ChatMessageText
import com.google.ai.edge.gallery.ui.common.chat.ChatSide
import com.google.ai.edge.gallery.ui.common.chat.MessageBodyText
import com.google.ai.edge.gallery.ui.common.chat.MessageBubbleShape
import com.google.ai.edge.gallery.ui.common.chat.MessageSender
import com.google.ai.edge.gallery.ui.theme.customColors
import com.google.ai.edge.gallery.ui.theme.emptyStateTitle
import com.google.ai.edge.gallery.ui.theme.emptyStateContent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.alesssz.gqwen.GgufPilotSpec
import com.alesssz.gqwen.GgufLocalSkills
import com.alesssz.gqwen.GgufInstaller
import com.alesssz.gqwen.InferenceService
import com.google.ai.edge.gallery.ui.modelmanager.ModelManagerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay

private fun resourcesOk(context: Context, adapter: Boolean, initial: Boolean): Boolean {
  val am = context.getSystemService(ActivityManager::class.java)
  val power = context.getSystemService(PowerManager::class.java)
  val info = ActivityManager.MemoryInfo()
  am.getMemoryInfo(info)
  val reserve = if (initial) GgufPilotSpec.requiredAvailable(adapter) else 512 * GgufPilotSpec.MIB
  return !info.lowMemory && info.availMem > info.threshold + reserve &&
      power.currentThermalStatus < PowerManager.THERMAL_STATUS_SEVERE
}

private data class PilotResult(val text: String, val status: Int, val tokens: Int, val rss: Int, val ms: Long)

private suspend fun runService(
  context: Context,
  model: ParcelFileDescriptor,
  adapter: ParcelFileDescriptor?,
  question: String,
): PilotResult = suspendCancellableCoroutine { continuation ->
  val handler = Handler(Looper.getMainLooper())
  var bound = false
  var remote: Messenger? = null
  var finished = false
  lateinit var connection: ServiceConnection
  lateinit var monitor: Runnable
  fun close(cancel: Boolean) {
    if (finished) return
    finished = true
    handler.removeCallbacks(monitor)
    if (cancel) runCatching { remote?.send(Message.obtain(null, InferenceService.CANCEL)) }
    if (bound) {
      bound = false
      runCatching { context.unbindService(connection) }
    }
  }
  fun finish(r: PilotResult, cancel: Boolean) {
    close(cancel)
    if (continuation.isActive) continuation.resume(r)
  }
  fun fail(code: Int) = finish(PilotResult("", code, 0, 0, 0), true)
  monitor = object : Runnable {
    override fun run() {
      if (finished) return
      if (!resourcesOk(context, adapter != null, false)) fail(2)
      else handler.postDelayed(this, 500)
    }
  }
  connection = object : ServiceConnection {
    override fun onServiceConnected(name: ComponentName, binder: IBinder) {
      if (finished || !continuation.isActive) return
      val messenger = Messenger(binder)
      remote = messenger
      val reply = Messenger(Handler(Looper.getMainLooper()) { msg ->
        if (msg.what != InferenceService.RESPONSE || finished) return@Handler true
        val data = msg.data
        val stats = data.getIntArray("stats")
        if (stats == null || stats.size != 3) fail(8)
        else finish(PilotResult(data.getString("text").orEmpty(), stats[0], stats[1], stats[2], data.getLong("ms")), false)
        true
      })
      val req = Message.obtain(null, InferenceService.START)
      req.replyTo = reply
      req.data = Bundle().apply {
        putParcelable("base", model)
        if (adapter != null) putParcelable("adapter", adapter)
        putString("prompt", question)
      }
      runCatching { messenger.send(req) }.onFailure { fail(8) }
    }
    override fun onServiceDisconnected(name: ComponentName) { if (!finished) fail(8) }
    override fun onBindingDied(name: ComponentName) { if (!finished) fail(8) }
    override fun onNullBinding(name: ComponentName) { if (!finished) fail(8) }
  }
  continuation.invokeOnCancellation {
    if (Looper.myLooper() == Looper.getMainLooper()) close(true)
    else handler.post { close(true) }
  }
  if (finished || !continuation.isActive) return@suspendCancellableCoroutine
  try {
    bound = context.bindService(Intent(context, InferenceService::class.java), connection, Context.BIND_AUTO_CREATE)
    if (!bound) fail(8) else handler.post(monitor)
  } catch (_: Exception) { fail(8) }
}

private suspend fun runPilot(context: Context, model: Uri, adapter: Uri?, q: String): PilotResult =
  withTimeout(180_000L) {
    withContext(Dispatchers.IO) {
      context.contentResolver.openFileDescriptor(model, "r")?.use { base ->
        val extra = adapter?.let { context.contentResolver.openFileDescriptor(it, "r") ?: error("LoRA no disponible") }
        extra.use {
          if (base.statSize != GgufPilotSpec.BASE_BYTES ||
              (extra != null && extra.statSize != GgufPilotSpec.LORA_BYTES)) error("Tamaño no admitido")
          withContext(Dispatchers.Main.immediate) {
            if (!resourcesOk(context, extra != null, true)) error("RAM o temperatura")
            runService(context, base, extra, q)
          }
        }
      } ?: error("GGUF no disponible")
    }
  }

@Composable
fun GqwenGgufPilot(
  modelManager: ModelManagerViewModel,
  standalone: Boolean = false,
  agentMode: Boolean = false,
  onBack: () -> Unit = {},
) {
  val context = LocalContext.current.applicationContext
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val scope = rememberCoroutineScope()
  var expanded by remember { mutableStateOf(false) }
  // noBackupFilesDir is private and excluded from automatic app backup.
  val directory = remember(context) { File(context.noBackupFilesDir, "gqwen-pilot-v01") }
  fun installed(lora: Boolean): Uri? {
    val f = GgufInstaller.destination(directory, lora)
    val size = if (lora) GgufPilotSpec.LORA_BYTES else GgufPilotSpec.BASE_BYTES
    return if (f.isFile && f.length() == size) Uri.fromFile(f) else null
  }
  var model by remember { mutableStateOf(installed(false)) }
  var adapter by remember { mutableStateOf(installed(true)) }
  var prompt by remember { mutableStateOf("") }
  var result by remember { mutableStateOf("") }
  var chatOpen by remember { mutableStateOf(false) }
  var showChatMenu by remember { mutableStateOf(false) }
  val turns = remember { mutableStateListOf<Pair<String, String>>() }
  var activeQuestion by remember { mutableStateOf("") }
  var job by remember { mutableStateOf<Job?>(null) }
  var installing by remember { mutableStateOf(false) }
  var installingLora by remember { mutableStateOf(false) }
  val bytesWritten = remember { AtomicLong(0) }
  var installBytes by remember { mutableStateOf(0L) }
  var installTotal by remember { mutableStateOf(0L) }
  fun install(loraUri: Uri?) {
    if (job != null) return
    val isLora = loraUri != null
    installingLora = isLora
    installTotal = if (isLora) GgufPilotSpec.LORA_BYTES else GgufPilotSpec.BASE_BYTES
    bytesWritten.set(0)
    installBytes = 0
    installing = true
    result = if (isLora) "Importando LoRA privado…" else "Descargando modelo base verificado…"
    job = scope.launch {
      try {
        val task = currentCoroutineContext()[Job] ?: error("Missing job")
        val file = withContext(Dispatchers.IO) {
          val cancelled = java.util.function.BooleanSupplier { !task.isActive }
          val progress = java.util.function.LongConsumer { bytesWritten.set(it) }
          if (loraUri == null) {
            GgufInstaller.downloadBase(directory, cancelled, progress)
          } else {
            val input = context.contentResolver.openInputStream(loraUri) ?: error("Archivo no disponible")
            input.use { GgufInstaller.importLora(it, directory, cancelled, progress) }
          }
        }
        if (isLora) adapter = Uri.fromFile(file) else model = Uri.fromFile(file)
        result = "Instalación verificada por SHA-256. Archivo privado disponible sin internet."
      } catch (e: CancellationException) {
        result = "Instalación cancelada. El archivo final previo no se reemplazó."
        throw e
      } catch (_: Exception) {
        result = "No se pudo instalar: revisa conexión (solo descarga), espacio, tamaño y archivo. Se conserva cualquier archivo previo."
      } finally {
        installing = false
        job = null
      }
    }
  }
  LaunchedEffect(installing) {
    while (installing) {
      installBytes = bytesWritten.get()
      delay(250)
    }
  }
  val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { model = it ?: model }
  val loraPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { adapter = it ?: adapter }
  val privateLoraPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) install(uri)
  }
  DisposableEffect(lifecycle) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_STOP) job?.cancel()
    }
    lifecycle.addObserver(observer)
    onDispose { lifecycle.removeObserver(observer); job?.cancel() }
  }
  val arm64 = Build.SUPPORTED_ABIS.firstOrNull() == "arm64-v8a"
  fun submit() {
    if (job != null || !GgufPilotSpec.validPrompt(prompt)) return
    if (standalone && agentMode) {
      val question = prompt.trim()
      val localAnswer = if (question.equals("/ram", ignoreCase = true)) {
        try {
          val memory = ActivityManager.MemoryInfo()
          context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
          val thermal = context.getSystemService(PowerManager::class.java).currentThermalStatus
          "RAM disponible: " + memory.availMem / GgufPilotSpec.MIB +
            " MiB de " + memory.totalMem / GgufPilotSpec.MIB +
            " MiB. Estado térmico Android: " + thermal +
            " (0 normal, 6 apagado). · Diagnóstico local (0 tokens neuronales)"
        } catch (_: RuntimeException) {
          "No se pudo leer el diagnóstico local."
        }
      } else GgufLocalSkills.answer(question)
      if (localAnswer != null) {
        turns.add(question to localAnswer)
        prompt = ""
        result = ""
        return
      }
      if (model == null) {
        result = "Instala o selecciona el modelo GGUF para consultas neuronales."
        return
      }
    }
          if (!arm64) {
            result = "La inferencia GGUF requiere ARM64."
            return
          }
          val selected = model ?: return
          if (!resourcesOk(context, adapter != null, true)) {
            result = "RAM disponible insuficiente o estado térmico elevado."
          } else if (!modelManager.tryBeginGgufPilot()) {
            result = "Cierra el modelo activo de Gallery antes de ejecutar GGUF."
          } else {
            val selectedAdapter = adapter
            val question = prompt
            activeQuestion = question
            if (standalone) prompt = ""
            result = "Verificando SHA-256 y ejecutando CPU…"
            job = scope.launch {
              try {
                val r = runPilot(context, selected, selectedAdapter, question)
                result = when (r.status) {
                  0, 10 -> (if (r.status == 10) "Respuesta parcial (límite de tokens)\n" else "") +
                    r.text + "\n\n" + r.tokens + " tokens · " + r.ms + " ms (incluye hash y carga) · " + r.rss + " MiB RSS pico del servicio"
                  13 -> "Archivo no admitido, SHA-256 incorrecto o proveedor no compatible."
                  2 -> "Protección de memoria o temperatura."
                  3 -> "Límite temporal nativo."
                  else -> "Motor detenido (código " + r.status + ")."
                }
              } catch (_: TimeoutCancellationException) {
                result = "Tiempo máximo del piloto alcanzado."
              } catch (e: CancellationException) {
                result = "Prueba cancelada."
                throw e
              } catch (_: Exception) {
                result = "No se pudo abrir o ejecutar el archivo. Comprueba el almacenamiento local y la RAM."
              } finally {
                if (standalone) {
                  turns.add(question to result)
                  activeQuestion = ""
                  result = ""
                }
                GgufPilotGate.release()
                job = null
              }
            }
          }

  }
  if (standalone) {
    fun back() {
      job?.cancel()
      if (chatOpen) {
        chatOpen = false
      } else {
        onBack()
      }
    }
    BackHandler { back() }
    Column(
      modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding().navigationBarsPadding().imePadding().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver") }
        Text(if (agentMode) "Agent Skills · GGUF" else "AI Chat · GGUF", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))

      }
      if (!chatOpen) {
        Column(
          modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Text("GQwen Intelligence", style = MaterialTheme.typography.headlineMedium)
          Text(if (agentMode) "Herramientas locales y motor GGUF CPU aislado" else "Modelos locales · motor GGUF CPU aislado")
          if (agentMode) Text("Calculadora y diagnóstico funcionan incluso sin descargar el modelo. Las demás consultas usan GGUF si está instalado.", style = MaterialTheme.typography.bodySmall)
          Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Text("Gemma 4 E4B · Q4_K_M", style = MaterialTheme.typography.titleLarge)
              Text("4,98 GB · ARM64 · LoRA v0.3 opcional")
              Text("Modelo del laboratorio. La integridad se comprueba antes de ejecutar.")
              if (!arm64) Text("Este motor requiere ARM64.")
              Button(onClick = { install(null) }, enabled = arm64 && job == null, modifier = Modifier.fillMaxWidth()) {
                Text(if (model == null) "Descargar" else "Descargar o verificar")
              }
              if (installing && !installingLora) {
                GgufTransferProgress(installBytes, installTotal, onCancel = { job?.cancel() })
              }
              OutlinedButton(onClick = { modelPicker.launch(arrayOf("*/*")) }, enabled = arm64 && job == null, modifier = Modifier.fillMaxWidth()) {
                Text(if (model == null) "Importar GGUF" else "Cambiar GGUF")
              }
              Text(if (model != null) "Archivo disponible · se verifica al ejecutar" else "Modelo no seleccionado", style = MaterialTheme.typography.bodySmall)
            }
          }
          Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Text("GQwen · LoRA v0.3", style = MaterialTheme.typography.titleLarge)
              Text("34,9 MB · Adaptador opcional para esta base exacta")
              Text("Instala el archivo privado desde Drive o desde tu dispositivo. No se publica ni se requiere una cuenta en GQwen.")
              Button(
                onClick = { privateLoraPicker.launch(arrayOf("*/*")) },
                enabled = arm64 && job == null,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(if (adapter == null) "+ Instalar LoRA desde Drive o archivo" else "Verificar o seleccionar LoRA")
              }
              if (installing && installingLora) {
                GgufTransferProgress(installBytes, installTotal, onCancel = { job?.cancel() })
              }
              Text(if (adapter != null) "LoRA seleccionado" else "Sin LoRA seleccionado", style = MaterialTheme.typography.bodySmall)
              if (adapter != null) TextButton(onClick = { adapter = null }, enabled = job == null) { Text("Usar sin LoRA") }
              if (adapter == null && installed(true) != null) {
                TextButton(onClick = { adapter = installed(true) }, enabled = job == null) { Text("Usar LoRA instalado") }
              }
            }
          }
          if (result.isNotEmpty()) Text(result)
          Button(
            onClick = { result = ""; chatOpen = true },
            enabled = (agentMode || (arm64 && model != null)) && job == null,
            modifier = Modifier.fillMaxWidth(),
          ) { Text("Iniciar chat") }
        }
      } else {
        Text(
          if (model == null) "Herramientas locales · sin modelo cargado" else "Gemma E4B · CPU · " + if (adapter != null) "LoRA seleccionado" else "Sin LoRA",
          style = MaterialTheme.typography.labelLarge,
          modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Text(if (agentMode) "Herramientas locales · consultas independientes" else "Experimental · consultas independientes", style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally))
        val scroll = rememberScrollState()
        LaunchedEffect(turns.size, activeQuestion, result) { scroll.animateScrollTo(scroll.maxValue) }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          if (turns.isEmpty() && activeQuestion.isEmpty()) {
            Column(
              Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.35f)))),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Text(if (agentMode) "Agent Skills · GGUF" else "AI Chat · GGUF", style = emptyStateTitle, textAlign = TextAlign.Center)
              Text(if (agentMode) "Prueba /calc 25 * 16, /ram o /ayuda. Sin internet ni carga neuronal para estas herramientas." else "Conversa con GQwen en tu dispositivo, sin internet. Cada consulta es independiente.",
                style = emptyStateContent, textAlign = TextAlign.Center, modifier = Modifier.padding(20.dp))
            }
          }
          Column(
            Modifier.fillMaxSize().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            for ((question, answer) in turns) {
              GgufUserMessage(question, Modifier.align(Alignment.End))
              val message = remember(answer) { ChatMessageText(content = answer, side = ChatSide.AGENT) }
              MessageSender(message, agentName = if (agentMode) "GQwen · agente local" else "Modelo en CPU")
              MessageBodyText(message = message, inProgress = false, horizontalPadding = 0.dp)
              TextButton(onClick = {
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("GQwen", answer))
              }) { Text("Copiar") }
            }
            if (activeQuestion.isNotEmpty()) GgufUserMessage(activeQuestion, Modifier.align(Alignment.End))
            if (result.isNotEmpty()) Text(result)
          }
        }
        Card(
          shape = RoundedCornerShape(24.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(Modifier.fillMaxWidth().padding(8.dp)) {
            TextField(
              value = prompt, onValueChange = { prompt = it.take(4096) },
              placeholder = { Text("Escribe un mensaje") }, enabled = job == null,
              modifier = Modifier.fillMaxWidth(), maxLines = 4,
              colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
              ),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              Box {
                IconButton(onClick = { showChatMenu = true }, enabled = job == null) {
                  Icon(Icons.Outlined.Add, contentDescription = "Añadir o configurar")
                }
                DropdownMenu(expanded = showChatMenu, onDismissRequest = { showChatMenu = false }) {
                  DropdownMenuItem(text = { Text("Instalar o cambiar LoRA") }, onClick = {
                    showChatMenu = false
                    chatOpen = false
                  })
                  if (agentMode) DropdownMenuItem(text = { Text("Herramientas locales") }, onClick = {
                    showChatMenu = false
                    prompt = "/ayuda"
                  })
                  DropdownMenuItem(text = { Text("Nuevo chat") }, onClick = {
                    showChatMenu = false
                    turns.clear()
                    prompt = ""
                    result = ""
                  })
                }
              }
              Spacer(Modifier.weight(1f))
              if (job != null) IconButton(onClick = { job?.cancel() },
                colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Icon(Icons.Rounded.Stop, contentDescription = "Detener")
              } else SendButton(onClick = { submit() }, enabled = (agentMode || (arm64 && model != null)) && GgufPilotSpec.validPrompt(prompt))
            }
          }
        }

      }
    }
    return
  }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedButton(onClick = { expanded = !expanded }, enabled = job == null) {
      Text("GQwen Intelligence · GGUF (experimental)")
    }
    if (expanded) {
      Text("CPU aislada · Gemma E4B Q4_K_M del laboratorio · LoRA v0.3 opcional. Instalación manual o descarga explícita; sin cuenta ni descarga automática.", style = MaterialTheme.typography.bodySmall)
      OutlinedButton(onClick = { install(null) }, enabled = arm64 && job == null) {
        Text("Descargar o verificar base · 4,98 GB")
      }
      OutlinedButton(onClick = { privateLoraPicker.launch(arrayOf("*/*")) }, enabled = arm64 && job == null) {
        Text("Instalar LoRA privado · Drive o archivo · 34,9 MB")
      }
      if (installing) {
        Text("Transferidos: ${installBytes / GgufPilotSpec.MIB} / ${installTotal / GgufPilotSpec.MIB} MiB. Mantén esta pantalla abierta.")
      }
      Text("Contexto 2048 · máximo 384 tokens · 4 hilos. No es todavía el chat híbrido ni una medición comparable con LiteRT-LM.", style = MaterialTheme.typography.bodySmall)
      if (!arm64) Text("Este piloto requiere ARM64.")
      OutlinedButton(onClick = { modelPicker.launch(arrayOf("*/*")) }, enabled = arm64 && job == null) {
        Text(if (model == null) "Elegir GGUF verificado" else "GGUF seleccionado · cambiar")
      }
      OutlinedButton(onClick = { loraPicker.launch(arrayOf("*/*")) }, enabled = arm64 && job == null) {
        Text(if (adapter == null) "Elegir LoRA opcional" else "LoRA seleccionado · cambiar")
      }
      if (adapter != null) OutlinedButton(onClick = { adapter = null }, enabled = job == null) { Text("Sin LoRA") }
      OutlinedTextField(value = prompt, onValueChange = { prompt = it.take(4096) },
        label = { Text("Consulta de prueba") }, enabled = job == null, modifier = Modifier.fillMaxWidth())
      Button(enabled = arm64 && model != null && GgufPilotSpec.validPrompt(prompt) && job == null,
        onClick = { submit() }
      ) { Text("Probar CPU local") }
      if (job != null) OutlinedButton(onClick = { job?.cancel() }) { Text(if (installing) "Cancelar instalación" else "Cancelar prueba") }
      if (result.isNotEmpty()) Text(result)
    }
  }
}

/** Real installer byte count; completion is reported only after hash verification. */
@Composable
private fun GgufTransferProgress(bytes: Long, total: Long, onCancel: () -> Unit) {
  val fraction = if (total > 0) (bytes.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f
  LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
  Text("${(fraction * 100).toInt()} % · ${bytes / GgufPilotSpec.MIB} / ${total / GgufPilotSpec.MIB} MiB")
  Text("Transfiriendo o verificando. Mantén esta pantalla abierta.", style = MaterialTheme.typography.bodySmall)
  TextButton(onClick = onCancel) { Text("Cancelar") }
}

@Composable
private fun GgufUserMessage(question: String, modifier: Modifier = Modifier) {
  val message = remember(question) { ChatMessageText(content = question, side = ChatSide.USER) }
  Column(modifier = modifier.widthIn(max = 320.dp), horizontalAlignment = Alignment.End) {
    MessageSender(message)
    Box(
      Modifier.clip(MessageBubbleShape(radius = dimensionResource(R.dimen.chat_bubble_corner_radius)))
        .background(MaterialTheme.customColors.userBubbleBgColor)
    ) {
      MessageBodyText(message = message, inProgress = false)
    }
  }
}
