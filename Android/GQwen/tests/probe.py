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
    print(sh('am','start','-W','-n',package+'/.MainActivity'))
    time.sleep(1.5)
def gqwen():
    pkg='com.alesssz.gqwen'
    start(pkg);find('Chat local');photo('01-inicio')
    tap('Menú');find('Ajustes');photo('02-menu')
    tap('Ajustes');find('Configuración');photo('03-ajustes')
    back();find('Ajustes');back()
    tap('Chat local');find('Adjuntar');photo('04-chat')
    tap('Adjuntar');find('Archivo de texto');photo('05-adjuntos');back()
    tap('Calcular  (24 + 6) × 3');tap('Enviar');find('90');photo('06-calculo')
    back();tap('Modelos');find('Gemma 4 E4B');photo('07-modelos');back()
    start(pkg);tap('Menú');tap('Historial');tap('(24 + 6) × 3');find('90')
    print('PASS cold start, navigation, attachment dialog, calculation, persisted chat')
if __name__=='__main__':gqwen()
