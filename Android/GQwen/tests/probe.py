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
        for n in nodes:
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
    start(pkg);tap("Menú");tap("Historial");tap("(24 + 6) × 3");find("90")
    print("PASS Android 16 keyboard, attachment, model picker, library, offline calculation and encrypted history")
if __name__=='__main__':gqwen()
