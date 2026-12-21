package dev.xyu.music;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONObject;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SourceRuntimeTest {
    private SourceRuntime runtime;
    private void main(Runnable task) { InstrumentationRegistry.getInstrumentation().runOnMainSync(task); }
    private void load(String handler) throws Exception {
        CountDownLatch initialized = new CountDownLatch(1);
        JSONObject source = new JSONObject().put("name", "测试源").put("rawScript",
                "const {on,send,EVENT_NAMES,utils,request}=lx; on(EVENT_NAMES.request," + handler + ");"
                + "send(EVENT_NAMES.inited,{sources:{wy:{name:'WY',type:'music',actions:['musicUrl'],qualitys:['128k']}}});");
        main(() -> {
            runtime = new SourceRuntime(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                    () -> { if (runtime.ready) initialized.countDown(); });
            runtime.load(source);
        });
        assertTrue("初始化失败：" + runtime.status, initialized.await(15, TimeUnit.SECONDS));
    }
    private Object request() throws Exception {
        CountDownLatch complete = new CountDownLatch(1);
        AtomicReference<Object> value = new AtomicReference<>();
        AtomicReference<String> error = new AtomicReference<>();
        main(() -> runtime.request("wy", "musicUrl", new JSONObject(), (result, failure) -> {
            value.set(result); error.set(failure); complete.countDown();
        }));
        assertTrue(complete.await(10, TimeUnit.SECONDS));
        assertNull(error.get()); return value.get();
    }
    @After public void close() { if (runtime != null) main(runtime::close); }
    @Test public void resolvesPromiseAndExposesMobileEnvironment() throws Exception {
        load("async()=>lx.env+':'+lx.version+':https://example.com/audio.mp3'");
        assertEquals("mobile:2.0.0:https://example.com/audio.mp3", request());
    }
    @Test public void roundTripsBinaryAndMd5() throws Exception {
        load("async()=>utils.buffer.bufToString(utils.buffer.from('00ff80','hex'),'base64')+':'+utils.crypto.md5('abc')");
        assertEquals("AP+A:900150983cd24fb0d6963f7d28e17f72", request());
    }
    @Test public void reportsRejectedPromise() throws Exception {
        load("async()=>{throw new Error('解析失败测试')}");
        CountDownLatch complete = new CountDownLatch(1); AtomicReference<String> error = new AtomicReference<>();
        main(() -> runtime.request("wy", "musicUrl", new JSONObject(), (value, failure) -> { error.set(failure); complete.countDown(); }));
        assertTrue(complete.await(10, TimeUnit.SECONDS)); assertEquals("解析失败测试", error.get());
    }
    @Test public void switchingSourceCancelsPendingResult() throws Exception {
        load("()=>new Promise(()=>{})");
        AtomicReference<String> error = new AtomicReference<>();
        main(() -> { runtime.request("wy", "musicUrl", new JSONObject(), (value, failure) -> error.set(failure)); runtime.close(); });
        assertEquals("音源已切换或停用", error.get());
    }
    @Test public void unsupportedPlatformFailsImmediately() throws Exception {
        load("async()=> 'unused'"); AtomicReference<String> error = new AtomicReference<>();
        main(() -> runtime.request("tx", "musicUrl", new JSONObject(), (value, failure) -> error.set(failure)));
        assertTrue(error.get().contains("不支持"));
    }

    @Test public void encryptsAesWithMobilePadding() throws Exception {
        load("async()=>utils.buffer.bufToString(utils.crypto.aesEncrypt(utils.buffer.from('00112233445566778899aabbccddeeff','hex'),'aes-128-ecb',utils.buffer.from('000102030405060708090a0b0c0d0e0f','hex'),[]),'hex')");
        assertEquals("69c4e0d86a7b0430d8cdb78070b4c55a", request());
    }

    @Test public void nativeHttpReturnsJsonAndStatus() throws Exception {
        try (java.net.ServerSocket server = new java.net.ServerSocket(0)) {
            server.setSoTimeout(10000);
            Thread responder = new Thread(() -> {
                try (java.net.Socket socket = server.accept()) {
                    java.io.BufferedReader input = new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream()));
                    String line; while ((line = input.readLine()) != null && !line.isEmpty()) { }
                    socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 11\r\nConnection: close\r\n\r\n{\"ok\":true}").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    socket.getOutputStream().flush();
                } catch (Exception ignored) { }
            });
            responder.start();
            load("()=>new Promise((resolve,reject)=>request('http://127.0.0.1:" + server.getLocalPort() + "',{},(error,response,body)=>error?reject(error):resolve(response.statusCode+':'+body.ok)))");
            assertEquals("200:true", request()); responder.join(1000);
        }
    }
}
