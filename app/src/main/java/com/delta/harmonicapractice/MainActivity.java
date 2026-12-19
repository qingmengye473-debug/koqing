package com.delta.harmonicapractice;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.provider.Settings;
import android.os.Build;
import android.webkit.JavascriptInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.util.Base64;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

public class MainActivity extends Activity {
    public static final String ACTION_OVERLAY_CONTROL = GameOverlayService.ACTION_CONTROL;
    private BroadcastReceiver overlayReceiver;
    private boolean overlayPending = false;
    private static final int FILE_CHOOSER_REQUEST = 1001;
    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(android.graphics.Color.rgb(23, 25, 20));
        getWindow().setNavigationBarColor(android.graphics.Color.rgb(23, 25, 20));
        hideSystemUi();

        webView = new WebView(this);
        webView.setBackgroundColor(android.graphics.Color.rgb(23, 25, 20));
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new OverlayBridge(), "AndroidBridge");
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                    FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = callback;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "audio/midi", "audio/x-midi", "application/octet-stream", "*/*"
                });
                try {
                    startActivityForResult(intent, FILE_CHOOSER_REQUEST);
                    return true;
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
            }
        });
        setContentView(webView);
        overlayReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                String command = intent.getStringExtra("command");
                if (webView != null && command != null) {
                    webView.evaluateJavascript("window.overlayCommand && window.overlayCommand('" + command + "')", null);
                }
            }
        };
        IntentFilter filter = new IntentFilter(ACTION_OVERLAY_CONTROL);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(overlayReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(overlayReceiver, filter);

        webView.loadUrl("file:///android_asset/index.html");
    }

    public class OverlayBridge {
        @JavascriptInterface public void startOverlay() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(MainActivity.this)) {
                    Intent permission = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + getPackageName()));
                    overlayPending = true;
                    startActivity(permission);
                    return;
                }
                startService(new Intent(MainActivity.this, GameOverlayService.class));
            });
        }
        @JavascriptInterface public void updateOverlay(String current, String next, int progress, boolean paused) {
            Intent i = new Intent(MainActivity.this, GameOverlayService.class);
            i.setAction(GameOverlayService.ACTION_UPDATE);
            i.putExtra(GameOverlayService.EXTRA_CURRENT, current);
            i.putExtra(GameOverlayService.EXTRA_NEXT, next);
            i.putExtra(GameOverlayService.EXTRA_PROGRESS, progress);
            i.putExtra(GameOverlayService.EXTRA_PAUSED, paused);
            try { startService(i); } catch (Exception ignored) {}
        }
        @JavascriptInterface public void openUrl(String url) {
            try { Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)); startActivity(i); } catch (Exception ignored) {}
        }
        @JavascriptInterface public void searchMidi(String query) {
            new Thread(() -> {
                HttpURLConnection connection = null;
                String result;
                try {
                    String encoded = URLEncoder.encode(query, "UTF-8");
                    URL url = new URL("https://midisss.com/api.php?action=search&q=" + encoded);
                    connection = (HttpURLConnection) url.openConnection();
                    connection.setRequestMethod("GET");
                    connection.setConnectTimeout(12000);
                    connection.setReadTimeout(18000);
                    connection.setRequestProperty("Accept", "application/json");
                    connection.setRequestProperty("User-Agent", "HarmonicaPractice/1.0");
                    InputStream in = connection.getInputStream();
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192]; int n;
                    while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                    in.close();
                    result = out.toString("UTF-8");
                } catch (Exception e) {
                    result = "{\\"error\\":" + JSONObject.quote(e.getMessage() == null ? "网络连接失败" : e.getMessage()) + "}";
                } finally { if (connection != null) connection.disconnect(); }
                final String payload = result;
                runOnUiThread(() -> { if (webView != null) webView.evaluateJavascript("window.onMidiSearchResult && window.onMidiSearchResult(" + JSONObject.quote(payload) + ")", null); });
            }).start();
        }
        @JavascriptInterface public void downloadMidi(String id, String name) {
            new Thread(() -> {
                HttpURLConnection connection = null;
                String encoded = "";
                String error = null;
                try {
                    URL url = new URL("https://midisss.com/api.php?action=get_midi&id=" + URLEncoder.encode(id, "UTF-8"));
                    connection = (HttpURLConnection) url.openConnection();
                    connection.setRequestMethod("GET");
                    connection.setConnectTimeout(15000);
                    connection.setReadTimeout(25000);
                    connection.setRequestProperty("User-Agent", "HarmonicaPractice/1.0");
                    InputStream in = connection.getInputStream();
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192]; int n;
                    while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                    in.close();
                    encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
                } catch (Exception e) {
                    error = e.getMessage() == null ? "下载失败" : e.getMessage();
                } finally { if (connection != null) connection.disconnect(); }
                final String data = encoded;
                final String failure = error;
                runOnUiThread(() -> {
                    if (webView == null) return;
                    String js = "window.onMidiDownloadResult && window.onMidiDownloadResult(" + JSONObject.quote(id) + "," + JSONObject.quote(name) + "," + JSONObject.quote(data) + "," + (failure == null ? "null" : JSONObject.quote(failure)) + ")";
                    webView.evaluateJavascript(js, null);
                });
            }).start();
        }
        @JavascriptInterface public void stopOverlay() {
            stopService(new Intent(MainActivity.this, GameOverlayService.class));
        }
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        );
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST && filePathCallback != null) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                result = new Uri[]{data.getData()};
            }
            filePathCallback.onReceiveValue(result);
            filePathCallback = null;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (overlayPending && (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this))) {
            overlayPending = false;
            startService(new Intent(this, GameOverlayService.class));
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    public void onBackPressed() {
        if (webView != null) webView.evaluateJavascript(
            "if(window.autoTimer){clearInterval(window.autoTimer);window.autoTimer=null;} if(window.stopMidi)window.stopMidi();", null);
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (filePathCallback != null) {
            filePathCallback.onReceiveValue(null);
            filePathCallback = null;
        }
        if (overlayReceiver != null) { try { unregisterReceiver(overlayReceiver); } catch (Exception ignored) {} overlayReceiver = null; }
        stopService(new Intent(this, GameOverlayService.class));
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
