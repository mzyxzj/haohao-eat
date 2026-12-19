package com.haohaoeat.app;

import android.content.ClipData;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/**
 * 一周家庭饮食计划高清图的原生出口：
 * - shareImage: 写入缓存目录，通过系统分享面板发给微信 / 家庭群
 * - saveImage: 保存到相册（Android 10+ 走 MediaStore，旧系统写入公共图片目录）
 */
@CapacitorPlugin(name = "ImageExport")
public class ImageExportPlugin extends Plugin {

    private byte[] decode(PluginCall call) {
        String b64 = call.getString("base64", "");
        if (b64 == null || b64.isEmpty()) return null;
        int comma = b64.indexOf(',');
        if (comma >= 0) b64 = b64.substring(comma + 1);
        try {
            return Base64.decode(b64, Base64.DEFAULT);
        } catch (Exception e) {
            return null;
        }
    }

    private String safeName(String name) {
        String n = (name == null ? "" : name).replace('/', '_').replace('\\', '_').replace(":", "_");
        if (n.isEmpty()) n = "haohao-weekly-plan.png";
        if (!n.toLowerCase().endsWith(".png")) n = n + ".png";
        return n;
    }

    @PluginMethod
    public void shareImage(PluginCall call) {
        byte[] bytes = decode(call);
        if (bytes == null) {
            call.reject("图片数据为空，再生成一次试试～");
            return;
        }
        String name = safeName(call.getString("filename", ""));
        try {
            Context ctx = getContext();
            File dir = new File(ctx.getCacheDir(), "shared_images");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, name);
            FileOutputStream fos = new FileOutputStream(out);
            fos.write(bytes);
            fos.close();

            Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", out);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("image/png");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.putExtra(Intent.EXTRA_SUBJECT, "一周家庭饮食计划");
            send.setClipData(ClipData.newRawUri("image", uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            Intent chooser = Intent.createChooser(send, "分享一周饮食计划");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(chooser);
            call.resolve();
        } catch (Exception e) {
            call.reject("打不开分享面板：" + (e.getMessage() == null ? "未知错误" : e.getMessage()));
        }
    }

    @PluginMethod
    public void saveImage(PluginCall call) {
        byte[] bytes = decode(call);
        if (bytes == null) {
            call.reject("图片数据为空，再生成一次试试～");
            return;
        }
        String name = safeName(call.getString("filename", ""));
        Context ctx = getContext();
        JSObject res = new JSObject();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/好好吃饭");
                v.put(MediaStore.Images.Media.IS_PENDING, 1);
                Uri item = ctx.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (item == null) {
                    call.reject("保存失败了，试试分享给家人～");
                    return;
                }
                OutputStream os = ctx.getContentResolver().openOutputStream(item);
                if (os == null) {
                    call.reject("保存失败了，试试分享给家人～");
                    return;
                }
                os.write(bytes);
                os.close();
                v.clear();
                v.put(MediaStore.Images.Media.IS_PENDING, 0);
                ctx.getContentResolver().update(item, v, null, null);
                res.put("saved", true);
                res.put("appOnly", false);
                res.put("uri", item.toString());
                call.resolve(res);
                return;
            }

            // Android 10 以下：优先写入公共相册目录，写不了就存到应用自己的图片目录
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "好好吃饭");
            boolean appOnly = false;
            if (!dir.exists()) appOnly = !dir.mkdirs();
            if (!appOnly) {
                File probe = new File(dir, ".probe");
                try {
                    FileOutputStream p = new FileOutputStream(probe);
                    p.close();
                    probe.delete();
                } catch (Exception pe) {
                    appOnly = true;
                }
            }
            if (appOnly) {
                dir = new File(ctx.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "好好吃饭");
                if (dir == null) dir = new File(ctx.getFilesDir(), "pictures");
                if (!dir.exists()) dir.mkdirs();
            }
            File out = new File(dir, name);
            FileOutputStream fos = new FileOutputStream(out);
            fos.write(bytes);
            fos.close();
            try {
                ctx.sendBroadcast(new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, Uri.fromFile(out)));
            } catch (Exception ignored) {
            }
            res.put("saved", true);
            res.put("appOnly", appOnly);
            res.put("path", out.getAbsolutePath());
            call.resolve(res);
        } catch (Exception e) {
            call.reject("保存失败了，试试分享给家人～");
        }
    }
}
