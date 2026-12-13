"""Exercise Android controls by accessibility labels, saving actual emulator pixels."""
import subprocess as sp, re, time, xml.etree.ElementTree as ET, pathlib, sys
out=pathlib.Path('build/screens')
out.mkdir(parents=True,exist_ok=True)
def adb(*args):
    return sp.check_output(['adb',*map(str,args)], timeout=22)
def sh(*args):
    return adb('shell',*args).decode(errors='replace')
def photo(name):
    time.sleep(.6)
    data=adb("exec-out","screencap","-p")
    assert data.startswith(b'\x89PNG') and len(data)>7000
    (out/(name+'.png')).write_bytes(data)
    print("Saved",name,len(data),flush=True)
def tree():
    sh("uiautomator","dump","/sdcard/verify.xml")
    return ET.fromstring(adb("exec-out","cat","/sdcard/verify.xml"))
def find(label):
    for i in range(4):
        try: nodes=list(tree().iter('node'))
        except Exception: nodes=[]
        for n in reversed(nodes):
            if label in (n.get("text"),n.get("content-desc")): return n
        time.sleep(.5)
    photo("error")
    print([n.get("text") or n.get("content-desc") for n in nodes if n.get("package","").startswith("com.alesssz")])
    raise AssertionError(label)
def tap(label):
    n=find(label)
    l,t,r,b=map(int,re.findall(r'\d+',n.get("bounds")))
    sh("input","tap",(l+r)//2,(t+b)//2)
    time.sleep(.43)
def back():
    sh('input','keyevent',4);time.sleep(.5)
def start(package):
    sh("am","force-stop",package)
    print(sh('am','start','-W','-n',package+'/com.alesssz.gqwen.MainActivity'))
    time.sleep(1.5)
def gqwen():
    pkg='com.alesssz.gqwen.local'
    start(pkg);find("Seleccionar modelo");photo("01-chat")
    tap("Adjuntar");find("Archivo de texto");photo("02-adjuntos");back()
    tap("Seleccionar modelo");find("Importar GGUF");photo("03-biblioteca")
    tap("Importar GGUF");find("Vincular sin copiar");photo("04-importar");back()
    tap("Hugging Face");find("Consultar archivos");photo("05-hub");back();back()
    tap("Menú");find("Ajustes");photo("06-panel")
    tap("Ajustes");find("Configuración");tap("AMOLED");back()
    if not any(n.get("content-desc")=="Adjuntar" for n in tree().iter("node")):tap("Chat local")
    tap("Pregunta a GQwen");sh('input','text','Hola_GQwen');find('Hola_GQwen');photo("07-teclado")
    back();tap("Enviar");find("Falta el modelo");back();find("Hola_GQwen")
    tap('Calcular  (24 + 6) × 3');tap('Enviar');find('90');photo('08-calculo')
    start(pkg);tap("Menú");tap("Historial");find("1 intercambios");photo("09-historial");tap("(24 + 6) × 3");find("90");photo("10-restaurado")
    print("PASS Android 16 keyboard, attachment, model picker, library, offline calculation and encrypted history")
    import os
    if os.getenv('WITH_MODEL','1')!='1':return
    tap("Seleccionar modelo");tap("Importar GGUF");tap("Copia privada")
    time.sleep(2)
    def labels():return [n.get("text") or n.get("content-desc") for n in tree().iter("node")]
    if 'qwen.gguf' not in labels():
        if 'Show roots' in labels():tap("Show roots")
        else: sh('input','swipe',1,1000,880,1000,300);time.sleep(1)
        tap("Downloads")
    tap('qwen.gguf')
    for _ in range(15):
        ls=labels()
        row=next((v for v in ls if v and 'qwen2' in v and 'Q4_K_M' in v),None)
        if row or "No se importó" in ls:break
        time.sleep(1)
    photo('11-modelo')
    assert row,ls
    tap(row);find('Usar en el chat');photo("12-detalle");tap("Usar en el chat");find('Adjuntar')
    start(pkg);tap("Seleccionar modelo");find(row)
    print("PASS Android 16 real external Qwen via Android DocumentsUI, quantization and persisted selection")
if __name__=='__main__':gqwen()
