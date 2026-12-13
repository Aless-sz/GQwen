// Isolated Android service. The only executable search paths belong to the installed APK.
#define PY_SSIZE_T_CLEAN
#include <Python.h>
#include <jni.h>
#include <stdio.h>
#include <string.h>
#include <sys/resource.h>

static PyObject *run_cell;
static int boot(const char *apk,const char *native) {
    char path[4096];
    if (snprintf(path,sizeof(path),"%s/assets/py",apk) >= sizeof(path)) return -1;
    PyConfig cfg;
    PyConfig_InitIsolatedConfig(&cfg);
    cfg.write_bytecode=0;
    cfg.site_import=0;
    cfg.use_environment=0;
    cfg.install_signal_handlers=0;
    cfg.module_search_paths_set=1;
    PyStatus status=PyConfig_SetBytesString(&cfg,&cfg.program_name,"python");
    wchar_t *search=Py_DecodeLocale(path,NULL);
    if (!search) {PyConfig_Clear(&cfg);return -1;}
    if (!PyStatus_Exception(status)) status=PyWideStringList_Append(&cfg.module_search_paths,search);
    PyMem_RawFree(search);
    if (!PyStatus_Exception(status)) status=Py_InitializeFromConfig(&cfg);
    PyConfig_Clear(&cfg);
    if (PyStatus_Exception(status)) return -2;
    PyObject *d=PyUnicode_DecodeFSDefault(native);
    if (!d || PySys_SetObject("_private_lib",d)<0) return -3;
    Py_DECREF(d);
    if(PyRun_SimpleString(
        "import sys, _frozen_importlib_external as _imp_ext\n"
        "class _AndroidExtensions:\n"
        " @staticmethod\n"
        " def find_spec(fullname, path=None, target=None):\n"
        "  name=fullname.split('.')[-1]\n"
        "  if not name.isidentifier(): return None\n"
        "  p=sys._private_lib+'/libpy_'+name+'.so'\n"
        "  try: _imp_ext._os.stat(p)\n"
        "  except OSError: return None\n"
        "  return _imp_ext.spec_from_file_location(fullname, p, loader=_imp_ext.ExtensionFileLoader(fullname,p))\n"
        "sys.meta_path.append(_AndroidExtensions)\n")!=0) return -4;
    PyObject *m=PyImport_ImportModule("_notebook");
    if(!m) return -5;
    run_cell=PyObject_GetAttrString(m,"run_cell");
    Py_DECREF(m);
    return run_cell?0:-6;
}
JNIEXPORT jint JNICALL Java_com_alesssz_cuaderno_Kernel_init(JNIEnv *env,jclass c,jstring apk,jstring native) {
    const char *a=(*env)->GetStringUTFChars(env,apk,NULL), *n=(*env)->GetStringUTFChars(env,native,NULL);
    if(!a || !n)return -1;
    int rc=boot(a,n);
    (*env)->ReleaseStringUTFChars(env,apk,a);(*env)->ReleaseStringUTFChars(env,native,n);
    return rc;
}
JNIEXPORT jbyteArray JNICALL Java_com_alesssz_cuaderno_Kernel_run(JNIEnv *env,jclass c,jbyteArray code) {
    jsize count=(*env)->GetArrayLength(env,code);
    if(!run_cell || count>240000)return NULL;
    jbyte *bytes=(*env)->GetByteArrayElements(env,code,NULL);
    if(!bytes)return NULL;
    PyObject *source=PyUnicode_DecodeUTF8((const char *)bytes,count,"strict");
    (*env)->ReleaseByteArrayElements(env,code,bytes,JNI_ABORT);
    if(!source){PyErr_Clear();return NULL;}
    PyObject *res=PyObject_CallOneArg(run_cell,source);Py_DECREF(source);
    if(!res){PyErr_Clear();return NULL;}
    Py_ssize_t size=0;
    const char *s=PyUnicode_AsUTF8AndSize(res,&size);
    jbyteArray out=NULL;
    if(s && size<=200000) {
        out=(*env)->NewByteArray(env,size);
        if(out)(*env)->SetByteArrayRegion(env,out,0,size,(const jbyte*)s);
    }
    Py_DECREF(res);PyErr_Clear();
    return out;
}
