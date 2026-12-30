package com.denonebet.ai;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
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

    private static final String BUILD_TAG = "сборка 31.12.2";

    private static final boolean isServerHiccup(int code) {
        return code == 502 || code == 503 || code == 504;
    }
    private static final long RETRY_PAUSE_MS = 10000;
    private static final int RETRY_COUNT = 2;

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

        // Реестр скриншотов: id -> {mime, b64, uploaded("1"/"0"), fileId}.
        // Основной путь — настоящий multipart-аплоад в POST /v1/files с
        // purpose="general" (как требует документация GigaChat), а в чат-запросе
        // картинка передаётся полем attachments с id файла из хранилища.
        // Если загрузка не удалась — fallback на data-URI внутри тела запроса.
        private final Map<String, String[]> pendingImages = new HashMap<String, String[]>();
        private int imgCounter = 0;

        private Resp doOnce(String url, String method, String headersJson,
                            String body, String contentType) throws Exception {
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

        // Multipart-загрузка файла в хранилище GigaChat (purpose="general").
        private Resp uploadOnce(String url, String token, byte[] fileBytes,
                                String mime) throws Exception {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();

            if (conn instanceof javax.net.ssl.HttpsURLConnection) {
                trustAll((javax.net.ssl.HttpsURLConnection) conn);
            }

            conn.setConnectTimeout(20000);
            conn.setReadTimeout(60000);
            conn.setRequestMethod("POST");
            conn.setRequestProperty("User-Agent", "DenOneBetAI/1.0 (Android)");
            conn.setRequestProperty("Authorization", token);
            conn.setRequestProperty("Accept", "application/json");

            String boundary = "----DenOneBet" + System.currentTimeMillis();
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            bos.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            bos.write(("Content-Disposition: form-data; name=\"file\"; filename=\"screenshot.jpg\"\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            bos.write(("Content-Type: " + mime + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            bos.write(fileBytes);
            bos.write(("\r\n--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            bos.write("Content-Disposition: form-data; name=\"purpose\"\r\n\r\n".getBytes(StandardCharsets.UTF_8));
            bos.write("general\r\n".getBytes(StandardCharsets.UTF_8));
            bos.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

            byte[] data = bos.toByteArray();
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode(data.length);
            OutputStream os = conn.getOutputStream();
            os.write(data);
            os.flush();
            os.close();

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

        private byte[] compressImage(byte[] src, int maxSide, int quality) {
            try {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(src, 0, src.length, opts);
                int w = opts.outWidth;
                int h = opts.outHeight;
                if (w <= 0 || h <= 0) return null;
                int sample = 1;
                int maxWH = Math.max(w, h);
                while (maxWH / sample > maxSide * 2) sample *= 2;
                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = sample;
                Bitmap bmp = BitmapFactory.decodeByteArray(src, 0, src.length, o2);
                if (bmp == null) return null;
                int bw = bmp.getWidth();
                int bh = bmp.getHeight();
                float scale = Math.min(1f, (float) maxSide / Math.max(bw, bh));
                if (scale < 1f) {
                    Bitmap sc = Bitmap.createScaledBitmap(bmp,
                            Math.round(bw * scale), Math.round(bh * scale), true);
                    if (sc != bmp) bmp.recycle();
                    bmp = sc;
                }
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.JPEG, quality, bos);
                bmp.recycle();
                return bos.toByteArray();
            } catch (Exception e) {
                return null;
            }
        }

        // Приём скриншота из JS. Сжимает картинку и грузит её в хранилище
        // GigaChat (purpose="general"). Возвращает JSON с id файла — JS кладёт
        // его в image_url.url, а transformBody потом превращает в attachments.
        @JavascriptInterface
        public String uploadFile(String url, String auth, String dataUrl) {
            try {
                String b64 = dataUrl == null ? "" : dataUrl;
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

                byte[] raw;
                try {
                    raw = Base64.decode(b64, Base64.DEFAULT);
                } catch (Exception e) {
                    return "{\"error\":" + JSONObject.quote("Скриншот не декодируется (base64)") + "}";
                }

                byte[] compressed = compressImage(raw, 1280, 70);
                byte[] toUpload = raw;
                String storedB64 = b64;
                if (compressed != null && compressed.length < raw.length) {
                    toUpload = compressed;
                    storedB64 = Base64.encodeToString(compressed, Base64.NO_WRAP);
                }
                writeDiagFile(BUILD_TAG + "\nСКРИНШОТ ПРИНЯТ: " + b64.length()
                        + " симв. base64 -> СЖАТО: " + storedB64.length()
                        + " симв. base64 (тип " + mime + ")\n");

                String token = auth == null ? "" : auth.trim();
                if (!token.isEmpty() && !token.startsWith("Bearer ")) {
                    token = "Bearer " + token;
                }

                if (token.isEmpty()) {
                    return registerLocal(mime, storedB64, "нет токена");
                }

                String up1 = "https://api.giga.chat/v1/files";
                String up2 = "https://gigachat.devices.sberbank.ru/api/v1/files";
                String[] urls = new String[]{up1, up2};
                StringBuilder upLog = new StringBuilder();
                for (int i = 0; i < urls.length; i++) {
                    try {
                        Resp r = uploadOnce(urls[i], token, toUpload, mime);
                        upLog.append("АПЛОД ").append(i + 1).append(": ").append(urls[i])
                                .append(" -> код ").append(r.code)
                                .append(" | ").append(shorten(r.text, 300)).append("\n");
                        if (r.code < 300) {
                            String fileId = "";
                            try {
                                JSONObject fo = new JSONObject(r.text);
                                fileId = fo.optString("id", "");
                            } catch (Exception ignored) {}
                            if (fileId.isEmpty()) {
                                upLog.append("  в ответе нет id, пробуем дальше\n");
                                continue;
                            }
                            pendingImages.put(fileId, new String[]{mime, storedB64, "1", fileId});
                            writeDiagFile(BUILD_TAG + "\nФАЙЛ ЗАГРУЖЕН: " + urls[i]
                                    + "\nfileId: " + fileId + "\n" + upLog);
                            return r.text;
                        }
                    } catch (Exception e) {
                        upLog.append("АПЛОД ").append(i + 1).append(": ").append(urls[i])
                                .append(" -> исключение ").append(e.getMessage()).append("\n");
                    }
                }
                return registerLocal(mime, storedB64,
                        "аплоад не удался:\n" + upLog);
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "upload error" : e.getMessage();
                writeDiagFile(BUILD_TAG + "\nСКРИНШОТ — ИСКЛЮЧЕНИЕ: " + msg + "\n");
                return "{\"error\":" + JSONObject.quote(msg + " [" + BUILD_TAG + "]") + "}";
            }
        }

        // Fallback: картинка остаётся локально и уйдёт data-URI (старый путь).
        private String registerLocal(String mime, String b64, String reason) {
            String id = "dbimg_" + (++imgCounter);
            pendingImages.put(id, new String[]{mime, b64, "0", id});
            writeDiagFile(BUILD_TAG + "\nАПЛОД НЕ УДАЛСЯ (" + reason
                    + ") — fallback на data-URI: " + id
                    + " (" + b64.length() + " симв. base64)\n");
            try {
                JSONObject out = new JSONObject();
                out.put("id", id);
                out.put("object", "file");
                out.put("filename", "screenshot.jpg");
                out.put("size", b64.length() * 3 / 4);
                out.put("created_at", System.currentTimeMillis() / 1000);
                return out.toString();
            } catch (Exception e) {
                return "{\"id\":\"" + id + "\",\"object\":\"file\"}";
            }
        }

        // Превращает сообщения с картинкой в формат документации GigaChat:
        // content становится строкой-текстом, картинка уходит в attachments.
        // Если файл в хранилище не попал — fallback на data-URI внутри content.
        private String transformBody(String s) {
            try {
                Object o = new JSONTokener(s).nextValue();
                if (!(o instanceof JSONObject)) return s;
                JSONObject root = (JSONObject) o;
                Object msgsObj = root.opt("messages");
                if (!(msgsObj instanceof JSONArray)) return s;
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
                    String imgId = null;
                    for (int j = 0; j < parts.length(); j++) {
                        Object p = parts.opt(j);
                        if (!(p instanceof JSONObject)) continue;
                        JSONObject pj = (JSONObject) p;
                        if ("text".equalsIgnoreCase(pj.optString("type"))) {
                            if (sbText.length() > 0) sbText.append("\n");
                            sbText.append(pj.optString("text", ""));
                        } else if ("image_url".equalsIgnoreCase(pj.optString("type"))) {
                            Object iu = pj.opt("image_url");
                            if (iu instanceof JSONObject) {
                                String u = ((JSONObject) iu).optString("url", "");
                                if (u.startsWith("dbimg_")) imgId = u;
                            }
                        }
                    }
                    if (imgId == null) continue;
                    String[] rec = pendingImages.get(imgId);
                    if (rec != null && "1".equals(rec[2])) {
                        m.put("content", sbText.toString());
                        JSONArray att = new JSONArray();
                        att.put(rec[3]);
                        m.put("attachments", att);
                        writeDiagFile(BUILD_TAG + "\nКАРТИНКА ПОЙДЁТ ЧЕРЕЗ attachments: "
                                + imgId + " -> " + rec[3] + "\n");
                    } else if (rec != null) {
                        JSONArray newParts = new JSONArray();
                        for (int j = 0; j < parts.length(); j++) {
                            Object p = parts.opt(j);
                            if (p instanceof JSONObject
                                    && "image_url".equalsIgnoreCase(((JSONObject) p).optString("type"))) {
                                JSONObject np = new JSONObject();
                                np.put("type", "image_url");
                                JSONObject iu = new JSONObject();
                                iu.put("url", "data:" + rec[0] + ";base64," + rec[1]);
                                np.put("image_url", iu);
                                newParts.put(np);
                            } else {
                                newParts.put(p);
                            }
                        }
                        m.put("content", newParts);
                        writeDiagFile(BUILD_TAG + "\nFALLBACK: data-URI для " + imgId + "\n");
                    } else {
                        m.put("content", sbText.toString());
                        writeDiagFile(BUILD_TAG + "\nВНИМАНИЕ: id " + imgId
                                + " не найден в реестре — картинка потеряна\n");
                    }
                    changed = true;
                }
                return changed ? root.toString() : s;
            } catch (Exception e) {
                return s;
            }
        }

        @JavascriptInterface
        public String httpRequest(String url, String method, String headersJson, String body) {
            try {
                boolean willSendBody = body != null && !body.isEmpty()
                        && !"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method);
                boolean isGigaApi = url != null
                        && (url.contains("api.giga.chat") || url.contains("gigachat.devices.sberbank.ru"));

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

                String baseBody = body;
                if (willSendBody && isGigaApi) {
                    String norm = normalizeJson(baseBody);
                    if (norm != null) baseBody = norm;
                    baseBody = transformBody(baseBody);
                    String valid = normalizeJson(baseBody) != null ? "JSON валиден" : "JSON НЕВАЛИДЕН";
                    writeDiagFile(BUILD_TAG + "\nФИНАЛЬНОЕ ТЕЛО: длина=" + baseBody.length()
                            + " символов, " + valid
                            + "\nНачало: " + shorten(baseBody, 120)
                            + "\nКонец: " + shortenEnd(baseBody, 120) + "\n");
                }

                String canon = url;
                if (canon != null && canon.contains("api.giga.chat")) {
                    canon = canon.replace("api.giga.chat/v1", "gigachat.devices.sberbank.ru/api/v1");
                    canon = canon.replace("api.giga.chat", "gigachat.devices.sberbank.ru");
                }

                List<String[]> attempts = new ArrayList<String[]>();
                if (willSendBody && isGigaApi) {
                    String ct = "application/json; charset=UTF-8";
                    attempts.add(new String[]{url, baseBody, ct, "шлюз, как есть"});
                    attempts.add(new String[]{url, asciiEscape(baseBody), ct, "шлюз, ASCII"});
                    if (!canon.equals(url)) {
                        attempts.add(new String[]{canon, baseBody, ct, "канон, как есть"});
                        attempts.add(new String[]{canon, asciiEscape(baseBody), ct, "канон, ASCII"});
                    }
                } else {
                    String ct = willSendBody
                            ? (hasPageCT && !pageCT.isEmpty() ? pageCT : null)
                            : null;
                    attempts.add(new String[]{url, body, ct, "как есть"});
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

        private String shortenEnd(String s, int max) {
            if (s == null) return "";
            return s.length() <= max ? s : "...(начало обрезано)" + s.substring(s.length() - max);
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
