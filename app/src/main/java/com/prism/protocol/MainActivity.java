package com.prism.protocol;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.provider.Settings;
import android.view.Display;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    private static final String RELEASE_API =
        "https://api.github.com/repos/youngchoulchoi-cpu/prism-protocol/releases/latest";
    private static final String APK_MIME = "application/vnd.android.package-archive";

    private WebView web;
    private long downloadId = -1;
    private BroadcastReceiver downloadReceiver;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        preferHighRefreshRate();

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        // 로컬 3D 모델(glTF) 로딩 허용
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        web.addJavascriptInterface(new Bridge(), "PrismApp");
        setContentView(web);
        web.loadUrl("file:///android_asset/www/index.html");

        checkUpdate(false);
    }

    /** 게임(JS)에서 호출: PrismApp.version(), PrismApp.checkUpdate() */
    private class Bridge {
        @JavascriptInterface public String version() { return versionName(); }
        @JavascriptInterface public void checkUpdate() { runOnUiThread(() -> MainActivity.this.checkUpdate(true)); }
        /** 4D 햅틱: 세기(1~255) 조절 진동 */
        @JavascriptInterface public void vibrate(int ms, int amp) { vib(new long[]{0, Math.max(1, ms)}, new int[]{0, clampAmp(amp)}); }
        /** 패턴 진동: "대기,진동,대기,진동..." (ms) */
        @JavascriptInterface public void pattern(String csv, int amp) {
            try {
                String[] p = csv.split(",");
                long[] t = new long[p.length]; int[] a = new int[p.length];
                for (int i = 0; i < p.length; i++) { t[i] = Long.parseLong(p[i].trim()); a[i] = (i % 2 == 1) ? clampAmp(amp) : 0; }
                vib(t, a);
            } catch (Exception ignored) {}
        }
    }

    private static int clampAmp(int a) { return Math.max(1, Math.min(255, a)); }

    private void vib(long[] timings, int[] amps) {
        try {
            Vibrator v;
            if (Build.VERSION.SDK_INT >= 31) v = ((VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE)).getDefaultVibrator();
            else v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= 26) {
                if (v.hasAmplitudeControl()) v.vibrate(VibrationEffect.createWaveform(timings, amps, -1));
                else v.vibrate(VibrationEffect.createWaveform(timings, -1));
            } else v.vibrate(timings, -1);
        } catch (Exception ignored) {}
    }

    private String versionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
    }

    private int versionCode() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; } catch (Exception e) { return 0; }
    }

    // ---------- 업데이트 ----------
    private void checkUpdate(final boolean manual) {
        if (manual) toast("업데이트 확인 중…");
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(RELEASE_API).openConnection();
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                JSONObject j = new JSONObject(readAll(c.getInputStream()));
                String tag = j.getString("tag_name");                     // 예: v1.0.12
                int latest = Integer.parseInt(tag.substring(tag.lastIndexOf('.') + 1).replaceAll("\\D", ""));
                String apkUrl = null;
                JSONArray assets = j.getJSONArray("assets");
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    if (a.getString("name").endsWith(".apk")) apkUrl = a.getString("browser_download_url");
                }
                final String url = apkUrl, notes = j.optString("body", "").trim();
                if (latest > versionCode() && url != null) runOnUiThread(() -> askUpdate(tag, notes, url));
                else if (manual) runOnUiThread(() -> toast("최신 버전입니다 (v" + versionName() + ")"));
            } catch (Exception e) {
                if (manual) runOnUiThread(() -> toast("업데이트를 확인하지 못했습니다. 인터넷 연결을 확인해 주세요."));
            }
        }).start();
    }

    private void askUpdate(String tag, String notes, String url) {
        if (isFinishing()) return;
        String msg = "현재 v" + versionName() + " → 새 버전 " + tag + "\n\n" + (notes.length() > 600 ? notes.substring(0, 600) + "…" : notes);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("새 업데이트가 있습니다")
            .setMessage(msg)
            .setPositiveButton("지금 업데이트", (d, w) -> download(url, tag))
            .setNegativeButton("나중에", null)
            .show();
    }

    private void download(String url, String tag) {
        DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
        DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
        r.setTitle("프리즘 프로토콜 " + tag);
        r.setDescription("업데이트 내려받는 중");
        r.setMimeType(APK_MIME);
        r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        r.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, "PrismProtocol-" + tag + ".apk");
        downloadId = dm.enqueue(r);
        toast("업데이트를 내려받는 중입니다. 완료되면 설치 화면이 열립니다.");

        if (downloadReceiver == null) {
            downloadReceiver = new BroadcastReceiver() {
                @Override public void onReceive(Context ctx, Intent i) {
                    if (i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) == downloadId) install(dm, downloadId);
                }
            };
            IntentFilter f = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(downloadReceiver, f, Context.RECEIVER_EXPORTED);
            else registerReceiver(downloadReceiver, f);
        }
    }

    private void install(DownloadManager dm, long id) {
        Uri uri = dm.getUriForDownloadedFile(id);
        if (uri == null) { toast("다운로드에 실패했습니다. 다시 시도해 주세요."); return; }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
            toast("'이 출처의 앱 설치 허용'을 켠 뒤 다시 업데이트해 주세요.");
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            return;
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, APK_MIME);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close();
        return o.toString("UTF-8");
    }

    private void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }

    // ---------- 화면 ----------
    // 기기가 지원하는 가장 높은 주사율(90/120Hz 등)로 화면 갱신 요청
    private void preferHighRefreshRate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return;
        Display d = getWindowManager().getDefaultDisplay();
        Display.Mode cur = d.getMode(), best = cur;
        for (Display.Mode m : d.getSupportedModes())
            if (m.getPhysicalWidth() == cur.getPhysicalWidth() && m.getPhysicalHeight() == cur.getPhysicalHeight()
                && m.getRefreshRate() > best.getRefreshRate()) best = m;
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.preferredDisplayModeId = best.getModeId();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) lp.preferredRefreshRate = best.getRefreshRate();
        getWindow().setAttributes(lp);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // 몰입 모드: 상태바·내비게이션 바 숨김
        if (hasFocus) getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    @Override protected void onPause() { super.onPause(); if (web != null) web.onPause(); }
    @Override protected void onResume() { super.onResume(); if (web != null) web.onResume(); }

    @Override
    protected void onDestroy() {
        if (downloadReceiver != null) { try { unregisterReceiver(downloadReceiver); } catch (Exception ignored) {} }
        super.onDestroy();
    }
}
