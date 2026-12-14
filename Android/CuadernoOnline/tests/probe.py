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
    print(sh('am','start','-W','-n',package+'/com.alesssz.cuaderno.online.MainActivity'))
    time.sleep(1.5)
def main():
    pkg="com.alesssz.cuaderno.online.v2.test"
    start(pkg)
    find("Conectar");photo('01-editor')
    tap("Código 1");sh("input","text","x=347*29");time.sleep(1.2);find("x=347*29");photo("02-python")
    back();find("Copiar código");tap("Copiar código");find("Copiado");photo("11-iconos-celda")
    tap("Opciones de celda 1");find("Ejecutar celda");find("Insertar código arriba");photo("12-menu-celda");back()
    tap("Eliminar celda 1");find("Confirmar");tap("Cancelar");find("x=347*29")
    tap("Ejecutar celda 1");find("Continuar con Google");photo("03-sin-conexion")
    find("Solo Colab");find("Solo Drive");tap("Revisar configuración de Google")
    find("Usuarios de prueba");find("Clientes de Google");photo("10-identidad-pruebas")
    tap("Cerrar");tap("+ Texto");find("Texto 2")
    tap("Texto 2");sh("input","text","Nota");time.sleep(1.2);find("Nota");back();photo("04-nota")
    tap("Configuración");find("AMOLED");tap("AMOLED");photo("05-configuracion")
    tap("Cerrar");start(pkg);find("x=347*29");find("Nota");photo("06-recuperado")
    tap("Menú");find("Archivo");find("Cerrar menú lateral");photo("07-menu")
    tap("Archivo");find("Exportar IPYNB");photo("08-archivo")
    tap("Cerrar");tap("Archivos de Drive");find("Conectar con Google");photo("09-drive")
    print("PASS Android 16 Compose keyboard, disabled execution before OAuth, Android lifecycle and IPYNB menu")
if __name__=='__main__':main()
