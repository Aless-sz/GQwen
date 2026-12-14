package com.alesssz.cuaderno.online

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

private val lex=Regex("""#[^\n]*|"[^"\n]*"|'[^'\n]*'|\b(?:def|async|await|from|as|import|print|while|with|for|in|if|elif|else|return|True|False|None|try|except|class|yield|raise|pass|not|is|and|or|lambda|\d+)\b""")
internal class PythonColors(private val light:Boolean):VisualTransformation {
    override fun filter(text:AnnotatedString):TransformedText{
        if(text.length>60000)return TransformedText(text,OffsetMapping.Identity)
        val b=AnnotatedString.Builder(text)
        for(hit in lex.findAll(text.text).take(4000)){
            val c=when(hit.value.first()){
                '#'->if(light)0xff66705d else 0xff9ab295
                '"','\''->if(light)0xffb32e1b else 0xfff4a787
                in '0'..'9'->if(light)0xff007145 else 0xff7bdec4
                else->if(light)0xff5942ad else 0xffcbb0ff
            }
            b.addStyle(SpanStyle(color=Color(c)),hit.range.first,hit.range.last+1)
        }
        return TransformedText(b.toAnnotatedString(),OffsetMapping.Identity)
    }
}
@Composable
private fun Results(out:Out) {
    if(out.text.isNotEmpty()){
        SelectionContainer{
            Text(out.text,Modifier.horizontalScroll(rememberScrollState()).padding(4.dp),
                color=if(out.error)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                fontFamily=FontFamily.Monospace,fontSize=13.sp,lineHeight=18.sp)
        }
    }
    if(out.image.isNotEmpty()){
        val image by produceState<ImageBitmap?>(null,out.image){
            value=withContext(Dispatchers.Default){runCatching{
                val data=Base64.decode(out.image,Base64.DEFAULT)
                val opt=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                BitmapFactory.decodeByteArray(data,0,data.size,opt)
                require(opt.outHeight in 1..20000 && opt.outWidth in 1..20000)
                opt.inJustDecodeBounds=false
                while(opt.outHeight/opt.inSampleSize.coerceAtLeast(1)>1800||opt.outWidth/opt.inSampleSize.coerceAtLeast(1)>1800)opt.inSampleSize=opt.inSampleSize.coerceAtLeast(1)*2
                BitmapFactory.decodeByteArray(data,0,data.size,opt)?.asImageBitmap()
            }.getOrNull()}
        }
        image?.let{ Image(it,"Imagen de salida",Modifier.fillMaxWidth().heightIn(max=520.dp)) }
    }
}
/** Two overlapping outlined sheets, without an extra icon dependency. */
@Composable
private fun CopyGlyph(label:String,enabled:Boolean=true){
    val color=LocalContentColor.current.copy(alpha=if(enabled)1f else 0.38f)
    Canvas(Modifier.size(20.dp).semantics{contentDescription=label}){
        val unit=size.width/24f
        val rear=Path().apply{
            moveTo(5f*unit,17f*unit);lineTo(3f*unit,17f*unit)
            quadraticBezierTo(2f*unit,17f*unit,2f*unit,15f*unit)
            lineTo(2f*unit,4f*unit);quadraticBezierTo(2f*unit,2f*unit,4f*unit,2f*unit)
            lineTo(15f*unit,2f*unit);quadraticBezierTo(17f*unit,2f*unit,17f*unit,4f*unit)
            lineTo(17f*unit,5f*unit)
        }
        val stroke=androidx.compose.ui.graphics.drawscope.Stroke(width=1.65f*unit,cap=StrokeCap.Round,join=StrokeJoin.Round)
        drawPath(rear,color,style=stroke)
        drawRoundRect(color,topLeft=androidx.compose.ui.geometry.Offset(7f*unit,7f*unit),
            size=androidx.compose.ui.geometry.Size(15f*unit,15f*unit),
            cornerRadius=androidx.compose.ui.geometry.CornerRadius(2.5f*unit),style=stroke)
    }
}

