package app.wallpaper.daynight;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private static final int PICK_DAY = 1, PICK_NIGHT = 2;
    private TextView modeView, status, result;
    private Button day, night, testDay, testNight, follow;
    private boolean busy;
    private SharedPreferences prefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener = (p, k) -> render();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Wallpapers.prefs(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(247, 248, 253));
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(22), dp(20), dp(22), dp(24));
        scroll.addView(body);
        setContentView(scroll);
        TextView title = text(body, "昼夜壁纸", 29);
        title.setTypeface(null, Typeface.BOLD);
        text(body, "浅色模式用白天图，深色模式用夜间图。桌面和锁屏都会尝试更新。", 15);
        modeView = text(body, "", 16);
        day = button(body, "选择白天图", () -> pick(PICK_DAY));
        night = button(body, "选择夜间图", () -> pick(PICK_NIGHT));
        LinearLayout tests = new LinearLayout(this);
        tests.setOrientation(LinearLayout.HORIZONTAL);
        body.addView(tests);
        testDay = button(tests, "测试白天图", () -> test(false));
        testNight = button(tests, "测试夜间图", () -> test(true));
        follow = button(body, "开启自动跟随", this::toggle);
        status = text(body, "", 14);
        result = text(body, "", 14);
        result.setTextIsSelectable(true);
        button(body, "打开本应用的系统设置", () -> {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null))); }
            catch (RuntimeException e) { toast("无法打开系统设置"); }
        });
        text(body, "建议先用两张明显不同的图测试。若锁屏没换，先关闭荣耀「魔法画报」再试；若手动测试正常但自动不换，检查应用启动管理是否允许后台活动。图片保存在本机。", 13);
        prefs.registerOnSharedPreferenceChangeListener(listener);
        render();
    }

    @Override protected void onResume() { super.onResume(); render(); }
    @Override protected void onDestroy() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener);
        super.onDestroy();
    }
    @Override public void onConfigurationChanged(Configuration config) { super.onConfigurationChanged(config); render(); }

    private void render() {
        if (modeView == null || isDestroyed()) return;
        boolean hasDay = Wallpapers.file(this, false).isFile(), hasNight = Wallpapers.file(this, true).isFile();
        boolean enabled = prefs.getBoolean(Wallpapers.ACTIVE, false);
        boolean running = enabled && prefs.getLong(FollowService.RUNNING, -1) == android.os.Process.myPid();
        modeView.setText("当前系统模式：" + Wallpapers.label(Wallpapers.mode(getResources().getConfiguration())));
        day.setText(hasDay ? "重新选择白天图（已导入）" : "选择白天图");
        night.setText(hasNight ? "重新选择夜间图（已导入）" : "选择夜间图");
        day.setEnabled(!busy);
        night.setEnabled(!busy);
        testDay.setEnabled(!busy && hasDay);
        testNight.setEnabled(!busy && hasNight);
        follow.setText(running ? "停止自动跟随" : enabled ? "重新启动自动跟随" : "开启自动跟随");
        follow.setEnabled(!busy && (hasDay && hasNight || running));
        status.setText("自动跟随：" + (running ? "运行中" : enabled ? "未运行，点上方重新启动" : "未开启")
            + "\n最近一次自动检测：" + prefs.getString(Wallpapers.OBSERVED, "暂无"));
        result.setText("最近操作结果\n" + (busy ? "正在处理…" : prefs.getString(Wallpapers.RESULT, "暂无，导入图片后可以手动测试。")));
    }

    private void pick(int request) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try { startActivityForResult(intent, request); }
        catch (RuntimeException e) { toast("无法打开图片选择器"); }
    }

    @Override protected void onActivityResult(int request, int code, Intent data) {
        super.onActivityResult(request, code, data);
        if ((request != PICK_DAY && request != PICK_NIGHT) || code != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        boolean dark = request == PICK_NIGHT;
        Context app = getApplicationContext();
        busy = true;
        render();
        Wallpapers.WORK.execute(() -> {
            try {
                Wallpapers.save(app, uri, dark);
                Wallpapers.record(app, "已导入" + (dark ? "夜间图" : "白天图"));
            } catch (Exception | OutOfMemoryError e) {
                Wallpapers.record(app, "导入失败 · " + Wallpapers.error(e));
            }
            runOnUiThread(() -> { busy = false; render(); });
        });
    }

    private void test(boolean dark) {
        if (!Wallpapers.file(this, dark).isFile()) return;
        Context app = getApplicationContext();
        busy = true;
        render();
        Wallpapers.WORK.execute(() -> {
            Wallpapers.apply(app, dark ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO, "手动测试");
            runOnUiThread(() -> { busy = false; render(); });
        });
    }

    private void toggle() {
        if (prefs.getBoolean(Wallpapers.ACTIVE, false) && prefs.getLong(FollowService.RUNNING, -1) == android.os.Process.myPid()) {
            prefs.edit().putBoolean(Wallpapers.ACTIVE, false).apply();
            stopService(new Intent(this, FollowService.class));
        } else if (Wallpapers.ready(this)) {
            prefs.edit().putBoolean(Wallpapers.ACTIVE, true).apply();
            if (FollowService.start(this) && Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, 30);
            }
        }
        render();
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView text(LinearLayout parent, String value, int size) {
        TextView v = new TextView(this);
        v.setText(value); v.setTextColor(Color.rgb(30, 39, 63)); v.setTextSize(size);
        v.setPadding(0, dp(6), 0, dp(8));
        parent.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return v;
    }
    private Button button(LinearLayout parent, String label, Runnable click) {
        Button b = new Button(this);
        b.setText(label); b.setAllCaps(false);
        b.setOnClickListener(v -> click.run());
        LinearLayout.LayoutParams lp = parent.getOrientation() == LinearLayout.HORIZONTAL
            ? new LinearLayout.LayoutParams(0, -2, 1) : new LinearLayout.LayoutParams(-1, -2);
        parent.addView(b, lp);
        return b;
    }
    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); }
}
