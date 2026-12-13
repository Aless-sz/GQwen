"""Notebook execution in the private kernel. No automatic execution on import."""
import ast
import contextlib
import traceback
import reprlib

_scope = {"__name__": "__main__"}
_LIMIT = 30000

class Sink:
    encoding = "utf-8"
    def __init__(self):
        self.parts = []
        self.left = _LIMIT
        self.cut = False

    def write(self, text):
        text = str(text)
        if self.left and text:
            self.parts.append(text[:self.left])
            self.left -= len(self.parts[-1])
        if not self.left:
            self.cut = True
        return len(text)

    def flush(self):
        pass

    def value(self):
        return "".join(self.parts) + ("\n[Salida recortada]" if self.cut else "")

def run_cell(code):
    buf = Sink()
    rc = "0"
    with contextlib.redirect_stdout(buf), contextlib.redirect_stderr(buf):
        try:
            tree = ast.parse(code, filename="<celda>")
            tail = tree.body.pop() if tree.body and isinstance(tree.body[-1], ast.Expr) else None
            exec(compile(tree, "<celda>", "exec"), _scope)
            if tail is not None:
                value = eval(compile(ast.Expression(tail.value), "<celda>", "eval"), _scope)
                if value is not None:
                    _scope["_"] = value
                    print(reprlib.repr(value))
        except BaseException as exc:
            rc = "1"
            traceback.print_exception(type(exc), exc, exc.__traceback__.tb_next, limit=8, file=buf)
    return rc + buf.value()
