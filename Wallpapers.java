package app.wallpaper.daynight;

import android.app.WallpaperManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class Wallpapers {
    static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    static final String ACTIVE = "active", RESULT = "result", OBSERVED = "observed";
    private static final int MAX_SIDE = 3200;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("wallpaper", Context.MODE_PRIVATE); }

    static int mode(Configuration config) { return config.uiMode & Configuration.UI_MODE_NIGHT_MASK; }
    static boolean known(int mode) {
        return mode == Configuration.UI_MODE_NIGHT_YES || mode == Configuration.UI_MODE_NIGHT_NO;
    }
    static boolean dark(int mode) { return mode == Configuration.UI_MODE_NIGHT_YES; }
    static String label(int mode) { return known(mode) ? (dark(mode) ? "深色" : "浅色") : "未知"; }
    static File file(Context c, boolean dark) { return new File(c.getFilesDir(), dark ? "night.jpg" : "day.jpg"); }
    static boolean ready(Context c) { return file(c, false).isFile() && file(c, true).isFile(); }

    static void save(Context c, Uri uri, boolean dark) throws IOException {
        Bitmap bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), uri),
            (decoder, info, source) -> {
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                double scale = Math.min(1.0, (double) MAX_SIDE / Math.max(w, h));
                decoder.setTargetSize(Math.max(1, (int)(w * scale)), Math.max(1, (int)(h * scale)));
            });
        AtomicFile dest = new AtomicFile(file(c, dark));
        FileOutputStream out = null;
        try {
            out = dest.startWrite();
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) throw new IOException("图片编码失败");
            dest.finishWrite(out);
            out = null;
        } finally {
            if (out != null) dest.failWrite(out);
            bitmap.recycle();
        }
    }

    static String time() { return new SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()); }
    static void record(Context c, String msg) { prefs(c).edit().putString(RESULT, time() + " · " + msg).apply(); }

    static String error(Throwable t) {
        String msg = t.getMessage();
        if (msg == null || msg.trim().isEmpty()) return t.getClass().getSimpleName();
        msg = msg.replace('\n', ' ').replace('\r', ' ');
        return t.getClass().getSimpleName() + "：" + (msg.length() > 160 ? msg.substring(0, 160) + "…" : msg);
    }

    static void apply(Context c, int mode, String trigger) {
        String title = trigger + " / " + label(mode);
        if (!known(mode)) { record(c, title + "：未读到有效的系统主题"); return; }
        Bitmap bitmap = null;
        try {
            File f = file(c, dark(mode));
            if (!f.isFile()) { record(c, title + "：请先选择对应的图片"); return; }
            WallpaperManager wm = WallpaperManager.getInstance(c);
            if (!wm.isWallpaperSupported() || !wm.isSetWallpaperAllowed()) {
                record(c, title + "：系统报告不允许此应用设置壁纸"); return;
            }
            bitmap = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (bitmap == null) { record(c, title + "：无法解码图片，请重新选择"); return; }
            String home = set(wm, bitmap, WallpaperManager.FLAG_SYSTEM);
            String lock = set(wm, bitmap, WallpaperManager.FLAG_LOCK);
            record(c, title + "\n桌面：" + home + "\n锁屏：" + lock);
        } catch (Exception | OutOfMemoryError e) {
            record(c, title + "：" + error(e));
        } finally {
            if (bitmap != null) bitmap.recycle();
        }
    }

    private static String set(WallpaperManager wm, Bitmap bitmap, int which) {
        try {
            int id = wm.setBitmap(bitmap, null, false, which);
            if (id <= 0) return "未确认成功（返回 " + id + "）";
            try {
                int reported = wm.getWallpaperId(which);
                return "系统已接收（ID " + id + "，当前 " + reported + "）";
            } catch (RuntimeException ignored) {
                return "系统已接收（ID " + id + "）";
            }
        } catch (Exception e) {
            return "失败 · " + error(e);
        }
    }
}
