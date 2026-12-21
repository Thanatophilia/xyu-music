package dev.xyu.music;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Request;
import okhttp3.Response;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class CoverLoader {
    public interface Result { void complete(Bitmap bitmap); }
    private Call call;
    private long generation;
    private final Handler main = new Handler(Looper.getMainLooper());
    public void cancel() { generation++; if (call != null) call.cancel(); call = null; }
    public void load(String url, Result result) {
        cancel(); long token = generation;
        if (okhttp3.HttpUrl.parse(url) == null) { result.complete(null); return; }
        call = HttpTools.CLIENT.newCall(new Request.Builder().url(url).build());
        call.enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException error) { deliver(null); }
            @Override public void onResponse(Call call, Response response) {
                Bitmap image = null;
                try (Response value = response) {
                    if (!value.isSuccessful() || value.body() == null) throw new IOException("封面获取失败");
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    try (InputStream input = value.body().byteStream()) {
                        byte[] buffer = new byte[8192]; int count;
                        while ((count = input.read(buffer)) != -1) { if (out.size() + count > 4 * 1024 * 1024) throw new IOException("封面过大"); out.write(buffer, 0, count); }
                    }
                    byte[] data = out.toByteArray(); BitmapFactory.Options options = new BitmapFactory.Options(); options.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(data, 0, data.length, options);
                    int width = options.outWidth, height = options.outHeight;
                    if (width <= 0 || height <= 0 || width > 30000 || height > 30000) throw new IOException("无效封面");
                    options.inSampleSize = 1;
                    while (Math.max(width, height) / options.inSampleSize > 800 || (long) width * height / options.inSampleSize / options.inSampleSize > 640000) options.inSampleSize *= 2;
                    options.inJustDecodeBounds = false; image = BitmapFactory.decodeByteArray(data, 0, data.length, options);
                } catch (Exception ignored) { }
                deliver(image);
            }
            private void deliver(Bitmap bitmap) {
                main.post(() -> { if (token == generation) result.complete(bitmap); else if (bitmap != null) bitmap.recycle(); });
            }
        });
    }
}
