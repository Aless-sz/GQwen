"""One more real Android test. Use only a clean virtual phone and synthetic input."""
from probe import adb, sh, start, find, tap, photo, back, tree
import time

def type_text(value):
    sh("input","text",value)
    time.sleep(.45)
    assert any(n.get("class")=="android.widget.EditText" and n.get("text")==value for n in tree().iter("node"))
    assert "mInputShown=true" in sh("dumpsys","input_method"), "keyboard did not open"

assert sh('getprop','ro.build.version.sdk').strip()=='36'
pkg='com.alesssz.cuaderno'
start(pkg)
tap("＋ Código")
find("Guardar celda");type_text("12345")
photo("08-edicion")
tap("Guardar celda");find('12345')
tap("Ejecutar celda 2");find("▾  Salida")
assert sum(n.get("text")=="12345" for n in tree().iter("node"))>=2
photo("09-ejecucion")
start(pkg);find("▾  Salida")
assert sum(n.get("text")=="12345" for n in tree().iter("node"))>=2
print("PASS Android 16: IME input, edited code, CPython output and cold start")
