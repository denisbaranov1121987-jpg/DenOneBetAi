package com.denonebet.ai;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

public class MainActivity extends Activity {

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private static final int FILE_CHOOSER_REQUEST = 1001;

    private static final String FETCH_SHIM =
        "(function(){if(window.__dbBridge){return;}window.__dbBridge=true;"
      + "var of=window.fetch.bind(window);"
      + "window.fetch=function(input,init){try{"
      + "var url=(typeof input==='string')?input:((input&&input.url)||'');"
      + "if(!url||url.indexOf('file:')===0||url.indexOf('data:')===0||url.indexOf('blob:')===0){return of(input,init);}"
      + "url=String(url).split('gigachat.devices.sberbank.ru/api').join('api.giga.chat');"
      + "url=url.split('gigachat.devices.sberbank.ru').join('api.giga.chat');"
      + "if(!init&&typeof input!=='string'){return of(input,init);}"
      + "var method=(init&&init.method)||'GET';"
      + "var hh=(init&&init.headers)||{};"
      + "var headers={};"
      + "if(hh&&hh.forEach){hh.forEach(function(v,k){headers[k]=v;});}"
      + "else{for(var k in hh){if(Object.prototype.hasOwnProperty.call(hh,k)){headers[k]=hh[k];}}}"
      + "var body=(init&&init.body)||'';"
      + "if(body&&typeof body!=='string'){"
      + "if(typeof FormData!=='undefined'&&body instanceof FormData){return of(input,init);}"
      + "if(typeof Blob!=='undefined'&&body instanceof Blob){return of(input,init);}"
      + "if(typeof body==='object'){try{body=JSON.stringify(body);}catch(e){body=String(body);}}"
      + "else{body=String(body);}}"
      + "var raw=window.AndroidBridge.httpRequest(url,method,JSON.stringify(headers),(body==null?'':body));"
      + "var r=JSON.parse(raw);"
      + "if(r.error){return Promise.reject(new Error(r.error));}"
      + "return Promise.resolve(new Response(r.body||'',{status:Math.max(200,Math.min(599,r.status||200)),statusText:'ok',headers:{}}));"
      + "}catch(e){return Promise.reject(new Error(String((e&&e.message)||e)));}};"
      + "})();";

    private static final String STATE_RESTORE =
        "(function(){try{"
      + "var s=window.AndroidBridge.getPersist();"
      + "if(s&&s.length>2){var o=JSON.parse(s);"
      + "for(var k in o){if(Object.prototype.hasOwnProperty.call(o,k)){localStorage.setItem(k,o[k]);}}}"
      + "}catch(e){}})();";

