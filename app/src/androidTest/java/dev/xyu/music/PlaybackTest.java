package dev.xyu.music;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public class PlaybackTest {
    private void main(Runnable task) { InstrumentationRegistry.getInstrumentation().runOnMainSync(task); }
    private byte[] wav() throws Exception {
        int size = 8000 * 2 * 30;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write("RIFF".getBytes()); out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(36 + size).array());
        out.write("WAVEfmt ".getBytes());
        out.write(ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).putInt(16).putShort((short)1).putShort((short)1)
                .putInt(8000).putInt(16000).putShort((short)2).putShort((short)16).put("data".getBytes()).array());
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(size).array()); out.write(new byte[size]);
        return out.toByteArray();
    }
    @Test public void resolvesPlaysSeeksAndSwitchesFromMediaControls() throws Exception {
        android.app.Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context context = instrumentation.getTargetContext();
        context.getSharedPreferences("library",0).edit().clear().commit();
        android.app.Activity activity = instrumentation.startActivitySync(new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        AtomicReference<PlaybackService> service = new AtomicReference<>(); CountDownLatch connected = new CountDownLatch(1);
        ServiceConnection connection = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) { service.set(((PlaybackService.LocalBinder)binder).service()); connected.countDown(); }
            @Override public void onServiceDisconnected(ComponentName name) { }
        };
        main(() -> context.bindService(new Intent(context,PlaybackService.class).setAction("dev.xyu.music.BIND"),connection,Context.BIND_AUTO_CREATE));
        assertTrue(connected.await(10,TimeUnit.SECONDS));
        try (java.net.ServerSocket server = new java.net.ServerSocket(0)) {
            server.setSoTimeout(15000); byte[] audio = wav();
            Thread responder = new Thread(() -> {
                for (int i = 0; i < 2; i++) {
                    try (java.net.Socket socket = server.accept()) {
                        java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream()));
                        String line; while ((line = reader.readLine()) != null && !line.isEmpty()) { }
                        socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: audio/wav\r\nContent-Length: " + audio.length + "\r\nConnection: close\r\n\r\n").getBytes());
                        socket.getOutputStream().write(audio); socket.getOutputStream().flush();
                    } catch (Exception ignored) { }
                }
            }); responder.start();
            PlaybackService player = service.get(); CountDownLatch ready = new CountDownLatch(1);
            Track first = new Track("local",new JSONObject().put("songmid","one").put("name","测试曲目一").put("singer","XYU"));
            Track second = new Track("local",new JSONObject().put("songmid","two").put("name","测试曲目二").put("singer","XYU"));
            JSONObject source = new JSONObject().put("id","fixture").put("name","测试音源").put("rawScript",
                    "/**\n * @name 测试音源\n * @version 1.0\n */\n" + "lx.on('request',async({action})=>action==='lyric'?{lyric:'[00:01]第一行\\n[00:05]第二行\\n[00:10]第三行'}:'http://127.0.0.1:" + server.getLocalPort() + "/audio.wav');"
                    + "lx.send('inited',{sources:{local:{name:'测试',type:'music',actions:['musicUrl','lyric'],qualitys:[]}}});");
            JSONObject importedSource = player.library.importSource(source.getString("rawScript"));
            main(() -> {
                player.observe(() -> { if (player.runtime.ready) ready.countDown(); });
                player.activate(importedSource);
            }); assertTrue(ready.await(15,TimeUnit.SECONDS));
            CountDownLatch playing = new CountDownLatch(1); CountDownLatch switched = new CountDownLatch(1);
            main(() -> {
                player.observe(() -> {
                    if (player.player.isPlaying() && player.player.getPlaybackState() == Player.STATE_READY) {
                        if (player.current.key().equals(first.key())) playing.countDown();
                        if (player.current.key().equals(second.key())) switched.countDown();
                    }
                });
                player.queue.clear(); player.enqueue(first); player.enqueue(second); player.play(first);
            });
            assertTrue("播放状态：" + player.message,playing.await(15,TimeUnit.SECONDS));
            AtomicReference<com.google.common.util.concurrent.ListenableFuture<MediaController>> future = new AtomicReference<>();
            main(() -> future.set(new MediaController.Builder(context,new SessionToken(context,new ComponentName(context,PlaybackService.class))).buildAsync()));
            MediaController controller = future.get().get(10,TimeUnit.SECONDS);
            try {
                main(() -> { assertTrue(player.player.getDuration() >= 29000); player.toggle(); assertFalse(player.player.getPlayWhenReady()); player.player.seekTo(5000); assertEquals(5000,player.player.getCurrentPosition()); });
                CountDownLatch lyricsReady = new CountDownLatch(1);
                main(() -> { player.observe(() -> { if (player.lyricLines.size() == 3) lyricsReady.countDown(); }); if (player.lyricLines.size() == 3) lyricsReady.countDown(); });
                assertTrue(lyricsReady.await(5,TimeUnit.SECONDS));
                player.library.toggleFavorite(first);
                String playlist = player.library.createPlaylist("夜间漫步"); player.library.addToPlaylist(playlist,first); player.library.addToPlaylist(playlist,second);
                main(() -> { ((MainActivity)activity).showPlayer(); }); instrumentation.waitForIdleSync();
                snapshot(instrumentation,"player");
                main(() -> {
                    android.view.View lyricsButton = activity.getWindow().getDecorView().findViewWithTag("player-lyrics");
                    assertNotNull(lyricsButton); lyricsButton.performClick();
                }); instrumentation.waitForIdleSync();
                main(() -> {
                    android.widget.TextView line = findText(activity.getWindow().getDecorView(),"第三行"); assertNotNull(line); line.performClick();
                    assertEquals(10000,player.player.getCurrentPosition()); player.setMode("single");
                });
                instrumentation.waitForIdleSync();
                snapshot(instrumentation,"lyrics");
                main(() -> activity.getWindow().getDecorView().findViewWithTag("player-close").performClick()); instrumentation.waitForIdleSync();
                main(() -> activity.getWindow().getDecorView().findViewWithTag("tab-1").performClick()); instrumentation.waitForIdleSync();
                snapshot(instrumentation,"library");
                main(() -> {
                    android.widget.TextView playlistName = findText(activity.getWindow().getDecorView(),"夜间漫步"); assertNotNull(playlistName);
                    ((android.view.View)playlistName.getParent()).performClick();
                }); instrumentation.waitForIdleSync(); snapshot(instrumentation,"playlist");
                main(() -> ((MainActivity)activity).getOnBackPressedDispatcher().onBackPressed()); instrumentation.waitForIdleSync();
                main(() -> activity.getWindow().getDecorView().findViewWithTag("tab-2").performClick()); instrumentation.waitForIdleSync();
                main(() -> { assertEquals(first.key(),player.current.key()); assertFalse(player.player.getPlayWhenReady()); assertFalse(activity.isFinishing()); });
                snapshot(instrumentation,"sources");
                main(() -> activity.moveTaskToBack(true));
                main(controller::seekToNext);
                assertTrue("媒体切歌失败：" + player.message,switched.await(15,TimeUnit.SECONDS));
                main(() -> { assertEquals(second.key(),player.current.key()); player.player.pause(); });
                CountDownLatch ended = new CountDownLatch(1);
                main(() -> {
                    player.setMode("sequence"); player.observe(() -> { if (player.player.getPlaybackState() == Player.STATE_ENDED) ended.countDown(); });
                    player.player.seekTo(player.player.getDuration()); player.player.play();
                });
                assertTrue(ended.await(5,TimeUnit.SECONDS)); main(() -> { assertEquals(second.key(),player.current.key()); assertFalse(player.player.getPlayWhenReady()); });
                instrumentation.waitForIdleSync();
                java.io.File dir = new java.io.File(context.getExternalFilesDir(null),"screenshots"); dir.mkdirs();
                android.graphics.Bitmap image = instrumentation.getUiAutomation().takeScreenshot();
                if (image != null) try (java.io.FileOutputStream file = new java.io.FileOutputStream(new java.io.File(dir,"home.png"))) {
                    image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,file); image.recycle();
                }
            } finally { main(controller::release); }
            responder.join(1000);
        } finally { main(() -> { context.unbindService(connection); service.get().activate(null); service.get().setMode("sequence"); context.getSharedPreferences("library",0).edit().clear().commit(); activity.finish(); }); }
    }
    private void snapshot(android.app.Instrumentation instrumentation,String name) throws Exception {
        try (android.os.ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand("screencap -p /data/local/tmp/xyu-" + name + ".png");
             java.io.FileInputStream input = new java.io.FileInputStream(descriptor.getFileDescriptor())) { while (input.read() != -1) { } }
    }
    private android.widget.TextView findText(android.view.View view,String value) {
        if (view instanceof android.widget.TextView && ((android.widget.TextView)view).getText().toString().equals(value)) return (android.widget.TextView)view;
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup)view;
            for (int i = 0; i < group.getChildCount(); i++) { android.widget.TextView found = findText(group.getChildAt(i),value); if (found != null) return found; }
        }
        return null;
    }
}
