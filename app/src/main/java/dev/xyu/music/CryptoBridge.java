package dev.xyu.music;

import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.spec.X509EncodedKeySpec;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class CryptoBridge {
    private static byte[] bytes(Object value) throws Exception {
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            byte[] out = new byte[array.length()];
            for (int i = 0; i < out.length; i++) out[i] = (byte) array.getInt(i);
            return out;
        }
        return String.valueOf(value).getBytes(StandardCharsets.UTF_8);
    }
    private static JSONArray array(byte[] values) {
        JSONArray out = new JSONArray();
        for (byte value : values) out.put(value & 255);
        return out;
    }
    public static String call(String input) {
        try {
            if (input.length() > 4 * 1024 * 1024) throw new Exception("工具输入过大");
            JSONObject data = new JSONObject(input);
            Object result;
            switch (data.getString("op")) {
                case "from": {
                    Object value = data.get("data");
                    String format = data.optString("format", "utf8");
                    byte[] out;
                    if (value instanceof JSONArray) out = bytes(value);
                    else if (format.equals("base64")) out = Base64.decode(String.valueOf(value), Base64.DEFAULT);
                    else if (format.equals("hex")) {
                        String hex = String.valueOf(value);
                        if ((hex.length() & 1) != 0) throw new Exception("无效 hex 长度");
                        out = new byte[hex.length() / 2];
                        for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
                    } else out = bytes(value);
                    result = array(out); break;
                }
                case "string": {
                    byte[] value = bytes(data.get("data"));
                    String format = data.optString("format", "utf8");
                    if (format.equals("base64")) result = Base64.encodeToString(value, Base64.NO_WRAP);
                    else if (format.equals("hex")) result = hex(value);
                    else result = new String(value, StandardCharsets.UTF_8);
                    break;
                }
                case "md5": result = hex(MessageDigest.getInstance("MD5").digest(bytes(data.get("data")))); break;
                case "random": {
                    int size = data.getInt("size");
                    if (size < 0 || size > 65536) throw new Exception("无效随机长度");
                    byte[] out = new byte[size]; new SecureRandom().nextBytes(out); result = array(out); break;
                }
                case "aes": {
                    String mode = data.getString("mode");
                    boolean cbc = mode.equals("aes-128-cbc");
                    if (!cbc && !mode.equals("aes-128-ecb")) throw new Exception("不支持的 AES 模式");
                    byte[] key = bytes(data.get("key"));
                    if (key.length != 16) throw new Exception("AES 密钥需要 16 字节");
                    Cipher cipher = Cipher.getInstance(cbc ? "AES/CBC/PKCS5Padding" : "AES/ECB/NoPadding");
                    SecretKeySpec secret = new SecretKeySpec(key, "AES");
                    if (cbc) cipher.init(Cipher.ENCRYPT_MODE, secret, new IvParameterSpec(bytes(data.get("iv"))));
                    else cipher.init(Cipher.ENCRYPT_MODE, secret);
                    result = array(cipher.doFinal(bytes(data.get("data")))); break;
                }
                case "rsa": {
                    String pem = data.getString("key").replace("-----BEGIN PUBLIC KEY-----", "")
                            .replace("-----END PUBLIC KEY-----", "").replaceAll("\\s", "");
                    Cipher cipher = Cipher.getInstance("RSA/ECB/NoPadding");
                    cipher.init(Cipher.ENCRYPT_MODE, KeyFactory.getInstance("RSA").generatePublic(
                            new X509EncodedKeySpec(Base64.decode(pem, Base64.DEFAULT))));
                    result = array(cipher.doFinal(bytes(data.get("data")))); break;
                }
                default: throw new Exception("未知工具操作");
            }
            return new JSONObject().put("value", result).toString();
        } catch (Exception e) {
            try { return new JSONObject().put("error", e.getMessage() == null ? "工具调用失败" : e.getMessage()).toString(); }
            catch (Exception ignored) { return "{}"; }
        }
    }
    private static String hex(byte[] bytes) {
        StringBuilder value = new StringBuilder();
        for (byte b : bytes) value.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
        return value.toString();
    }
}
