package com.alesssz.cuaderno.online

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.animation.*

private const val checkDrive="""from google.colab import drive
import os
drive.mount('/content/drive')
p = '/content/drive'
print('Montado y MyDrive accesible:', os.path.ismount(p) and os.path.isdir(p + '/MyDrive') and os.access(p + '/MyDrive', os.R_OK))"""
private const val metrics="""import psutil, shutil
mem = psutil.virtual_memory()
disk = shutil.disk_usage('/content')
print(f'RAM disponible: {mem.available / 2**30:.2f} GiB')
print(f'Disco disponible: {disk.free / 2**30:.2f} GiB')
print(f'CPU: {psutil.cpu_percent(interval=0.25)} %')"""
private const val hello="""import platform
print('Python', platform.python_version())
print('Prueba de ejecución:', 347 * 29)"""

@Composable private fun Note(s:String)=Text(s,Modifier.padding(horizontal=10.dp,vertical=6.dp),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
@Composable private fun Entry(s:String,ok:Boolean=true,onTap:()->Unit){
    TextButton(onClick=onTap,enabled=ok,modifier=Modifier.fillMaxWidth()){
        Text(s,Modifier.fillMaxWidth(),fontSize=16.sp)
    }
}
@Composable private fun Link(url:String,text:String){
    val handler=LocalUriHandler.current
    Entry(text){runCatching{handler.openUri(url)}}
}
@Composable private fun Connection(l:Lab,login:(Access)->Unit){
    val free=!l.working&&l.waiting==null
    val access=remember(l.authStatus,l.colabStatus,l.driveStatus){listOf(l.authStatus,l.colabStatus,l.driveStatus).filter{it.isNotBlank()}.joinToString("\n")}
    if(access.isNotBlank())SelectionContainer{Note(access)}
    if(l.status.isNotBlank()&&!access.contains(l.status)&&l.status!=l.colabStatus+"\n"+l.driveStatus)Note(l.status)
    if(l.waiting!=null)Entry("Cancelar solicitud"){l.authFailed(oauthProblem(16))}
    if(!l.authorized){
        Note("Consulta tu plan y los cuadernos permitidos. Autorizar la cuenta no inicia una máquina de Google.")
        Button({login(Access.BOTH)},Modifier.fillMaxWidth(),enabled=free){Text("Continuar con Google")}
    }else{
        Entry("Actualizar sesiones y permisos",free){l.refresh()}
        if(l.activeKernel){
            Entry(if(l.reconnecting)"Reconectando…" else "Reconectar con el kernel",!l.working&&!l.live&&!l.reconnecting){l.reconnect()}
            Entry("Gestionar kernel y archivos"){l.sheet="Entorno"}
        }
        l.account?.let{a->
            Note("Plan "+a.tier+" · "+a.machines.size+" entornos visibles")
            a.machines.forEach{m->
                if(l.recoverable(m))Entry("Recuperar mi kernel · "+m.label,!l.working){
                    l.confirm("Se intentará recuperar el último kernel de Cuaderno en esta cuenta sin repetir código. Las salidas generadas durante la desconexión pueden faltar."){l.recover(m)}
                }
                Entry(m.label+" · "+m.name.substringAfter('/').takeLast(12),!l.working&&!l.activeKernel){
                    l.confirm("¿Abrir un kernel de Python en este entorno de Google? Puede consumir cuota y memoria. Para no interferir con otros trabajos, usa una sesión de pruebas."){l.start(m)}
                }
                if(l.mayRelease(m))Entry("Liberar esta máquina",!l.working&&l.running<0){
                    l.confirm("Se perderán el estado y los archivos temporales de este entorno. Comprueba primero las copias en Drive."){l.release(m)}
                }
            }
            Entry("Nuevo entorno",!l.working&&!l.activeKernel&&a.specs.any{it.allowed}){l.sheet="Tipo de entorno"}
        }
        Entry("Desconectar esta cuenta",!l.working&&l.running<0){
            l.confirm("Se quitará el acceso de la memoria de la app. Los entornos de Google seguirán activos. El borrador se conserva en el teléfono."){l.disconnect()}
        }
        Link("https://myaccount.google.com/connections","Gestionar permisos en Google")
    }
    if(!l.activeKernel){
        if(l.authorized)Entry("Volver a autorizar Colab y Drive",free){login(Access.BOTH)}
        Note("Para aislar un problema, puedes autorizar un solo servicio. Una autorización nueva sustituye los permisos en uso en esta app.")
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedButton({login(Access.COLAB)},Modifier.weight(1f),enabled=free){Text("Solo Colab")}
            OutlinedButton({login(Access.DRIVE)},Modifier.weight(1f),enabled=free){Text("Solo Drive")}
        }
    }
    Entry("Revisar configuración de Google"){l.sheet="Registro de Google"}
    Link("https://colab.research.google.com/","Abrir Colab oficial")
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun Panels(l:Lab,login:(Access)->Unit){
    var clean by rememberSaveable{mutableStateOf(false)}
    val load=rememberLauncherForActivityResult(OpenDocument()){uri->if(uri!=null)l.open(uri)}
    val save=rememberLauncherForActivityResult(CreateDocument("application/octet-stream")){uri->if(uri!=null)l.export(uri,clean)}
    if(l.sheet.isEmpty())return
    val state=rememberModalBottomSheetState(skipPartiallyExpanded=true)
    ModalBottomSheet(onDismissRequest={l.sheet=""},sheetState=state){
        Column(Modifier.fillMaxWidth().padding(horizontal=16.dp).navigationBarsPadding().imePadding()){
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(l.sheet,Modifier.weight(1f).padding(start=8.dp),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Medium)
                TextButton({l.sheet=""}){Text("Cerrar")}
            }
            if(l.working)LinearProgressIndicator(Modifier.fillMaxWidth())
            HorizontalDivider()
            key(l.sheet){
                val i=l.selected
                val b=l.book
                val all=(0 until b.size)
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=22.dp)){
                    when(l.sheet){
                        "Menú"->{
                            for(name in listOf("Archivo","Editar","Índice","Insertar","Entorno","Google Drive","Conexión","Configuración","Privacidad y secretos"))
                                Entry(name){l.sheet=name}
                            Link("https://colab.research.google.com/","Colab en la web ↗")
                        }
                        "Archivo"->{
                            Note("Al cambiar de cuaderno se conserva un solo borrador anterior. Exporta tus archivos importantes.")
                            Entry("Nuevo cuaderno",l.editable){l.confirm("¿Reemplazar el borrador por uno nuevo?"){l.blank()}}
                            Entry("Abrir IPYNB desde el teléfono o Drive",l.running<0){
                                l.confirm("Al abrir se sustituye el borrador actual. El archivo original no cambia."){load.launch(arrayOf("*/*"))}
                            }
                            Entry("Cambiar nombre",l.editable){l.sheet="Cambiar nombre"}
                            Entry("Exportar IPYNB",l.ready){clean=false;save.launch(l.title+".ipynb")}
                            Entry("Exportar sin resultados",l.ready){clean=true;save.launch(l.title+"-limpio.ipynb")}
                            Entry("Recuperar borrador anterior",l.running<0){l.confirm("¿Intercambiar los borradores?"){l.restore()}}
                            Note(l.status)
                        }
                        "Cambiar nombre"->{
                            var name by remember{mutableStateOf(l.title)}
                            OutlinedTextField(name,{name=it.take(100)},singleLine=true,label={Text("Nombre")},modifier=Modifier.fillMaxWidth())
                            Entry("Guardar nombre"){l.rename(name);l.sheet=""}
                        }
                        "Editar"->{
                            Entry("Deshacer"){l.step(true);l.sheet=""}
                            Entry("Rehacer"){l.step(false);l.sheet=""}
                            Entry("Buscar y reemplazar"){l.sheet="Buscar y reemplazar"}
                            Entry("Borrar todas las salidas",l.editable){l.confirm("¿Quitar los resultados del borrador?"){l.action{all.forEach{b.clear(it)}};l.sheet=""}}
                        }
                        "Índice"->all.forEach{n->Entry((n+1).toString()+"   "+b.source(n).take(52).substringBefore('\n').ifEmpty{"Celda vacía"}){l.moveTo(n);l.sheet=""}}
                        "Buscar y reemplazar"->{
                            var q by remember{mutableStateOf("")};var r by remember{mutableStateOf("")}
                            OutlinedTextField(q,{q=it.take(400)},label={Text("Buscar")},singleLine=true,modifier=Modifier.fillMaxWidth())
                            OutlinedTextField(r,{r=it.take(400)},label={Text("Reemplazar por")},singleLine=true,modifier=Modifier.fillMaxWidth())
                            Entry("Siguiente",q.isNotEmpty()){l.find(q,null)}
                            Entry("Reemplazar todo",q.isNotEmpty()){l.confirm("Se modificarán todas las coincidencias sin distinguir mayúsculas y se limpiarán las salidas de esas celdas."){l.find(q,r)}}
                            Note(l.status)
                        }
                        "Insertar"->{
                            Entry("Código Python"){l.add("code")}
                            Entry("Texto Markdown"){l.add("markdown")}
                            Note("Estos fragmentos se insertan a la vista. Solo se ejecutan cuando tú lo indicas.")
                            Entry("Probar Python en el entorno"){l.add("code",hello)}
                            Entry("Comprobar RAM, CPU y disco"){l.add("code",metrics)}
                            Entry("Preparar instalación con pip"){l.add("code","# Revisa el paquete y fija una versión de confianza.\n%pip install ")}
                            Entry("Montar y comprobar Google Drive"){l.add("code",checkDrive)}
                            Note("drive.mount() puede necesitar la interfaz web de Google para consentir el acceso. No compartas tokens.")
                        }
                        "Celda"->if(i in all){
                            Note("Celda "+(i+1))
                            if(b.code(i)){
                                Entry("Autocompletar al final del código",l.live&&l.editable){l.complete(i)}
                                Entry("Ejecutar hasta aquí",l.editable){l.confirm("¿Ejecutar todas las celdas de código hasta esta?"){l.run((0..i).toList())}}
                                Entry("Ejecutar desde aquí",l.editable){l.confirm("¿Ejecutar desde esta celda hasta el final?"){l.run((i until b.size).toList())}}
                                Entry("Eliminar salida",l.editable){l.action{b.clear(i)};l.sheet=""}
                            }
                            Entry("Duplicar celda",l.editable){l.add(b.at(i).getString("cell_type"),b.source(i))}
                            Entry("Eliminar celda",l.editable){l.confirm("¿Quitar la celda "+(i+1)+"?"){l.remove(i);l.sheet=""}}
                            Note(l.status)
                        }
                        "Entorno"->{
                            Note(l.status)
                            Entry("Sesiones de Colab"){l.sheet="Conexión"}
                            Entry("Interrumpir ejecución",l.live&&l.running>=0){l.stop()}
                            Entry("Reiniciar kernel",l.live){l.confirm("Se perderán las variables en memoria. ¿Reiniciar?"){l.restart()}}
                            Entry("Explorar archivos remotos",l.live){l.browse("")}
                            Entry("Insertar prueba de recursos",l.editable){l.add("code",metrics)}
                            Entry("Cerrar kernel",l.activeKernel&&!l.working){l.confirm("Se cerrará el kernel creado aquí y se interrumpirá cualquier ejecución pendiente. La máquina puede seguir activa."){l.end()}}
                            Note(l.mountedNotice)
                        }
                        "Conexión"->Connection(l,login)
                        "Registro de Google"->{
                            Note("Si tu proyecto está en Prueba, agrega la misma cuenta que eliges en Android en Público → Usuarios de prueba → Add users. Guarda y comprueba que aparezca en la lista. No publiques la app.")
                            Link("https://console.cloud.google.com/auth/audience","Usuarios de prueba")
                            Note("El cliente OAuth debe ser de tipo Android y coincidir con la APK instalada. Puedes mantener pulsado el texto para copiarlo.")
                            val fingerprint=remember{l.identity()}
                            SelectionContainer{Note(fingerprint)}
                            Link("https://console.cloud.google.com/auth/clients","Clientes de Google")
                            Note("Comprueba las dos API en el mismo proyecto. No actives facturación.")
                            Link("https://console.cloud.google.com/apis/library/colaboratory.googleapis.com","Colab API")
                            Link("https://console.cloud.google.com/apis/library/drive.googleapis.com","Google Drive API")
                            Entry("Volver a Conexión"){l.sheet="Conexión"}
                        }
                        "Tipo de entorno"->{
                            Note("Perfiles según Google. La elegibilidad no asegura disponibilidad. La asignación puede consumir unidades. No aceptes si no quieres usar cuota.")
                            l.account?.specs?.forEach{spec->
                                Entry(spec.label,spec.allowed&&!l.working){
                                    l.confirm("¿Solicitar "+spec.label+" en tu cuenta? Puede consumir unidades de cómputo. La app no compra saldo."){l.sheet="Conexión";l.allocate(spec)}
                                }
                            }
                        }
                        "Google Drive"->{
                            Note(l.status)
                            Note("Solo se listan los cuadernos permitidos para esta app. El selector de Android permite abrir otros archivos desde Drive.")
                            Entry("Abrir con el selector de Android",l.running<0){l.confirm("¿Cambiar el borrador local por el archivo que elijas?"){load.launch(arrayOf("*/*"))}}
                            Entry(if(l.authorized)"Administrar acceso" else "Conectar con Google"){l.sheet="Conexión"}
                            Entry("Guardar una copia en Drive",l.driveOK&&l.editable&&!l.working){
                                l.confirm("Se subirá una nueva copia con código y salidas. Revisa que no contengan secretos."){l.copyDrive()}
                            }
                            l.docs?.forEach{doc->Entry(doc.name,l.editable){l.confirm("¿Abrir esta copia en el editor?"){l.loadDrive(doc)}}}
                        }
                        "Archivos remotos"->{
                            Note(l.status);Note("/"+l.dir)
                            if(l.dir.isNotEmpty())Entry("Carpeta superior"){l.browse(l.dir.substringBeforeLast('/',""))}
                            Entry("Subir una copia IPYNB",l.live&&l.editable){
                                l.confirm("El código y las salidas se copiarán al disco temporal de Google."){l.upload()}
                            }
                            l.remote?.forEach{d->Entry((if(d.folder)"▸ " else "")+d.name,l.live&&(d.folder||d.name.endsWith(".ipynb",true))){
                                if(d.folder)l.browse(d.ref) else l.confirm("¿Abrir una copia de este cuaderno?"){l.loadFile(d)}
                            }}
                        }
                        "Configuración"->{
                            Note("Tema del teléfono")
                            listOf("Sistema","Claro","Oscuro","AMOLED").forEachIndexed{n,value->
                                Entry(if(l.theme==n)"✓  "+value else value){l.theme=n;l.prefs.edit().putInt("theme",n).apply()}
                            }
                            HorizontalDivider()
                            Note("Editor · "+l.font+" sp")
                            Row {listOf(12,14,16,18,20).forEach{n->TextButton({l.font=n;l.prefs.edit().putInt("font",n).apply()}){Text(n.toString())}}}
                            Entry("Ajustar líneas · "+if(l.wrap)"Sí" else "No"){l.wrap=!l.wrap;l.prefs.edit().putBoolean("wrap",l.wrap).apply()}
                            Entry("Numerar sin ajuste · "+if(l.numbers)"Sí" else "No"){l.numbers=!l.numbers;l.prefs.edit().putBoolean("lines",l.numbers).apply()}
                            Note("Los ajustes del sitio, suscripciones y funciones avanzadas se administran en Google.")
                            Link("https://colab.research.google.com/","Abrir Colab web ↗")
                        }
                        "Sugerencias"->l.matches.forEach{match->Entry(match){l.applySuggestion(match)}}
                        "Privacidad y secretos"->{
                            Note("El código, los archivos y las salidas pueden contener datos sensibles. El borrador y su copia anterior se guardan en el espacio privado de Android. Nunca escribas contraseñas o tokens en una celda.")
                            Note("Usa el panel de secretos oficial en Colab web. Cuaderno no importa el almacén de Google ni responde automáticamente a solicitudes de secretos. Los resultados HTML y JavaScript se conservan sin ejecutarlos aquí.")
                            Link("https://colab.research.google.com/","Ir al sitio oficial")
                        }
                    }
                }
            }
        }
    }
}
