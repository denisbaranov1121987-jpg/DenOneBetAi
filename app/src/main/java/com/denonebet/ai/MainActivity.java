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

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final String BUILD_TAG = "сборка 30.12.8";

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

    private void writeDiagFile(String text) {
        try {
            File dir = getExternalFilesDir(null);
            if (dir == null) dir = getFilesDir();
            File f = new File(dir, "db_diag.txt");
            FileWriter fw = new FileWriter(f, true);
            fw.write("=== " + new SimpleDateFormat("dd.MM HH:mm:ss", Locale.US).format(new Date()) + " ===\n");
            fw.write(text);
            fw.write("\n\n");
            fw.close();
        } catch (Exception ignored) {}
    }

    private String maskAuth(String v) {
        if (v == null) return "";
        if (v.length() <= 12) return "***";
        return v.substring(0, 8) + "...(" + v.length() + " симв.)";
    }

    private static class Resp { int code; String text; }

    private class NativeBridge {

        // Один HTTP-запрос с заданным телом и Content-Type
        private Resp doOnce(String url, String method, String headersJson,
                            String body, String contentType) throws Exception {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();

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

            if (contentType != null && !contentType.isEmpty()) {
                conn.setRequestProperty("Content-Type", contentType);
            }

            if (headersJson != null && !headersJson.isEmpty()) {
                JSONObject hs = new JSONObject(headersJson);
                Iterator<String> it = hs.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    String v = hs.optString(k, "");
                    if (v.isEmpty()) continue;
                    if (k.equalsIgnoreCase("content-length")) continue;
                    if (k.equalsIgnoreCase("user-agent")) continue;
                    if (k.equalsIgnoreCase("host")) continue;
                    if (k.equalsIgnoreCase("content-type")) continue;
                    if (k.equalsIgnoreCase("x-db-jsoncheck")) continue;
                    conn.setRequestProperty(k, v);
                }
            }

            boolean willSendBody = body != null && !body.isEmpty()
                    && !"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method);
            if (willSendBody) {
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
            conn.disconnect();

            Resp r = new Resp();
            r.code = code;
            r.text = text;
            return r;
        }

        @JavascriptInterface
        public String httpRequest(String url, String method, String headersJson, String body) {
            try {
                if (url != null) {
                    url = url.replace("gigachat.devices.sberbank.ru/api", "api.giga.chat");
                    url = url.replace("gigachat.devices.sberbank.ru", "api.giga.chat");
                }

                boolean willSendBody = body != null && !body.isEmpty()
                        && !"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method);
                boolean isGigaApi = url != null && url.contains("api.giga.chat");

                // Content-Type страницы (для не-giga адресов — oauth и прочих)
                boolean hasPageCT = false;
                String pageCT = "";
                if (headersJson != null && !headersJson.isEmpty()) {
                    try {
                        JSONObject h0 = new JSONObject(headersJson);
                        Iterator<String> i0 = h0.keys();
                        while (i0.hasNext()) {
                            String k0 = i0.next();
                            if (k0 != null && k0.equalsIgnoreCase("content-type")) {
                                hasPageCT = true;
                                pageCT = h0.optString(k0, "");
                            }
                        }
                    } catch (Exception ignored) {}
                }

                // Готовим тело: для giga — хвост + строгая нормализация
                String baseBody = body;
                if (willSendBody && isGigaApi) {
                    String norm = normalizeJson(baseBody);
                    if (norm != null) baseBody = norm;
                }

                // Лестница вариантов: {тело, Content-Type, подпись}
                List<String[]> variants = new ArrayList<>();
                if (willSendBody && isGigaApi) {
                    variants.add(new String[]{baseBody, "application/json; charset=UTF-8", "как есть"});
                    String flat = flattenContent(baseBody);
                    if (flat != null && !flat.equals(baseBody)) {
                        variants.add(new String[]{flat, "application/json; charset=UTF-8", "content строкой"});
                    }
                    variants.add(new String[]{baseBody, "application/json", "без charset"});
                } else {
                    String ct = willSendBody
                            ? (hasPageCT && !pageCT.isEmpty() ? pageCT : null)
                            : null;
                    variants.add(new String[]{body, ct, "как есть"});
                }

                Resp last = null;
                StringBuilder attemptLog = new StringBuilder();
                for (int i = 0; i < variants.size(); i++) {
                    String[] v = variants.get(i);
                    try {
                        last = doOnce(url, method, headersJson, v[0], v[1]);
                        attemptLog.append("Попытка ").append(i + 1).append(" (").append(v[2])
                                .append("): код ").append(last.code).append("\n");
                        if (last.code < 300) {
                            if (i > 0 || variants.size() > 1) {
                                writeDiagFile(BUILD_TAG + "\n" + method + " " + url
                                        + "\nУСПЕХ на попытке: " + v[2] + "\n" + attemptLog);
                            }
                            JSONObject out = new JSONObject();
                            out.put("status", last.code);
                            out.put("body", last.text);
                            return out.toString();
                        }
                    } catch (Exception e) {
                        attemptLog.append("Попытка ").append(i + 1).append(" (").append(v[2])
                                .append("): исключение ").append(e.getMessage()).append("\n");
                        last = null;
                    }
                }

                // Все попытки неуспешны: лог в файл + краткая плашка
                StringBuilder fileText = new StringBuilder();
                fileText.append(BUILD_TAG).append("\n").append(method).append(" ").append(url).append("\n");
                fileText.append("Заголовки запроса:\n");
                if (headersJson != null && !headersJson.isEmpty()) {
                    try {
                        JSONObject hs = new JSONObject(headersJson);
                        Iterator<String> it = hs.keys();
                        while (it.hasNext()) {
                            String k = it.next();
                            String v = hs.optString(k, "");
                            if (k == null) continue;
                            if (k.equalsIgnoreCase("authorization")) v = maskAuth(v);
                            fileText.append("  ").append(k).append(": ").append(v).append("\n");
                        }
                    } catch (Exception ignored) {}
                }
                if (baseBody != null) {
                    fileText.append("Тело запроса (полное):\n").append(baseBody).append("\n");
                }
                fileText.append(attemptLog);
                if (last != null) {
                    fileText.append("Ответ последней попытки (код ").append(last.code).append("):\n").append(last.text).append("\n");
                }
                writeDiagFile(fileText.toString());

                String pill = "[ДИАГНОСТИКА " + BUILD_TAG + "] "
                        + "попробовано: " + attemptLog.toString().replace("\n", "; ")
                        + "\nПОЛНЫЙ ЛОГ В ФАЙЛЕ: Android/data/com.denonebet.ai/files/db_diag.txt";
                if (last != null) {
                    pill = last.text + "\n\n" + pill;
                }
                return "{\"error\":" + JSONObject.quote(pill) + "}";
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "network error" : e.getMessage();
                writeDiagFile(BUILD_TAG + "\nИСКЛЮЧЕНИЕ: " + msg + "\nадрес: " + url + "\n");
                return "{\"error\":" + JSONObject.quote(msg + " [" + BUILD_TAG + "]") + "}";
            }
        }

        // GigaChat ждёт content строкой, а не массивом частей (стиль OpenAI).
        // Разворачиваем текстовые части в строку; запросы с картинками не трогаем
        private String flattenContent(String s) {
            try {
                Object o = new JSONTokener(s).nextValue();
                if (!(o instanceof JSONObject)) return null;
                JSONObject root = (JSONObject) o;
                Object msgsObj = root.opt("messages");
                if (!(msgsObj instanceof JSONArray)) return null;
                JSONArray msgs = (JSONArray) msgsObj;
                boolean changed = false;
                for (int i = 0; i < msgs.length(); i++) {
                    Object mObj = msgs.opt(i);
                    if (!(mObj instanceof JSONObject)) continue;
                    JSONObject m = (JSONObject) mObj;
                    Object cObj = m.opt("content");
                    if (!(cObj instanceof JSONArray)) continue;
                    JSONArray parts = (JSONArray) cObj;
                    StringBuilder sbText = new StringBuilder();
                    boolean hasImage = false;
                    for (int j = 0; j < parts.length(); j++) {
                        Object p = parts.opt(j);
                        if (p instanceof JSONObject) {
                            JSONObject pj = (JSONObject) p;
                            if ("text".equalsIgnoreCase(pj.optString("type"))) {
                                if (sbText.length() > 0) sbText.append("\n");
                                sbText.append(pj.optString("text", ""));
                            } else {
                                hasImage = true;
                            }
                        }
                    }
                    if (hasImage) return null;
                    m.put("content", sbText.toString());
                    changed = true;
                }
                return changed ? root.toString() : null;
            } catch (Exception e) {
                return null;
            }
        }

        private String normalizeJson(String s) {
            try {
                Object parsed = new JSONTokener(s).nextValue();
                if (parsed instanceof JSONObject) return ((JSONObject) parsed).toString();
                if (parsed instanceof JSONArray) return ((JSONArray) parsed).toString();
                return null;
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
