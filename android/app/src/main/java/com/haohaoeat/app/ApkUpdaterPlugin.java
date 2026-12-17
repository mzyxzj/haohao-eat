package com.haohaoeat.app;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 应用内下载并安装新版 APK：
 * - download: 下载安装包到应用专属目录，边下边通过 downloadProgress 事件回报进度
 * - getDownloaded: 查询某个版本是否已经下载过
 * - install: 调起系统安装界面；若未授权「安装未知应用」则返回 needPermission，由前端引导
 * - openSettings: 打开「允许安装未知应用」的系统设置页
 */
@CapacitorPlugin(name = "ApkUpdater")
public class ApkUpdaterPlugin extends Plugin {

    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private volatile boolean running = false;

    private File apkDir(Context ctx) {
        File dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (dir == null) dir = new File(ctx.getFilesDir(), "apk");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private String safeVersion(String version) {
        return String.valueOf(version == null ? "" : version).replaceAll("[^0-9A-Za-z._-]", "");
    }

    private File apkFile(Context ctx, String version) {
        return new File(apkDir(ctx), "haohao-eat-v" + safeVersion(version) + ".apk");
    }

    @PluginMethod
    public void getDownloaded(PluginCall call) {
        String version = safeVersion(call.getString("version", ""));
        File f = apkFile(getContext(), version);
        JSObject res = new JSObject();
        if (f.exists() && f.length() > 0) {
            res.put("path", f.getAbsolutePath());
            res.put("size", f.length());
        } else {
            res.put("path", "");
        }
        call.resolve(res);
    }

    @PluginMethod
    public void download(final PluginCall call) {
        final String url = call.getString("url");
        final String version = safeVersion(call.getString("version", "latest"));
        if (url == null || url.isEmpty()) {
            call.reject("缺少下载地址");
            return;
        }
        if (running) {
            call.reject("正在下载中，请稍等一下");
            return;
        }
        running = true;
        final Context ctx = getContext().getApplicationContext();
        pool.execute(
            new Runnable() {
                @Override
                public void run() {
                    HttpURLConnection conn = null;
                    InputStream in = null;
                    FileOutputStream out = null;
                    File target = null;
                    File part = null;
                    try {
                        target = apkFile(ctx, version);
                        part = new File(target.getParentFile(), target.getName() + ".part");
                        if (part.exists()) part.delete();

                        // 清掉以前版本留下的安装包，省点空间
                        File[] olds = target.getParentFile().listFiles();
                        if (olds != null) {
                            for (File f : olds) {
                                String n = f.getName();
                                if (n.startsWith("haohao-eat-v") && n.endsWith(".apk") && !n.equals(target.getName())) {
                                    f.delete();
                                }
                            }
                        }

                        String current = url;
                        int hops = 0;
                        while (true) {
                            conn = (HttpURLConnection) new URL(current).openConnection();
                            conn.setInstanceFollowRedirects(false);
                            conn.setConnectTimeout(15000);
                            conn.setReadTimeout(30000);
                            conn.setRequestProperty("Accept", "application/octet-stream");
                            conn.setRequestProperty("Accept-Encoding", "identity");
                            conn.setRequestProperty("User-Agent", "HaohaoEat/" + version);
                            int code = conn.getResponseCode();
                            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                                String loc = conn.getHeaderField("Location");
                                conn.disconnect();
                                conn = null;
                                if (loc == null || ++hops > 6) throw new Exception("重定向异常");
                                current = new URL(new URL(current), loc).toString();
                                continue;
                            }
                            if (code != 200) throw new Exception("服务器返回 " + code);
                            break;
                        }

                        long total = conn.getContentLengthLong();
                        in = conn.getInputStream();
                        out = new FileOutputStream(part);
                        byte[] buf = new byte[16384];
                        long done = 0;
                        int lastPct = -1;
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                            done += n;
                            if (total > 0) {
                                int pct = (int) Math.min(100, done * 100 / total);
                                if (pct != lastPct) {
                                    lastPct = pct;
                                    JSObject p = new JSObject();
                                    p.put("percent", pct);
                                    p.put("loaded", done);
                                    p.put("total", total);
                                    notifyListeners("downloadProgress", p);
                                }
                            }
                        }
                        out.flush();
                        out.close();
                        out = null;
                        in.close();
                        in = null;
                        conn.disconnect();
                        conn = null;

                        if (done <= 0) throw new Exception("下载内容为空");
                        if (target.exists()) target.delete();
                        if (!part.renameTo(target)) throw new Exception("保存安装包失败");

                        JSObject res = new JSObject();
                        res.put("path", target.getAbsolutePath());
                        res.put("size", target.length());
                        call.resolve(res);
                    } catch (Exception e) {
                        if (out != null) try { out.close(); } catch (Exception ignored) {}
                        if (in != null) try { in.close(); } catch (Exception ignored) {}
                        if (conn != null) conn.disconnect();
                        if (part != null && part.exists()) part.delete();
                        String msg = e.getMessage();
                        call.reject("下载失败：" + (msg == null || msg.isEmpty() ? "网络不稳定，稍后再试" : msg));
                    } finally {
                        running = false;
                    }
                }
            }
        );
    }

    @PluginMethod
    public void hasInstallPermission(PluginCall call) {
        JSObject res = new JSObject();
        res.put("granted", hasInstallPermission());
        call.resolve(res);
    }

    private boolean hasInstallPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return getContext().getPackageManager().canRequestPackageInstalls();
        }
        return true;
    }

    @PluginMethod
    public void install(PluginCall call) {
        String path = call.getString("path");
        if (path == null || path.isEmpty()) {
            call.reject("安装包不存在，请重新下载");
            return;
        }
        File file = new File(path);
        if (!file.exists() || file.length() == 0) {
            call.reject("安装包不存在，请重新下载");
            return;
        }
        if (!hasInstallPermission()) {
            JSObject res = new JSObject();
            res.put("needPermission", true);
            call.resolve(res);
            return;
        }
        try {
            Context ctx = getContext();
            Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.setClipData(ClipData.newRawUri("apk", uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
            JSObject res = new JSObject();
            res.put("started", true);
            call.resolve(res);
        } catch (Exception e) {
            call.reject("无法打开安装界面：" + (e.getMessage() == null ? "未知错误" : e.getMessage()));
        }
    }

    @PluginMethod
    public void openSettings(PluginCall call) {
        try {
            Context ctx = getContext();
            Intent intent;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.getPackageName()));
            } else {
                intent = new Intent(Settings.ACTION_SECURITY_SETTINGS);
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
            call.resolve();
        } catch (Exception e) {
            call.reject("无法打开设置页");
        }
    }
}
