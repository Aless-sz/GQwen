from probe import *
pkg = 'com.alesssz.gqwen.local'
start(pkg)
def labels():
    return [n.get("text") or n.get("content-desc") for n in tree().iter('node')]
tap("Seleccionar modelo");tap("Importar GGUF");tap("Copia privada")
time.sleep(2)
if 'qwen.gguf' not in labels():
    if 'Show roots' in labels():tap("Show roots")
    else:sh("input","swipe",1,1000,880,1000,300);time.sleep(1)
    tap("Downloads")
tap("qwen.gguf")
for _ in range(20):
    ls=labels()
    row=next((v for v in ls if v and "qwen2" in v and "Q4_K_M" in v),None)
    if row or "No se importó" in ls:break
    time.sleep(1)
photo("01-qwen")
assert row,ls
tap(row);tap("Usar en el chat")
tap("Pregunta a GQwen");sh("input","text","What%sis%sthe%scapital%sof%sFrance%sAnswer%swith%sone%sword")
back();tap("Enviar");photo("02-computo")
for _ in range(45):
    ls=labels()
    if "Copiar respuesta" in ls:break
    time.sleep(1)
photo("03-inferencia")
print(ls)
assert "Copiar respuesta" in ls and any(t and 'tok/s' in t for t in ls),ls
assert any(t and 'paris' in t.lower() for t in ls),ls
print("PASS native Qwen via Android 16 isolated service and read-only descriptor, CPU x86_64")
