package com.denonebet.ai;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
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
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private static final String BUILD_TAG = "сборка 31.12.4";

    private static final boolean isServerHiccup(int code) {
        return code == 502 || code == 503 || code == 504;
    }
    private static final long RETRY_PAUSE_MS = 10000;
    private static final int RETRY_COUNT = 2;

    // Модели, умеющие анализировать изображения (по документации Сбера):
    // у GigaChat-2 (Lite) анализа изображений НЕТ, отсюда 422.
    private static final String[] VISION_MODELS = {
            "GigaChat-2-Max", "GigaChat-3-Ultra", "GigaChat-2-Pro"
    };
    private static final String TEXT_MODEL = "GigaChat-2";

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private static final int FILE_CHOOSER_REQUEST = 1001;

    private static final String FETCH_SHIM =
        "(function(){if(window.__dbBridge){return;}window.__dbBridge=true;"
      + "var of=window.fetch.bind(window);"
      + "window.fetch=function(input,init){try{"
      + "var url=(typeof input==='string')?input:((input&&input.url)||'');"
      + "if(!url||url.indexOf('file:')===0||url.indexOf('data:')===0||url.indexOf('blob:')===0){return of(input,init);}"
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

    private static final String JS_DIAG =
        "(function(){try{"
      + "var out='bridge='+(typeof window.AndroidBridge!=='undefined'&&window.AndroidBridge!==null);"
      + "var names=[];for(var i=0;i<localStorage.length;i++){names.push(localStorage.key(i));}"
      + "out+=' keys='+names.length+' ['+names.join(',')+']';"
      + "for(var j=0;j<names.length;j++){"
      + "var v=localStorage.getItem(names[j]);"
      + "if(v&&v.length>60){v=v.substring(0,8)+'...('+v.length+')';}"
      + "out+='\\n'+names[j]+'='+v;}"
      + "if(window.AndroidBridge&&window.AndroidBridge.getPersist){"
      + "var p=window.AndroidBridge.getPersist();"
      + "out+='\\npersist.len='+(p?p.length:0);}"
      + "if(window.AndroidBridge&&window.AndroidBridge.diagLog){window.AndroidBridge.diagLog(out);}"
      + "}catch(e){try{window.AndroidBridge.diagLog('JS_DIAG error: '+e);}catch(e2){}}})();";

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
                view.evaluateJavascript(STATE_RESTORE, null);
                view.evaluateJavascript(STATE_HOOKS, null);
                view.evaluateJavascript(JS_DIAG, null);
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

    private void trustAll(javax.net.ssl.HttpsURLConnection https) {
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

    private class NativeBridge {

        // Локальные скриншоты: id -> {mime, base64, fileId (или "")}.
        // fileId непустой, когда картинка успешно загружена в /v1/files.
        private final Map<String, String[]> pendingImages = new HashMap<String, String[]>();
        private int imgCounter = 0;

        private Resp doOnceBytes(String url, String method, Map<String, String> headers,
                                 byte[] data, String contentType) throws Exception {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();

            if (conn instanceof javax.net.ssl.HttpsURLConnection) {
                trustAll((javax.net.ssl.HttpsURLConnection) conn);
            }

            conn.setConnectTimeout(20000);
            conn.setReadTimeout(120000);
            conn.setRequestMethod(method == null || method.isEmpty() ? "GET" : method);
            conn.setRequestProperty("User-Agent", "DenOneBetAI/1.0 (Android)");

            if (contentType != null && !contentType.isEmpty()) {
                conn.setRequestProperty("Content-Type", contentType);
            }
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    String k = e.getKey();
                    if (k == null) continue;
                    if (k.equalsIgnoreCase("content-length")) continue;
                    if (k.equalsIgnoreCase("user-agent")) continue;
                    if (k.equalsIgnoreCase("host")) continue;
                    if (k.equalsIgnoreCase("content-type")) continue;
                    if (k.equalsIgnoreCase("x-db-jsoncheck")) continue;
                    conn.setRequestProperty(k, e.getValue());
                }
            }

            boolean willSendBody = data != null && data.length > 0
                    && !"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method);
            if (willSendBody) {
                conn.setDoOutput(true);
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

        private Resp doOnce(String url, String method, String headersJson,
                            String body, String contentType) throws Exception {
            Map<String, String> hs = new HashMap<String, String>();
            if (headersJson != null && !headersJson.isEmpty()) {
                try {
                    JSONObject js = new JSONObject(headersJson);
                    Iterator<String> it = js.keys();
                    while (it.hasNext()) {
                        String k = it.next();
                        String v = js.optString(k, "");
                        if (!v.isEmpty()) hs.put(k, v);
                    }
                } catch (Exception ignored) {}
            }
            byte[] data = body == null ? null : body.getBytes(StandardCharsets.UTF_8);
            return doOnceBytes(url, method, hs, data, contentType);
        }

        // Подмена локальных id на data-URI (резервный путь, если аплоад не удался)
        private String substituteImages(String body) {
            if (body == null) return body;
            if (!body.contains("dbimg_")) return body;
            String result = body;
            for (Map.Entry<String, String[]> e : pendingImages.entrySet()) {
                String id = e.getKey();
                String mime = e.getValue()[0];
                String b64 = e.getValue()[1];
                String uri = "data:" + mime + ";base64," + b64;

                result = result.replace("{\"id\":\"" + id + "\"}", "{\"url\":\"" + uri + "\"}");
                result = result.replace("{ \"id\": \"" + id + "\" }", "{ \"url\": \"" + uri + "\" }");
                result = result.replace("\"" + id + "\"", "\"" + uri + "\"");
            }
            return result;
        }

        // Замена image_url с локальным id на поле attachments с id файла из хранилища.
        // Ровно как в документации: content становится строкой, картинка — в attachments.
        private String transformBody(String s, StringBuilder usedLog) {
            try {
                Object o = new JSONTokener(s).nextValue();
                if (!(o instanceof JSONObject)) return s;
                JSONObject root = (JSONObject) o;
                JSONArray msgs = root.optJSONArray("messages");
                if (msgs == null) return s;
                boolean changed = false;
                for (int i = 0; i < msgs.length(); i++) {
                    JSONObject m = msgs.optJSONObject(i);
                    if (m == null) continue;
                    JSONArray parts = m.optJSONArray("content");
                    if (parts == null) continue;
                    StringBuilder sbText = new StringBuilder();
                    JSONArray atts = new JSONArray();
                    boolean hasImage = false;
                    for (int j = 0; j < parts.length(); j++) {
                        JSONObject p = parts.optJSONObject(j);
                        if (p == null) continue;
                        if ("text".equalsIgnoreCase(p.optString("type"))) {
                            if (sbText.length() > 0) sbText.append("\n");
                            sbText.append(p.optString("text", ""));
                        } else if ("image_url".equalsIgnoreCase(p.optString("type"))) {
                            JSONObject iu = p.optJSONObject("image_url");
                            String u = iu == null ? "" : iu.optString("url", "");
                            if (u.startsWith("dbimg_")) {
                                String[] rec = pendingImages.get(u);
                                if (rec != null && rec[2] != null && !rec[2].isEmpty()) {
                                    atts.put(rec[2]);
                                    hasImage = true;
                                }
                            }
                        }
                    }
                    if (hasImage) {
                        m.put("content", sbText.toString());
                        m.put("attachments", atts);
                        if (usedLog != null) {
                            usedLog.append("сообщение ").append(i + 1)
                                    .append(" -> ").append(atts.join(","));
                        }
                        changed = true;
                    }
                }
                return changed ? root.toString() : s;
            } catch (Exception e) {
                return s;
            }
        }

        private String setModel(String s, String model) {
            try {
                Object o = new JSONTokener(s).nextValue();
                if (o instanceof JSONObject) {
                    JSONObject r = (JSONObject) o;
                    r.put("model", model);
                    return r.toString();
                }
            } catch (Exception ignored) {}
            return s;
        }

        private String asciiEscape(String s) {
            if (s == null) return null;
            StringBuilder sb = new StringBuilder(s.length() + 32);
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c < 0x80) {
                    sb.append(c);
                } else {
                    sb.append(String.format(Locale.US, "\\u%04x", (int) c));
                }
            }
            return sb.toString();
        }

        private String shorten(String s, int max) {
            if (s == null) return "";
            return s.length() <= max ? s : s.substring(0, max) + "...(обрезано)";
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
        public String httpRequest(String url, String method, String headersJson, String body) {
            try {
                boolean willSendBody = body != null && !body.isEmpty()
                        && !"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method);
                boolean isGigaApi = url != null
                        && (url.contains("api.giga.chat") || url.contains("gigachat.devices.sberbank.ru"));

                String baseBody = body;
                if (willSendBody && isGigaApi) {
                    String norm = normalizeJson(baseBody);
                    if (norm != null) baseBody = norm;
                    if (baseBody.contains("dbimg_")) {
                        StringBuilder usedLog = new StringBuilder();
                        String transformed = transformBody(baseBody, usedLog);
                        if (!transformed.contains("dbimg_")) {
                            baseBody = transformed;
                            writeDiagFile(BUILD_TAG + "\nКАРТИНКА ЧЕРЕЗ attachments: "
                                    + usedLog + "\n");
                        } else {
                            baseBody = substituteImages(baseBody);
                            writeDiagFile(BUILD_TAG + "\nАПЛОД НЕ УДАЛСЯ — резервный путь data-URI\n");
                        }
                    }
                }

                String canon = url;
                if (canon != null && canon.contains("api.giga.chat")) {
                    canon = canon.replace("api.giga.chat/v1", "gigachat.devices.sberbank.ru/api/v1");
                    canon = canon.replace("api.giga.chat", "gigachat.devices.sberbank.ru");
                }

                List<String[]> attempts = new ArrayList<String[]>();
                if (willSendBody && isGigaApi) {
                    String ct = "application/json";
                    if (baseBody.contains("\"attachments\"")) {
                        // Запрос с картинкой: перебираем только vision-модели
                        for (String vm : VISION_MODELS) {
                            attempts.add(new String[]{url, setModel(baseBody, vm), ct,
                                    "шлюз, модель " + vm});
                        }
                        for (String vm : VISION_MODELS) {
                            attempts.add(new String[]{canon, setModel(baseBody, vm), ct,
                                    "канон, модель " + vm});
                        }
                    } else if (baseBody.contains("data:image")) {
                        // Резервный путь (data-URI): прежние варианты тела
                        attempts.add(new String[]{url, baseBody, ct, "шлюз, как есть"});
                        attempts.add(new String[]{url, asciiEscape(baseBody), ct, "шлюз, ASCII"});
                        attempts.add(new String[]{canon, baseBody, ct, "канон, как есть"});
                        attempts.add(new String[]{canon, asciiEscape(baseBody), ct, "канон, ASCII"});
                    } else {
                        attempts.add(new String[]{url, baseBody, ct, "шлюз, как есть"});
                    }
                } else {
                    attempts.add(new String[]{url, body, null, "как есть"});
                }

                Resp last = null;
                StringBuilder attemptLog = new StringBuilder();
                for (int i = 0; i < attempts.size(); i++) {
                    String[] v = attempts.get(i);
                    for (int tryNo = 1; tryNo <= RETRY_COUNT; tryNo++) {
                        try {
                            last = doOnce(v[0], method, headersJson, v[1], v[2]);
                            attemptLog.append("Попытка ").append(i + 1).append(".").append(tryNo)
                                    .append(" (").append(v[3]).append("): ").append(v[0])
                                    .append(" -> код ").append(last.code)
                                    .append(" | ответ: ").append(shorten(last.text, 300)).append("\n");
                            if (last.code < 300) {
                                writeDiagFile(BUILD_TAG + "\nУСПЕХ на попытке: " + v[3]
                                        + "\nАдрес: " + v[0]
                                        + "\nТело (отправлено): длина=" + v[1].length()
                                        + "\n" + attemptLog);
                                JSONObject out = new JSONObject();
                                out.put("status", last.code);
                                out.put("body", last.text);
                                return out.toString();
                            }
                            if (isServerHiccup(last.code) && tryNo < RETRY_COUNT) {
                                attemptLog.append("  сервер 5xx, пауза ")
                                        .append(RETRY_PAUSE_MS / 1000).append(" с...\n");
                                Thread.sleep(RETRY_PAUSE_MS);
                                continue;
                            }
                            break;
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                            break;
                        } catch (Exception e) {
                            attemptLog.append("Попытка ").append(i + 1).append(".").append(tryNo)
                                    .append(" (").append(v[3]).append("): ").append(v[0])
                                    .append(" -> исключение ").append(e.getMessage()).append("\n");
                            last = null;
                        }
                    }
                }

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
                fileText.append("Тело (исходное):\n").append(shorten(body, 4000)).append("\n");
                fileText.append(attemptLog);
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

        private String compressImage(String dataUrl) {
            try {
                String b64 = dataUrl == null ? "" : dataUrl;
                if (b64.startsWith("data:")) {
                    int comma = b64.indexOf(',');
                    if (comma >= 0) b64 = b64.substring(comma + 1);
                }
                if (b64.isEmpty()) return null;
                byte[] raw = Base64.decode(b64, Base64.DEFAULT);
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
                int w = opts.outWidth;
                int h = opts.outHeight;
                if (w <= 0 || h <= 0) return null;
                Bitmap bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length);
                if (bmp == null) return null;
                int maxSide = Math.max(w, h);
                int target = 1280;
                if (maxSide > target) {
                    float scale = (float) target / maxSide;
                    Matrix m = new Matrix();
                    m.postScale(scale, scale);
                    Bitmap scaled = Bitmap.createBitmap(bmp, 0, 0, w, h, m, true);
                    bmp.recycle();
                    bmp = scaled;
                }
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.JPEG, 70, bos);
                bmp.recycle();
                String out = "data:image/jpeg;base64,"
                        + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
                writeDiagFile(BUILD_TAG + "\nСЖАТО: было " + b64.length()
                        + " симв. base64, стало " + out.length() + "\n");
                return out;
            } catch (Exception e) {
                writeDiagFile(BUILD_TAG + "\nСЖАТИЕ НЕ УДАЛОСЬ: " + e.getMessage() + "\n");
                return null;
            }
        }

        private String extractFileId(String resp) {
            try {
                Object o = new JSONTokener(resp).nextValue();
                if (o instanceof JSONObject) {
                    return ((JSONObject) o).optString("id", "");
                }
            } catch (Exception ignored) {}
            return "";
        }

        // Приём скриншота из JS: сжатие, multipart-загрузка в /v1/files
        // (purpose=general), при неудаче — локальный резерв data-URI.
        @JavascriptInterface
        public String uploadFile(String url, String auth, String dataUrl) {
            try {
                String compressed = compressImage(dataUrl);
                String payload = compressed != null ? compressed : dataUrl;
                String b64 = payload == null ? "" : payload;
                String mime = "image/jpeg";
                if (b64.startsWith("data:")) {
                    int semi = b64.indexOf(';');
                    int comma = b64.indexOf(',');
                    if (semi > 0 && semi < b64.length()) mime = b64.substring(5, semi);
                    if (comma >= 0) b64 = b64.substring(comma + 1);
                }
                if (b64.isEmpty()) {
                    return "{\"error\":" + JSONObject.quote("Пустой скриншот") + "}";
                }

                byte[] fileBytes = Base64.decode(b64, Base64.DEFAULT);

                String boundary = "----dbFormBoundary" + System.currentTimeMillis();
                ByteArrayOutputStream mb = new ByteArrayOutputStream();
                mb.write(("--" + boundary + "\r\n"
                        + "Content-Disposition: form-data; name=\"file\"; filename=\"screenshot.jpg\"\r\n"
                        + "Content-Type: " + mime + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                mb.write(fileBytes);
                mb.write(("\r\n--" + boundary + "\r\n"
                        + "Content-Disposition: form-data; name=\"purpose\"\r\n\r\ngeneral\r\n"
                        + "--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
                byte[] multipart = mb.toByteArray();
                String ct = "multipart/form-data; boundary=" + boundary;

                Map<String, String> hs = new HashMap<String, String>();
                if (auth != null && !auth.isEmpty()) {
                    hs.put("Authorization", auth);
                }

                String gw = "https://api.giga.chat/v1/files";
                String canonUrl = "https://gigachat.devices.sberbank.ru/api/v1/files";
                String[] hosts = {gw, canonUrl};
                StringBuilder log = new StringBuilder();
                for (String u : hosts) {
                    try {
                        Resp r = doOnceBytes(u, "POST", hs, multipart, ct);
                        log.append("АПЛОД: ").append(u)
                                .append(" -> код ").append(r.code)
                                .append(" | ответ: ").append(shorten(r.text, 300)).append("\n");
                        if (r.code < 300) {
                            String id = extractFileId(r.text);
                            if (id != null && !id.isEmpty()) {
                                writeDiagFile(BUILD_TAG + "\nФАЙЛ ЗАГРУЖЕН: " + id + "\n" + log);
                                return "{\"id\":" + JSONObject.quote(id) + "}";
                            }
                        }
                    } catch (Exception e) {
                        log.append("АПЛОД: ").append(u)
                                .append(" -> исключение ").append(e.getMessage()).append("\n");
                    }
                }

                // Резерв: картинка остаётся локально и уйдёт data-URI
                String id = "dbimg_" + (++imgCounter);
                pendingImages.put(id, new String[]{mime, b64, ""});
                writeDiagFile(BUILD_TAG + "\nАПЛОД НЕ УДАЛСЯ — резерв локально: " + id + "\n" + log);
                JSONObject out = new JSONObject();
                out.put("id", id);
                out.put("object", "file");
                out.put("filename", "screenshot.jpg");
                out.put("size", fileBytes.length);
                out.put("created_at", System.currentTimeMillis() / 1000);
                return out.toString();
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "upload error" : e.getMessage();
                writeDiagFile(BUILD_TAG + "\nСКРИНШОТ — ИСКЛЮЧЕНИЕ: " + msg + "\n");
                return "{\"error\":" + JSONObject.quote(msg + " [" + BUILD_TAG + "]") + "}";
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

        @JavascriptInterface
        public void diagLog(String text) {
            writeDiagFile("JS-ДИАГНОСТИКА\n" + (text == null ? "пусто" : text));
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