    private static final String STATE_HOOKS =
        "(function(){if(window.__dbSave){return;}window.__dbSaveHook=true;"
      + "window.__dbSave=function(){try{window.AndroidBridge.persistState(JSON.stringify(localStorage));}catch(e){}};"
      + "setInterval(window.__dbSave,2000);"
      + "window.addEventListener('pagehide',window.__dbSave);"
      + "window.addEventListener('beforeunload',window.__dbSave);"
      + "document.addEventListener('visibilitychange',function(){if(document.hidden){window.__dbSave();}});"
      + "})();";

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);

        webView.addJavascriptInterface(new NativeBridge(), "AndroidBridge");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(FETCH_SHIM, null);
                view.evaluateJavascript(STATE_HOOKS, null);
                super.onPageFinished(view, url);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view,
                                             ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;
                Intent intent = params.createIntent();
                try {
                    startActivityForResult(intent, FILE_CHOOSER_REQUEST);
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }
        });

        String html = loadAndInjectHtml();
        if (html != null) {
            webView.loadDataWithBaseURL("file:///android_asset/", html, "text/html", "utf-8", null);
        } else {
            webView.loadUrl("file:///android_asset/denonebet_ai.html");
        }
    }

    private String loadAndInjectHtml() {
        try {
            InputStream is = getAssets().open("denonebet_ai.html");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            is.close();
            String html = new String(bos.toByteArray(), StandardCharsets.UTF_8);

            String inject = "<script>" + FETCH_SHIM + STATE_RESTORE + "</script>";
            int idx = html.toLowerCase().indexOf("<head>");
            if (idx >= 0) {
                int pos = idx + 6;
                html = html.substring(0, pos) + inject + html.substring(pos);
            } else {
                html = inject + html;
            }
            return html;
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (webView != null) {
            webView.evaluateJavascript("window.__dbSave&&window.__dbSave();", null);
        }
    }

    private class NativeBridge {
        @JavascriptInterface
        public String httpRequest(String url, String method, String headersJson, String body) {
            HttpURLConnection conn = null;
            try {
                if (url != null) {
                    url = url.replace("gigachat.devices.sberbank.ru/api", "api.giga.chat");
                    url = url.replace("gigachat.devices.sberbank.ru", "api.giga.chat");
                }
                conn = (HttpURLConnection) new URL(url).openConnection();

                if (conn instanceof javax.net.ssl.HttpsURLConnection) {
                    javax.net.ssl.HttpsURLConnection https = (javax.net.ssl.HttpsURLConnection) conn;
                    try {
                        javax.net.ssl.TrustManager[] tm = new javax.net.ssl.TrustManager[]{
                            new javax.net.ssl.X509TrustManager() {
                                public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType) {}
                                public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType) {}
                                public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                                    return new java.security.cert.X509Certificate[0];
                                }
                            }
                        };
                        javax.net.ssl.SSLContext sc = javax.net.ssl.SSLContext.getInstance("TLS");
                        sc.init(null, tm, new java.security.SecureRandom());
                        https.setSSLSocketFactory(sc.getSocketFactory());
                        https.setHostnameVerifier((hostname, session) -> true);
                    } catch (Exception ignored) {}
                }

                conn.setConnectTimeout(20000);
                conn.setReadTimeout(90000);
                conn.setRequestMethod(method == null || method.isEmpty() ? "GET" : method);
                conn.setRequestProperty("User-Agent", "DenOneBetAI/1.0 (Android)");

                boolean hasContentType = false;
                if (headersJson != null && !headersJson.isEmpty()) {
                    try {
                        JSONObject h0 = new JSONObject(headersJson);
                        Iterator<String> i0 = h0.keys();
                        while (i0.hasNext()) {
                            String k0 = i0.next();
                            if (k0 != null && k0.equalsIgnoreCase("content-type")) hasContentType = true;
                        }
                    } catch (Exception ignored) {}
                }
                if (!hasContentType && body != null && !body.isEmpty()) {
                    conn.setRequestProperty("Content-Type", "application/json");
                }

                if (headersJson != null && !headersJson.isEmpty()) {
                    JSONObject hs = new JSONObject(headersJson);
                    Iterator<String> it = hs.keys();
                    while (it.hasNext()) {
                        String k = it.next();
                        String v = hs.optString(k, "");
                        if (!v.isEmpty() && !k.equalsIgnoreCase("content-length")
                                && !k.equalsIgnoreCase("user-agent")
                                && !k.equalsIgnoreCase("content-type")) {
                            conn.setRequestProperty(k, v);
                        }
                    }
                }

                String diag = "";
                if (body != null && !body.isEmpty()
                        && !"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)) {

                    String jsonState;
                    if (isValidJson(body)) {
                        jsonState = "ok";
                    } else {
                        String fixed = repairJson(body);
                        if (fixed != null && isValidJson(fixed)) {
                            body = fixed;
                            jsonState = "починено";
                        } else {
                            jsonState = "не удалось починить";
                        }
                    }
                    diag = "JSON: " + jsonState;

                    conn.setDoOutput(true);
                    byte[] data = body.getBytes(StandardCharsets.UTF_8);
                    conn.setFixedLengthStreamingMode(data.length);
                    OutputStream os = conn.getOutputStream();
                    os.write(data);
                    os.flush();
                    os.close();
                }

                int code = conn.getResponseCode();
                InputStream is = null;
                try { is = conn.getInputStream(); } catch (Exception ignored) {
                    is = conn.getErrorStream();
                }
                String text = is == null ? "" : readStream(is);

                if (code >= 300) {
                    String start = (body == null || body.isEmpty())
                            ? "пусто"
                            : body.substring(0, Math.min(120, body.length()));
                    String tail = (body == null || body.length() <= 120)
                            ? ""
                            : body.substring(body.length() - Math.min(180, body.length()));
                    text = text + "\n\n[ДИАГНОСТИКА] " + method + " " + url
                            + (diag.isEmpty() ? "" : " | " + diag)
                            + " | начало тела: " + start
                            + (tail.isEmpty() ? "" : " | конец тела: " + tail);
                }

                JSONObject out = new JSONObject();
                out.put("status", code);
                out.put("body", text);
                return out.toString();
            } catch (Exception e) {
                try {
                    JSONObject out = new JSONObject();
                    String msg = e.getMessage() == null ? "network error" : e.getMessage();
                    out.put("error", msg + " [адрес: " + (url == null ? "?" : url) + "]");
                    return out.toString();
                } catch (Exception ignored) {
                    return "{\"error\":\"network error\"}";
                }
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

        private boolean isValidJson(String s) {
            try {
                new JSONTokener(s).nextValue();
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        // Чинит типовые повреждения JSON: неэкранированные переносы строк
        // внутри строк, U+2028/2029, лишние кавычки внутри текста промпта
        private String repairJson(String s) {
            try {
                StringBuilder sb = new StringBuilder(s.length() + 64);
                boolean inStr = false;
                int n = s.length();
                for (int i = 0; i < n; i++) {
                    char c = s.charAt(i);
                    if (!inStr) {
                        if (c == '"') { inStr = true; sb.append(c); }
                        else sb.append(c);
                        continue;
                    }
                    if (c == '\\') {
                        sb.append(c);
                        if (i + 1 < n) sb.append(s.charAt(++i));
                        continue;
                    }
                    if (c == '"') {
                        // кавычка внутри строки: закрывающая, только если дальше структурный символ
                        int j = i + 1;
                        while (j < n && Character.isWhitespace(s.charAt(j))) j++;
                        char nx = j < n ? s.charAt(j) : ' ';
                        if (nx == ',' || nx == ':' || nx == '}' || nx == ']') {
                            inStr = false;
                            sb.append(c);
                        } else {
                            sb.append('\\').append('"');
                        }
                        continue;
                    }
                    if (c == '\n') { sb.append("\\n"); continue; }
                    if (c == '\r') { continue; }
                    if (c == '\t') { sb.append("\\t"); continue; }
                    if (c == '\u2028') { sb.append("\\u2028"); continue; }
                    if (c == '\u2029') { sb.append("\\u2029"); continue; }
                    if (c < 0x20) {
                        sb.append(String.format(java.util.Locale.US, "\\u%04x", (int) c));
                        continue;
                    }
                    sb.append(c);
                }
                return sb.toString();
            } catch (Exception e) {
                return null;
            }
        }

        @JavascriptInterface
        public void persistState(String json) {
            if (json == null) return;
            getSharedPreferences("dbState", MODE_PRIVATE)
                    .edit()
                    .putString("localStorage", json)
                    .apply();
        }

        @JavascriptInterface
        public String getPersist() {
            return getSharedPreferences("dbState", MODE_PRIVATE)
                    .getString("localStorage", "");
        }

        private String readStream(InputStream is) throws Exception {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            is.close();
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILE_CHOOSER_REQUEST) {
            if (filePathCallback != null) {
                Uri[] results = null;
                if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                    results = new Uri[]{ data.getData() };
                }
                filePathCallback.onReceiveValue(results);
                filePathCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && webView != null && webView.canGoBack()) {
            webView.goBack();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
