"""One more real Android test. Use only a clean virtual phone and synthetic input."""
from probe import adb, sh, start, find, tap, photo, back, tree
import time

def type_text(value):
    sh("input","text",value)
    time.sleep(.45)
    assert any(n.get("class")=="android.widget.EditText" and n.get("text")==value for n in tree().iter("node"))
    assert "mInputShown=true" in sh("dumpsys","input_method"), "keyboard did not open"

assert sh('getprop','ro.build.version.sdk').strip()=='36'
pkg='com.alesssz.gqwen'
start(pkg)
tap("Menú");tap("Ajustes");tap("AMOLED");find("Configuración");back()
tap("Chat local");tap("Pregunta a GQwen")
type_text("Hola_GQwen")
photo("08-teclado")
back();tap("Enviar");find("Falta el modelo")
photo("09-sin-modelo")
back();find("Hola_GQwen")
print("PASS Android 16: theme, IME input, missing model, unsent text retained")