@Composable
private fun Cell(lab:Lab,i:Int,light:Boolean){
    val b=lab.book
    val current=lab.selected==i
    val source=remember(b,i,lab.version){b.source(i)}
    val code=b.code(i)
    val color=MaterialTheme.colorScheme
    val edge by animateColorAsState(if(current)color.primary else color.outlineVariant,label="Borde")
    var preview by remember(b,i){mutableStateOf(false)}
    var menu by remember(b,i){mutableStateOf(false)}
    var codeVisible by remember(b,i){mutableStateOf(true)}
    var outputVisible by remember(b,i){mutableStateOf(true)}
    val lexer=remember(light){PythonColors(light)}
    val context=LocalContext.current
    fun copyText(value:String){
        if(value.isEmpty())return
        if(value.toByteArray(Charsets.UTF_8).size>400*1024){
            lab.status="Salida demasiado grande. Exporta el cuaderno para conservarla completa."
            return
        }
        try{
            val clip=android.content.ClipData.newPlainText("Cuaderno",value)
            if(android.os.Build.VERSION.SDK_INT>=33){
                clip.description.extras=android.os.PersistableBundle().apply{
                    putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE,true)
                }
            }
            requireNotNull(context.getSystemService(android.content.ClipboardManager::class.java)).setPrimaryClip(clip)
            lab.status="Copiado"
        }catch(e:Exception){lab.status="No se pudo copiar el texto."}
    }
    fun insertHere(type:String,above:Boolean){
        lab.action{
            val index=if(above)i else i+1
            b.insert(index,type);lab.moveTo(index)
        }
    }
    fun confirmDelete(){
        lab.confirm("¿Eliminar la celda "+(i+1)+" del borrador?"){lab.remove(i)}
    }
    val style=TextStyle(fontFamily=if(code)FontFamily.Monospace else FontFamily.SansSerif,
        color=color.onSurface,fontSize=lab.font.sp,lineHeight=(lab.font+7).sp)
    Surface(shape=RoundedCornerShape(19.dp),color=color.surfaceContainer,
        border=BorderStroke(1.dp,edge),modifier=Modifier.fillMaxWidth().animateContentSize()){
        Column {
            Row(Modifier.fillMaxWidth().padding(start=3.dp,end=2.dp),verticalAlignment=Alignment.CenterVertically){
                if(code){
                    IconButton(onClick={if(lab.running==i)lab.stop() else lab.run(listOf(i))},enabled=lab.running<0||lab.running==i){
                        if(lab.running==i)Box(Modifier.size(15.dp).clip(RoundedCornerShape(2.dp)).background(color.error).semantics{contentDescription="Interrumpir celda "+(i+1)})
                        else Icon(Icons.Default.PlayArrow,"Ejecutar celda "+(i+1),Modifier.clip(CircleShape).background(color.primary).padding(3.dp).size(20.dp),tint=color.onPrimary)
                    }
                } else IconButton(onClick={preview=!preview}){Icon(if(preview)Icons.Default.Edit else Icons.Default.Check,if(preview)"Editar texto" else "Vista de texto")}
                Text(if(code)"[ "+b.at(i).optInt("execution_count",-1).let{if(it<0)" " else it.toString()}+" ]" else "Texto",
                    Modifier.weight(1f).clickable{lab.selected=i},fontFamily=FontFamily.Monospace,color=color.onSurfaceVariant,fontSize=13.sp,maxLines=1)
                IconButton({copyText(source)},enabled=source.isNotEmpty()){CopyGlyph(if(code)"Copiar código" else "Copiar texto",source.isNotEmpty())}
                if(i>0)IconButton({lab.shift(i,-1)},enabled=lab.editable){Icon(Icons.Default.KeyboardArrowUp,"Subir celda",Modifier.size(20.dp))}
                if(i+1<b.size)IconButton({lab.shift(i,1)},enabled=lab.editable){Icon(Icons.Default.KeyboardArrowDown,"Bajar celda",Modifier.size(20.dp))}
                IconButton(::confirmDelete,enabled=lab.editable){Icon(Icons.Default.Delete,"Eliminar celda "+(i+1),Modifier.size(20.dp))}
                Box{
                    IconButton({lab.selected=i;menu=true}){Icon(Icons.Default.MoreVert,"Opciones de celda "+(i+1),Modifier.size(20.dp))}
                    DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                        if(code){
                            DropdownMenuItem(text={Text("Ejecutar celda")},enabled=lab.editable,onClick={menu=false;lab.run(listOf(i))})
                            DropdownMenuItem(text={Text("Ejecutar hasta aquí")},enabled=lab.editable,onClick={
                                menu=false;lab.confirm("¿Ejecutar todas las celdas de código hasta esta?"){lab.run((0..i).toList())}
                            })
                            DropdownMenuItem(text={Text("Ejecutar desde aquí")},enabled=lab.editable,onClick={
                                menu=false;lab.confirm("¿Ejecutar desde esta celda hasta el final?"){lab.run((i until b.size).toList())}
                            })
                            HorizontalDivider()
                        }
                        DropdownMenuItem(text={Text("Insertar código arriba")},enabled=lab.editable,onClick={menu=false;insertHere("code",true)})
                        DropdownMenuItem(text={Text("Insertar código abajo")},enabled=lab.editable,onClick={menu=false;insertHere("code",false)})
                        DropdownMenuItem(text={Text("Insertar texto arriba")},enabled=lab.editable,onClick={menu=false;insertHere("markdown",true)})
                        DropdownMenuItem(text={Text("Insertar texto abajo")},enabled=lab.editable,onClick={menu=false;insertHere("markdown",false)})
                        DropdownMenuItem(text={Text("Duplicar celda")},enabled=lab.editable,onClick={
                            menu=false;lab.action{b.insert(i+1,b.at(i).getString("cell_type"),source);lab.moveTo(i+1)}
                        })
                        HorizontalDivider()
                        DropdownMenuItem(text={Text(if(codeVisible)"Ocultar contenido" else "Mostrar contenido")},onClick={menu=false;codeVisible=!codeVisible})
                        if(code){
                            DropdownMenuItem(text={Text(if(outputVisible)"Ocultar salida" else "Mostrar salida")},onClick={menu=false;outputVisible=!outputVisible})
                            DropdownMenuItem(text={Text("Eliminar salida")},enabled=lab.editable,onClick={
                                menu=false;lab.confirm("¿Eliminar únicamente la salida de esta celda?"){lab.action{b.clear(i)}}
                            })
                            DropdownMenuItem(text={Text("Autocompletar código")},enabled=lab.live&&lab.editable,onClick={menu=false;lab.complete(i)})
                        }
                        HorizontalDivider()
                        DropdownMenuItem(text={Text("Eliminar celda")},enabled=lab.editable,onClick={menu=false;confirmDelete()})
                    }
                }
            }
            if(!codeVisible){
                Spacer(Modifier.height(4.dp))
            }else if(preview&&!code){
                Column(Modifier.padding(horizontal=16.dp,vertical=10.dp).clickable{preview=false}){
                    source.lines().take(400).forEach{line->
                        val count = line.takeWhile{it=='#'}.length
                        val heading=count in 1..6 && line.getOrNull(count)==' '
                        Text(if(heading)line.drop(count+1) else line.removePrefix("- ").let{if(it==line)it else "• "+it},
                            style=if(heading)MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium)
                    }
                }
            }else {
                Row(Modifier.fillMaxWidth().padding(start=12.dp,end=12.dp,bottom=15.dp)){
                    if(lab.numbers&&code&&!lab.wrap&&source.length<100000)
                        Text((1..source.count{it=='\n'}+1).joinToString("\n"),style=style.copy(color=color.outline),modifier=Modifier.padding(end=12.dp))
                    Box(Modifier.weight(1f).then(if(!lab.wrap)Modifier.horizontalScroll(rememberScrollState()) else Modifier)){
                        BasicTextField(source,{lab.update(i,it)},readOnly=!lab.editable,
                            modifier=Modifier.fillMaxWidth().widthIn(min=190.dp).heightIn(min=60.dp,max=430.dp)
                                .onFocusChanged{if(it.isFocused)lab.selected=i}
                                .semantics{contentDescription=(if(code)"Código " else "Texto ")+(i+1)},
                            cursorBrush=SolidColor(color.primary),textStyle=style,
                            visualTransformation=if(code)lexer else VisualTransformation.None,
                            decorationBox={inner->
                                Box{if(source.isEmpty())Text(if(code)"Escribe código Python…" else "Escribe texto o Markdown…",style=style.copy(color=color.outline));inner()}
                            })
                    }
                }
            }
            val outs=remember(b,i,lab.version){if(code)b.out(i) else emptyList()}
            if(outs.isNotEmpty()){
                HorizontalDivider(color=color.outlineVariant)
                Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically){
                    IconButton({outputVisible=!outputVisible}){
                        Icon(if(outputVisible)Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            if(outputVisible)"Ocultar salida" else "Mostrar salida",Modifier.size(20.dp))
                    }
                    IconButton({copyText(b.outputText(i))}){CopyGlyph("Copiar salida")}
                }
                if(outputVisible)Column(Modifier.fillMaxWidth().heightIn(max=520.dp).verticalScroll(rememberScrollState()).padding(10.dp)){
                    outs.forEach{ Results(it) }
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NavigationPanel(lab:Lab,close:()->Unit,select:(String)->Unit){
    val colors=MaterialTheme.colorScheme
    ModalDrawerSheet(
        modifier=Modifier.widthIn(max=320.dp),
        drawerContainerColor=colors.surface,
        drawerShape=RoundedCornerShape(topEnd=24.dp,bottomEnd=24.dp)
    ){
        Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal=12.dp)){
            Row(Modifier.fillMaxWidth().padding(top=12.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically){
                Text("co",color=colors.primary,fontWeight=FontWeight.Black,fontSize=32.sp,letterSpacing=(-2).sp)
                Column(Modifier.weight(1f).padding(start=12.dp)){
                    Text("Cuaderno",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
                    Text("Online · 0.2.2",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                }
                IconButton(close){Icon(Icons.Default.Close,"Cerrar menú lateral")}
            }
            Surface(shape=RoundedCornerShape(16.dp),color=colors.surfaceContainer,modifier=Modifier.fillMaxWidth()){
                Column(Modifier.padding(14.dp)){
                    Text(lab.title,maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Medium)
                    Text(lab.saving,style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(when{
                        lab.live->"En línea · Colab"
                        lab.reconnecting->"Reconectando…"
                        lab.activeKernel->"Kernel sin canal"
                        lab.colabOK->"Cuenta vinculada"
                        else->"Sin conexión"
                    },style=MaterialTheme.typography.labelMedium,color=colors.primary)
                    lab.account?.let{Text("Plan "+it.tier+" · "+it.machines.size+" entornos",style=MaterialTheme.typography.bodySmall)}
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("CUADERNO",Modifier.padding(start=12.dp,bottom=4.dp),style=MaterialTheme.typography.labelMedium,color=colors.onSurfaceVariant)
            listOf("Archivo" to Icons.Default.List,"Editar" to Icons.Default.Edit,"Índice" to Icons.Default.Menu,"Insertar" to Icons.Default.Add).forEach{(name,icon)->
                NavigationDrawerItem(label={Text(name)},selected=false,onClick={select(name)},icon={Icon(icon,null)})
            }
            HorizontalDivider(Modifier.padding(vertical=8.dp))
            Text("SERVICIOS",Modifier.padding(start=12.dp,bottom=4.dp),style=MaterialTheme.typography.labelMedium,color=colors.onSurfaceVariant)
            listOf("Conexión" to Icons.Default.Refresh,"Entorno" to Icons.Default.Info,"Google Drive" to Icons.Default.List).forEach{(name,icon)->
                NavigationDrawerItem(label={Text(name)},selected=false,onClick={select(name)},icon={Icon(icon,null)})
            }
            HorizontalDivider(Modifier.padding(vertical=8.dp))
            Text("PREFERENCIAS",Modifier.padding(start=12.dp,bottom=4.dp),style=MaterialTheme.typography.labelMedium,color=colors.onSurfaceVariant)
            NavigationDrawerItem(label={Text("Configuración")},selected=false,onClick={select("Configuración")},icon={Icon(Icons.Default.Settings,null)})
            NavigationDrawerItem(label={Text("Privacidad y secretos")},selected=false,onClick={select("Privacidad y secretos")},icon={Icon(Icons.Default.Lock,null)})
            Spacer(Modifier.height(12.dp))
            val uri=LocalUriHandler.current
            TextButton({close();runCatching{uri.openUri("https://colab.research.google.com/")}},Modifier.fillMaxWidth()){Text("Abrir Colab oficial")}
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotebookScreen(lab:Lab,login:(Access)->Unit){
    val light=lab.theme==1||(lab.theme==0&&!isSystemInDarkTheme())
    val black=lab.theme==3
    val palette=if(light)lightColorScheme(primary=Color(0xff874e00),background=Color(0xfffaf9f7),surfaceContainer=Color.White)
    else darkColorScheme(primary=Color(0xffffbe5e),onPrimary=Color(0xff392300),
        background=if(black)Color.Black else Color(0xff121315),surface=if(black)Color.Black else Color(0xff191a1d),
        surfaceContainer=if(black)Color(0xff080808) else Color(0xff202124),onSurface=Color(0xffe8eaed),outlineVariant=Color(0xff3b3d42))
    MaterialTheme(colorScheme=palette){
        val list=rememberLazyListState()
        val focus=LocalFocusManager.current
        val drawer=rememberDrawerState(DrawerValue.Closed)
        val scope=rememberCoroutineScope()
        LaunchedEffect(lab.scroll){if(lab.scroll>0&&lab.selected<lab.book.size)list.animateScrollToItem(lab.selected)}
        ModalNavigationDrawer(drawerState=drawer,gesturesEnabled=drawer.isOpen,drawerContent={
            NavigationPanel(lab,close={scope.launch{drawer.close()}},select={name->
                scope.launch{drawer.close();lab.sheet=name}
            })
        }){
        Surface(color=palette.background,modifier=Modifier.fillMaxSize()){
            Column(Modifier.safeDrawingPadding().imePadding()){
                Row(Modifier.padding(horizontal=4.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                    IconButton({focus.clearFocus();scope.launch{drawer.open()}}){Icon(Icons.Default.Menu,"Menú")}
                    Text("co",color=palette.primary,fontWeight=FontWeight.Black,fontSize=25.sp,letterSpacing=(-2).sp)
                    Column(Modifier.weight(1f).clickable{lab.sheet="Cambiar nombre"}.padding(horizontal=10.dp)){
                        Text(lab.title,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.SemiBold)
                        Text(lab.saving,fontSize=11.sp,color=palette.onSurfaceVariant,lineHeight=14.sp)
                    }
                    TextButton({if(lab.activeKernel&&!lab.live&&!lab.reconnecting)lab.reconnect() else lab.sheet="Conexión"}){
                        Text(when {lab.live->"En línea";lab.reconnecting->"Reconectando";lab.activeKernel->"Reconectar";lab.colabOK->"Entornos";lab.driveOK->"Drive";lab.authorized->"Revisar";else->"Conectar"},color=if(lab.live&&!light)Color(0xff80d6aa) else palette.primary)
                    }
                    IconButton({lab.sheet="Configuración"}){Icon(Icons.Default.Settings,"Configuración")}
                }
                Row(Modifier.fillMaxWidth().background(palette.surfaceContainer).horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically){
                    TextButton({lab.add("code")},enabled=lab.editable){Text("+ Código")}
                    TextButton({lab.add("markdown")},enabled=lab.editable){Text("+ Texto")}
                    TextButton({
                        if(lab.running>=0)lab.stop()
                        else if(!lab.live)lab.run(emptyList())
                        else lab.confirm("¿Ejecutar todas las celdas de código en Google? Revisa el cuaderno antes de continuar."){lab.run((0 until lab.book.size).toList())}
                    }){Text(if(lab.running<0)"▶ Todo" else "■ Detener")}
                    IconButton({lab.step(true)},enabled=lab.editable){Text("↶",fontSize=24.sp,modifier=Modifier.semantics{contentDescription="Deshacer"})}
                    IconButton({lab.step(false)},enabled=lab.editable){Text("↷",fontSize=24.sp,modifier=Modifier.semantics{contentDescription="Rehacer"})}
                    IconButton({lab.sheet="Buscar y reemplazar"}){Icon(Icons.Default.Search,"Buscar")}
                }
                if(lab.working||lab.running>=0)LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(state=list,modifier=Modifier.weight(1f),contentPadding=PaddingValues(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                    val count=lab.version.let{lab.book.size}
                    items(count){i->Cell(lab,i,light)}
                    item {
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center){
                            OutlinedButton({lab.sheet="Insertar"},enabled=lab.editable){Text("Insertar celda")}
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(start=14.dp,end=5.dp),verticalAlignment=Alignment.CenterVertically){
                    Text(lab.status,Modifier.weight(1f).clickable{lab.sheet="Conexión"},maxLines=2,overflow=TextOverflow.Ellipsis,
                        fontSize=12.sp,lineHeight=16.sp,color=palette.onSurfaceVariant)
                    IconButton({lab.sheet="Google Drive"}){Icon(Icons.Default.List,"Archivos de Drive")}
                    IconButton({lab.sheet="Entorno"}){Icon(Icons.Default.MoreVert,"Entorno")}
                }
            }
        }
        }
        Panels(lab,login)
        if(lab.question.isNotEmpty()){
            AlertDialog(onDismissRequest={lab.closeQuestion(false)},title={Text("Confirmar")},text={Text(lab.question)},
                confirmButton={TextButton({lab.closeQuestion(true)}){Text("Continuar")}},
                dismissButton={TextButton({lab.closeQuestion(false)}){Text("Cancelar")}})
        }
        LaunchedEffect(lab.sheet){if(lab.sheet.isNotEmpty())focus.clearFocus()}
    }
}
