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
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class MainActivity extends Activity {
    public static final String ACTION_OVERLAY_CONTROL = GameOverlayService.ACTION_CONTROL;
    private BroadcastReceiver overlayReceiver;
    private boolean overlayPending = false;
    private boolean overlayEnabled = false;
    private static final int FILE_CHOOSER_REQUEST = 1001;
    private static final int MATERIAL_PACK_REQUEST = 1002;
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
                if (GameOverlayService.ACTION_CLOSED.equals(intent.getAction())) { overlayEnabled = false; if (webView != null) webView.evaluateJavascript("window.overlayWasClosed && window.overlayWasClosed()", null); return; }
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


        private String parseMidiShowResults(String html) throws Exception {
            String lower = html == null ? "" : html.toLowerCase(java.util.Locale.ROOT);
            if (lower.contains("cf-chl-") || lower.contains("cloudflare") ||
                lower.contains("just a moment") || lower.contains("attention required")) {
                throw new Exception("MidiShow 启用了网页安全验证，应用内暂时无法读取搜索结果。可点击“浏览器打开 MidiShow”手动搜索。");
            }
            org.json.JSONArray items = new org.json.JSONArray();
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(
                "<a[^>]+href=[\\\"']([^\\\"']*/midi/[^\\\"']+)[\\\"'][^>]*>(.*?)</a>",
                java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL).matcher(html == null ? "" : html);
            java.util.HashSet<String> seen = new java.util.HashSet<>();
            while (matcher.find() && items.length() < 20) {
                String href = matcher.group(1).replace("&amp;", "&");
                String title = matcher.group(2).replaceAll("<[^>]+>", " ")
                    .replace("&nbsp;", " ").replace("&#39;", "'").replace("&amp;", "&")
                    .replaceAll("\\s+", " ").trim();
                if (title.length() < 2 || title.length() > 100 || href.contains("/download")) continue;
                if (href.startsWith("//")) href = "https:" + href;
                else if (href.startsWith("/")) href = "https://www.midishow.com" + href;
                if (!href.startsWith("https://www.midishow.com/midi/") || !seen.add(href)) continue;
                org.json.JSONObject item = new org.json.JSONObject();
                item.put("id", href);
                item.put("url", href);
                item.put("name", title);
                item.put("notes", "MidiShow · 请在网站内按其规则获取下载权限");
                items.put(item);
            }
            if (items.length() == 0) {
                throw new Exception("没有解析到曲目。网站页面结构可能已变化，或当前网络返回了验证页；可改用浏览器搜索。");
            }
            return items.toString();
        }

    public class OverlayBridge {
        @JavascriptInterface public void chooseMaterialPack() {
            runOnUiThread(() -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("application/zip");
                intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
                try { startActivityForResult(intent, MATERIAL_PACK_REQUEST); }
                catch (Exception e) { if (webView != null) webView.evaluateJavascript("window.onMaterialPackResult && window.onMaterialPackResult(''," + JSONObject.quote("无法打开文件选择器") + ")", null); }
            });
        }
        @JavascriptInterface public void startOverlay() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(MainActivity.this)) {
                    Intent permission = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + getPackageName()));
                    overlayPending = true;
                    startActivity(permission);
                    return;
                }
                overlayEnabled = true;
                Intent start = new Intent(MainActivity.this, GameOverlayService.class); start.setAction(GameOverlayService.ACTION_START);
                startService(start);
            });
        }
        @JavascriptInterface public void updateOverlay(String chartData) {
            if (!overlayEnabled) return;
            Intent i = new Intent(MainActivity.this, GameOverlayService.class);
            i.setAction(GameOverlayService.ACTION_UPDATE);
            i.putExtra(GameOverlayService.EXTRA_DATA, chartData);
            i.putExtra(GameOverlayService.EXTRA_CURRENT, current);
            i.putExtra(GameOverlayService.EXTRA_NEXT, next);
            i.putExtra(GameOverlayService.EXTRA_PROGRESS, progress);
            i.putExtra(GameOverlayService.EXTRA_PAUSED, paused);
            try { startService(i); } catch (Exception ignored) {}
        }
        @JavascriptInterface public void openUrl(String url) {
            try { Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)); startActivity(i); } catch (Exception ignored) {}
        }
        @JavascriptInterface public void searchMidi(String query, String source) {
            new Thread(() -> {
                HttpURLConnection connection = null;
                String result;
                try {
                    String encoded = URLEncoder.encode(query, "UTF-8");
                    URL url = new URL("midishow".equals(source) ? "https://www.midishow.com/search/result?q=" + encoded + "&sort=default" : "https://midisss.com/api.php?action=search&q=" + encoded);
                    connection = (HttpURLConnection) url.openConnection();
                    connection.setRequestMethod("GET");
                    connection.setConnectTimeout(12000);
                    connection.setReadTimeout(18000);
                    connection.setRequestProperty("Accept", "midishow".equals(source) ? "text/html,application/xhtml+xml" : "application/json");
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
                    int status = connection.getResponseCode();
                    InputStream in = status >= 200 && status < 400 ? connection.getInputStream() : connection.getErrorStream();
                    if (in == null) throw new Exception("服务器 HTTP " + status);
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192]; int n;
                    while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                    in.close();
                    result = out.toString("UTF-8");
                    if (status < 200 || status >= 400) {
                        throw new Exception("搜索服务返回 HTTP " + status + (result.length() > 180 ? "：" + result.substring(0,180) : "：" + result));
                    }
                    if ("midishow".equals(source)) {
                        result = parseMidiShowResults(result);
                    } else {
                        org.json.JSONArray validated = new org.json.JSONArray(result);
                        result = validated.toString();
                    }
                } catch (Exception e) {
                    result = "{\"error\":" + JSONObject.quote(e.getMessage() == null ? "网络连接失败" : e.getMessage()) + "}";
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
                    URL url = new URL(id.startsWith("http://") || id.startsWith("https://") ? id : "https://midisss.com/api.php?action=get_midi&id=" + URLEncoder.encode(id, "UTF-8"));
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
                    byte[] downloaded = out.toByteArray();
                    if (downloaded.length > 8 && downloaded[0] == '<') {
                        String page = new String(downloaded, "UTF-8");
                        java.util.regex.Matcher midiLink = java.util.regex.Pattern.compile("(/midi/file/[0-9]+\\.mid|https?://[^\\s\\\" ]+\\.mid)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(page);
                        if (midiLink.find()) {
                            String direct = midiLink.group(1);
                            if (direct.startsWith("/")) direct = "https://www.midishow.com" + direct;
                            connection.disconnect();
                            connection = (HttpURLConnection) new URL(direct).openConnection();
                            connection.setConnectTimeout(15000);
                            connection.setReadTimeout(25000);
                            connection.setRequestProperty("User-Agent", "HarmonicaPractice/1.0");
                            in = connection.getInputStream();
                            out = new ByteArrayOutputStream();
                            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                            in.close();
                            downloaded = out.toByteArray();
                        } else {
                            throw new Exception("该曲目可能需要 MidiShow 登录或积分下载，请在详情页确认");
                        }
                    }
                    if (downloaded.length < 14 || downloaded[0] != 'M' || downloaded[1] != 'T' || downloaded[2] != 'h' || downloaded[3] != 'd') {
                        throw new Exception("来源未返回有效 MIDI 文件，可能需要登录/积分或下载地址已变化");
                    }
                    encoded = Base64.encodeToString(downloaded, Base64.NO_WRAP);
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
            overlayEnabled = false;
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
        if (requestCode == MATERIAL_PACK_REQUEST) {
            if (resultCode != RESULT_OK || data == null || data.getData() == null) {
                if (webView != null) webView.evaluateJavascript("window.onMaterialPackResult && window.onMaterialPackResult(''," + JSONObject.quote("已取消选择") + ")", null);
                return;
            }
            new Thread(() -> {
                String payload = ""; String failure = null;
                try (InputStream raw = getContentResolver().openInputStream(data.getData());
                     ZipInputStream zip = new ZipInputStream(raw)) {
                    if (raw == null) throw new Exception("无法读取所选文件");
                    JSONObject files = new JSONObject(); String info = null; int total = 0; ZipEntry entry;
                    byte[] buffer = new byte[8192];
                    while ((entry = zip.getNextEntry()) != null) {
                        if (entry.isDirectory()) continue;
                        String path = entry.getName().replace('\\', '/');
                        String lower = path.toLowerCase(java.util.Locale.ROOT);
                        boolean png = lower.endsWith(".png");
                        boolean yml = lower.endsWith("info.yml") || lower.endsWith("info.yaml");
                        if (!png && !yml) continue;
                        ByteArrayOutputStream out = new ByteArrayOutputStream(); int n;
                        while ((n = zip.read(buffer)) != -1) {
                            total += n;
                            if (out.size() + n > 6 * 1024 * 1024 || total > 12 * 1024 * 1024) throw new Exception("材质包文件过大（单文件 6MB、总计 12MB 上限）");
                            out.write(buffer, 0, n);
                        }
                        byte[] bytes = out.toByteArray();
                        if (png) files.put(path, Base64.encodeToString(bytes, Base64.NO_WRAP));
                        else info = new String(bytes, "UTF-8");
                    }
                    JSONObject result = new JSONObject(); result.put("files", files); result.put("info", info == null ? "" : info);
                    payload = result.toString();
                    if (files.length() == 0) throw new Exception("ZIP 中没有 PNG 图片素材");
                } catch (Exception e) { failure = e.getMessage() == null ? "材质包读取失败" : e.getMessage(); }
                final String json = payload; final String error = failure;
                runOnUiThread(() -> { if (webView != null) webView.evaluateJavascript("window.onMaterialPackResult && window.onMaterialPackResult(" + JSONObject.quote(json) + "," + (error == null ? "null" : JSONObject.quote(error)) + ")", null); });
            }).start();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (overlayPending && (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this))) {
            overlayPending = false;
            overlayEnabled = true; Intent start = new Intent(this, GameOverlayService.class); start.setAction(GameOverlayService.ACTION_START); startService(start);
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
