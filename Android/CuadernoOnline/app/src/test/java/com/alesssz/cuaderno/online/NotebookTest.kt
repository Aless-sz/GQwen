package com.alesssz.cuaderno.online

import org.json.*
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream

class NotebookTest {
    @Test fun notebookV4(){
        val text="""{"nbformat":4,"nbformat_minor":0,"metadata":{"colab":{"name":"Conservar"}},"cells":[{"cell_type":"code","metadata":{},"source":["x = 2\n","print(x)"],"outputs":[{"output_type":"stream","name":"stdout","text":["2\n"]}],"execution_count":1}]}"""
        val b=Book.read(text)
        assertEquals("x = 2\nprint(x)",b.source(0))
        assertEquals("2\n",b.out(0).single().text)
        assertEquals("Conservar",Book.read(b.json()).root.getJSONObject("metadata").getJSONObject("colab").getString("name"))
        assertTrue(Book.read(b.json(true)).out(0).isEmpty())
        assertEquals(1,b.out(0).size)
        b.set(0,"x = 3");assertTrue(b.out(0).isEmpty())
    }
    @Test fun rejectingInvalid(){
        for(t in listOf("{}", """{"nbformat":3,"cells":[]}""","""{"nbformat":4,"cells":[{"cell_type":"code","source":123}]}""")){
            assertTrue(runCatching{Book.read(t)}.isFailure)
        }
        assertThrows(RemoteProblem::class.java){ByteArrayInputStream(ByteArray(81)).limited(80)}
    }
    @Test fun undoRedo(){
        val h=History();val b=Book.blank();h.record(b)
        b.insert(1,"markdown","## Texto");b.swap(0,1)
        val c=h.step(b,true)!!
        assertEquals(1,c.size);assertEquals("## Texto",h.step(c,false)!!.source(0))
    }
    @Test fun byteOffsets(){
        val msg=ByteBuffer.allocate(16).putInt(2).putInt(12).putInt(14).put("{}".toByteArray()).putShort(0).array()
        assertEquals("{}",Jupyter.unpack(msg))
        msg[7]=8;assertTrue(runCatching{Jupyter.unpack(msg)}.isFailure)
    }
    @Test fun restrictions(){
        for(p in listOf("../folder","api/./x","/foo","\\private","aa//bb","api/a\n"))assertFalse(Proxy.safePath(p))
        assertTrue(Proxy.safePath("api/contents/Mis carpetas/análisis.ipynb"))
        for(url in listOf("http://example.org","https://me@example.org","https://example.org/?q=a")){
            assertThrows(RemoteProblem::class.java){Proxy.from(JSONObject().put("url",url).put("token","x"))}
        }
    }
    @Test fun outputStream(){
        val b=Book.blank()
        repeat(3){b.append(0,"stream",JSONObject().put("text","a"))}
        assertEquals("aaa",b.out(0).single().text)
        b.append(0,"clear_output",JSONObject());assertTrue(b.out(0).isEmpty())
    }
    @Test fun copyStoredOutput(){
        val b=Book.blank()
        repeat(3){b.append(0,"stream",JSONObject().put("text","abc"))}
        b.append(0,"error",JSONObject().put("traceback",JSONArray().put("line 1").put("line 2")))
        assertEquals("abcabcabcline 1\nline 2\n",b.outputText(0))
        b.clear(0)
        assertEquals("",b.outputText(0))
    }
    @Test fun independentCredentials() {
        val p=Proxy.from(JSONObject().put("url","https://example.org/opaque/").put("token","test-only").put("expireTime","2030-01-01T00:00:00Z"))
        val r=p.request("api/contents/Mi carpeta/cuaderno #1.ipynb").build()
        assertNull(r.header("Authorization"))
        assertEquals("test-only",r.header("X-Colab-Runtime-Proxy-Token"))
        assertEquals("/opaque/api/contents/Mi%20carpeta/cuaderno%20%231.ipynb",r.url.encodedPath)
        assertThrows(RemoteProblem::class.java){p.request("/api/contents/../etc")}
    }
    @Test fun receiptSurvivesDisconnectAndRejectsDuplicates(){
        val r=ExecutionReceipt()
        r.begin("request-1")
        assertTrue(r.accept("request-1","first"))
        assertFalse(r.accept("other","second"))
        r.disconnected()
        assertEquals("request-1",r.pending)
        assertFalse(r.accept("request-1","first"))
        assertTrue(r.accept("request-1","second"))
        r.replied(true)
        assertNull(r.completion())
        r.idle()
        assertEquals("recovered_done",r.completion())
        assertEquals("",r.pending)
    }
    @Test fun receiptNeverClaimsSuccessForMissingReply(){
        val r=ExecutionReceipt()
        r.begin("request-1")
        assertFalse(r.closeUncertain())
        r.disconnected()
        r.idle()
        assertNull(r.completion())
        assertTrue(r.closeUncertain())
        assertEquals("",r.pending)
    }
    @Test fun receiptErrorAndNormalCompletion(){
        val r=ExecutionReceipt()
        r.begin("request-1")
        r.idle()
        r.replied(true)
        assertEquals("done",r.completion())
        r.begin("request-2")
        r.failed()
        r.replied(true)
        r.idle()
        assertEquals("error_end",r.completion())
    }
    @Test fun noExecutionWithoutARealChannel(){
        val api=Api("")
        val scope=kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default)
        val j=Jupyter(api,scope){_,_->fail("Unexpected event")}
        try{
            assertFalse(j.connected)
            assertThrows(RemoteProblem::class.java){j.run("print(1)")}
            assertEquals(0,api.http.dispatcher.runningCallsCount())
        }finally{j.detach();api.close()}
    }
    @Test fun leastPrivilege(){
        assertEquals(setOf(DRIVE_SCOPE),Access.DRIVE.granted(listOf(COLAB_SCOPE,DRIVE_SCOPE)))
        assertEquals(setOf(COLAB_SCOPE),Access.BOTH.granted(listOf(COLAB_SCOPE)))
        assertTrue(Access.COLAB.granted(listOf(DRIVE_SCOPE)).isEmpty())
    }
    @Test fun noRawServerTextInErrors(){
        val raw="""{"error":{"message":"private-text","details":[{"reason":"SERVICE_DISABLED"}]}}"""
        val visible=httpProblem(403,raw)
        assertTrue(visible.contains("deshabilitado"))
        assertFalse(visible.contains("private-text"))
        assertFalse(httpProblem(403,"invalid-private-text").contains("private-text"))
        assertTrue(httpProblem(401,"").contains("401"))
    }
    @Test fun keepTypedAuthorizationFailure(){
        assertTrue(oauthProblem(10,true).contains("cliente de tipo Android"))
        assertTrue(oauthProblem(16,true).contains("usuario de prueba"))
        assertTrue(oauthProblem(null,true).contains("sin código"))
    }
}
