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

    private static final String BUILD_TAG = "сборка 31.12.5";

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

        // id -> {mime, base64, fileId}. Если fileId пуст — картинка уйдёт data-URI.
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

        // Сжатие скриншота: до 1280 px по длинной стороне, JPEG качество 70.
        private String compressBase64(String b64) {
            try {
                byte[] raw = Base64.decode(b64, Base64.DEFAULT);
                Bitmap bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length);
                if (bmp == null) return b64;
                int maxSide = 1280;
                int w = bmp.getWidth();
                int h = bmp.getHeight();
                int longest = Math.max(w, h);
                if (longest > maxSide) {
                    float scale = maxSide / (float) longest;
                    bmp = Bitmap.createScaledBitmap(bmp,
                            Math.max(1, (int) (w * scale)),
                            Math.max(1, (int) (h * scale)), true);
                }
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.JPEG, 70, bos);
                String out = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
                writeDiagFile(BUILD_TAG + "\nСЖАТО: было " + b64.length()
                        + " симв. base64, стало " + out.length() + "\n");
                return out;
            } catch (Throwable t) {
                writeDiagFile(BUILD_TAG + "\nСЖАТИЕ НЕ УДАЛОСЬ: " + t.getMessage() + "\n");
                return b64;
            }
        }

        // Multipart-загрузка файла в хранилище GigaChat (purpose=general).
        private Resp doUploadFile(String url, String auth, byte[] fileBytes, String filename) throws Exception {
            String boundary = "----dbBoundary" + System.currentTimeMillis();
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();

            if (conn instanceof javax.net.ssl.HttpsURLConnection) {
                trustAll((javax.net.ssl.HttpsURLConnection) conn);
            }

            conn.setConnectTimeout(20000);
            conn.setReadTimeout(60000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("User-Agent", "DenOneBetAI/1.0 (Android)");
            if (auth != null && !auth.isEmpty()) {
                conn.setRequestProperty("Authorization", auth);
            }
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            bos.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            bos.write("Content-Disposition: form-data; name=\"purpose\"\r\n\r\n".getBytes(StandardCharsets.UTF_8));
            bos.write("general\r\n".getBytes(StandardCharsets.UTF_8));
            bos.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            bos.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            bos.write("Content-Type: image/jpeg\r\n\r\n".getBytes(StandardCharsets.UTF_8));
            bos.write(fileBytes);
            bos.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

            byte[] payload = bos.toByteArray();
            conn.setFixedLengthStreamingMode(payload.length);
            OutputStream os = conn.getOutputStream();
            os.write(payload);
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

        // Подмена dbimg_N в теле запроса: либо attachments (id файла),
        // либо data-URI (резервный путь, если аплоад не удался).
        private String transformBody(String body) {
            if (body == null || !body.contains("dbimg_")) return body;
            try {
                Object o = new JSONTokener(body).nextValue();
                if (!(o instanceof JSONObject)) return null;
                JSONObject root = (JSONObject) o;
                JSONArray msgs = root.optJSONArray("messages");
                if (msgs == null) return null;
                for (int i = 0; i < msgs.length(); i++) {
                    JSONObject m = msgs.optJSONObject(i);
                    if (m == null) continue;
                    Object c = m.opt("content");
                    StringBuilder text = new StringBuilder();
                    String imgId = null;
                    boolean wasArray = false;
                    if (c instanceof JSONArray) {
                        wasArray = true;
                        JSONArray parts = (JSONArray) c;
                        for (int j = 0; j < parts.length(); j++) {
                            JSONObject p = parts.optJSONObject(j);
                            if (p == null) continue;
                            String type = p.optString("type", "");
                            if ("text".equals(type)) {
                                if (text.length() > 0) text.append("\n");
                                text.append(p.optString("text", ""));
                            } else if ("image_url".equals(type)) {
                                JSONObject iu = p.optJSONObject("image_url");
                                if (iu != null) imgId = iu.optString("url", null);
                            }
                        }
                    } else if (c instanceof String) {
                        text.append((String) c);
                    }
                    if (imgId == null) {
                        if (wasArray) m.put("content", text.toString());
                        continue;
                    }
                    m.put("content", text.toString());
                    String[] info = pendingImages.get(imgId);
                    if (info != null && info.length >= 3 && info[2] != null && !info[2].isEmpty()) {
                        JSONArray att = m.has("attachments") ? m.optJSONArray("attachments") : new JSONArray();
                        att.put(info[2]);
                        m.put("attachments", att);
                        writeDiagFile(BUILD_TAG + "\nКАРТИНКА ЧЕРЕЗ attachments: "
                                + imgId + " -> " + info[2] + "\n");
                    } else if (info != null) {
                        JSONArray newContent = new JSONArray();
                        newContent.put(new JSONObject().put("type", "text").put("text", text.toString()));
                        newContent.put(new JSONObject().put("type", "image_url")
                                .put("image_url", new JSONObject()
                                        .put("url", "data:" + info[0] + ";base64," + info[1])));
                        m.put("content", newContent);
                        writeDiagFile(BUILD_TAG + "\nКАРТИНКА ЧЕРЕЗ data-URI (резервный путь): " + imgId + "\n");
                    }
                }
                return root.toString();
            } catch (Exception e) {
                return null;
            }
        }

        private String setModel(String body, String model) {
            try {
                Object o = new JSONTokener(body).nextValue();
                if (o instanceof JSONObject) {
                    JSONObject root = (JSONObject) o;
                    root.put("model", model);
                    return root.toString();
                }
            } catch (Exception ignored) {}
            return body;
        }

        private boolean isValidJson(String s) {
            try {
                new JSONTokener(s).nextValue();
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public String httpRequest(String url, String method, String headersJson, String body) {
            try {
                boolean willSendBody = body != null && !body.isEmpty()
                        && !"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method);
                boolean isGigaApi = url != null
                        && (url.contains("api.giga.chat") || url.contains("gigachat.devices.sberbank.ru"));
                boolean isChatCompletions = url != null && url.contains("/v1/chat/completions");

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

                String canon = url;
                if (canon != null && canon.contains("api.giga.chat")) {
                    canon = canon.replace("api.giga.chat/v1", "gigachat.devices.sberbank.ru/api/v1");
                    canon = canon.replace("api.giga.chat", "gigachat.devices.sberbank.ru");
                }

                List<String[]> attempts = new ArrayList<String[]>();
                if (willSendBody && isGigaApi && isChatCompletions) {
                    String norm = normalizeJson(body);
                    if (norm != null) body = norm;
                    String transformed = transformBody(body);
                    if (transformed != null) body = transformed;

                    boolean hasAtt = body.contains("\"attachments\"");
                    StringBuilder head = new StringBuilder();
                    head.append(BUILD_TAG).append("\nФИНАЛЬНОЕ ТЕЛО: длина=").append(body.length())
                            .append(isValidJson(body) ? ", JSON валиден" : ", JSON НЕВАЛИДЕН").append("\n");
                    head.append("Начало: ").append(shorten(body, 400)).append("\n");
                    head.append("Конец: ").append(body.length() > 400
                            ? "...(начало обрезано)" + body.substring(body.length() - 400)
                            : body).append("\n");
                    writeDiagFile(head.toString());

                    String ct = "application/json";
                    if (hasAtt) {
                        String[] visionModels = {"GigaChat-2-Max", "GigaChat-3-Ultra", "GigaChat-2-Pro"};
                        for (String vm : visionModels) {
                            String vmBody = setModel(body, vm);
                            attempts.add(new String[]{url, vmBody, ct, "шлюз, модель " + vm});
                            attempts.add(new String[]{canon, vmBody, ct, "канон, модель " + vm});
                        }
                    } else {
                        attempts.add(new String[]{url, body, ct, "шлюз"});
                        attempts.add(new String[]{canon, body, ct, "канон"});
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

        // Приём скриншота из JS: сжатие + реальная загрузка в /v1/files
        // (purpose=general). Возвращает объект в формате ответа /v1/files
        // с локальным id dbimg_N; соответствие id -> fileId хранится локально.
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

                b64 = compressBase64(b64);
                String id = "dbimg_" + (++imgCounter);

                String[] uploadUrls = {
                        "https://api.giga.chat/v1/files",
                        "https://gigachat.devices.sberbank.ru/api/v1/files"
                };
                byte[] fileBytes = Base64.decode(b64, Base64.DEFAULT);
                StringBuilder upLog = new StringBuilder();
                for (String u : uploadUrls) {
                    try {
                        Resp r = doUploadFile(u, auth, fileBytes, "screenshot.jpg");
                        upLog.append("АПЛОД: ").append(u).append(" -> код ").append(r.code)
                                .append(" | ").append(shorten(r.text, 300)).append("\n");
                        if (r.code < 300) {
                            String fileId = "";
                            try {
                                fileId = new JSONObject(r.text).optString("id");
                            } catch (Exception ignored) {}
                            if (fileId != null && !fileId.isEmpty()) {
                                pendingImages.put(id, new String[]{mime, b64, fileId});
                                writeDiagFile(BUILD_TAG + "\n" + upLog + "ФАЙЛ ЗАГРУЖЕН: " + fileId + "\n");
                                JSONObject out = new JSONObject();
                                out.put("id", id);
                                out.put("object", "file");
                                out.put("filename", "screenshot.jpg");
                                out.put("size", fileBytes.length);
                                out.put("created_at", System.currentTimeMillis() / 1000);
                                return out.toString();
                            }
                        }
                    } catch (Exception e) {
                        upLog.append("АПЛОД исключение на ").append(u).append(": ")
                                .append(e.getMessage()).append("\n");
                    }
                }

                pendingImages.put(id, new String[]{mime, b64, ""});
                writeDiagFile(BUILD_TAG + "\n" + upLog + "АПЛОД НЕ УДАЛСЯ, картинка уйдёт data-URI\n");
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
