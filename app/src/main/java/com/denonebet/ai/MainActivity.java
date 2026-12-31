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

    private static final String BUILD_TAG = "сборка 31.12.6";

    private static boolean isServerHiccup(int code) {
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

    // Рендер markdown в ответе модели: заголовки, жирный, списки, таблицы.
    private static final String MD_RENDER =
        "(function(){if(window.__dbMd){return;}window.__dbMd=true;"
      + "function esc(s){return s.replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');}"
      + "function inl(s){return s"
      + ".replace(/\\*\\*([^*]+)\\*\\*/g,'<b>$1</b>')"
      + ".replace(/(^|[^*])\\*([^*\\s][^*]*)\\*/g,'$1<i>$2</i>')"
      + ".replace(/`([^`]+)`/g,'<code>$1</code>');}"
      + "function isSep(l){return /^\\s*\\|?[\\s:|-]+\\|?\\s*$/.test(l)&&l.indexOf('|')>=0;}"
      + "function md(src){"
      + "var lines=esc(src).split(/\\r?\\n/);var out=[];var i=0;"
      + "while(i<lines.length){var L=lines[i];"
      + "var m=L.match(/^(#{1,6})\\s+(.*)$/);"
      + "if(m){var lv=Math.min(m[1].length+1,6);out.push('<h'+lv+'>'+inl(m[2])+'</h'+lv+'>');i++;continue;}"
      + "if(/^\\s*\\|/.test(L)&&i+1<lines.length&&isSep(lines[i+1])){"
      + "var tbl=[];while(i<lines.length&&/^\\s*\\|/.test(lines[i])){tbl.push(lines[i]);i++;}"
      + "out.push('<table border=\"1\" cellpadding=\"4\" style=\"border-collapse:collapse\">');"
      + "for(var t=0;t<tbl.length;t++){"
      + "if(isSep(tbl[t]))continue;"
      + "var cells=tbl[t].replace(/^\\s*\\|/,'').replace(/\\|\\s*$/,'').split('|');"
      + "out.push('<tr>');for(var c=0;c<cells.length;c++){out.push('<td>'+inl(cells[c].trim())+'</td>');}out.push('</tr>');}"
      + "out.push('</table>');continue;}"
      + "var li=L.match(/^\\s*(?:[-*]|\\d+[.)])\\s+(.*)$/);"
      + "if(li){"
      + "var ordered=/^\\s*\\d+[.)]/.test(L);"
      + "var tag=ordered?'ol':'ul';"
      + "var items=[];"
      + "while(i<lines.length){var M=lines[i].match(/^\\s*(?:[-*]|\\d+[.)])\\s+(.*)$/);if(!M)break;items.push('<li>'+inl(M[1])+'</li>');i++;}"
      + "out.push('<'+tag+'>'+items.join('')+'</'+tag+'>');continue;}"
      + "if(L.trim()===''){out.push('<br>');i++;continue;}"
      + "var buf=[inl(L)];i++;"
      + "while(i<lines.length&&lines[i].trim()!==''"
      + "&&!/^\\s*(?:[-*]|\\d+[.)])\\s+/.test(lines[i])"
      + "&&!/^(#{1,6})\\s+/.test(lines[i])"
      + "&&!/^\\s*\\|/.test(lines[i])){buf.push(inl(lines[i]));i++;}"
      + "out.push('<p>'+buf.join('<br>')+'</p>');"
      + "}"
      + "return out.join('');}"
      + "function render(){"
      + "try{"
      + "if(!document.body)return;"
      + "var els=document.querySelectorAll('p,div,span,h1,h2,h3,h4,h5,h6,li,td,th');"
      + "for(var k=0;k<els.length;k++){"
      + "var e=els[k];"
      + "if(e.children.length>0)continue;"
      + "if(e.tagName==='INPUT'||e.tagName==='TEXTAREA'||e.tagName==='SCRIPT'||e.tagName==='STYLE')continue;"
      + "if(e.isContentEditable)continue;"
      + "var t=e.textContent||'';"
      + "if(t.length<40)continue;"
      + "if(t.indexOf('**')<0&&t.indexOf('##')<0)continue;"
      + "e.innerHTML=md(t);"
      + "}"
      + "}catch(err){}}"
      + "var timer=null;"
      + "function queue(){if(timer)return;timer=setTimeout(function(){timer=null;render();},400);}"
      + "function init(){"
      + "try{var mo=new MutationObserver(queue);"
      + "mo.observe(document.body,{childList:true,subtree:true,characterData:true});}catch(e){}"
      + "setTimeout(render,800);}"
      + "if(document.readyState==='loading'){document.addEventListener('DOMContentLoaded',init);}else{init();}"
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
                view.evaluateJavascript(STATE_RESTORE, null);
                view.evaluateJavascript(STATE_HOOKS, null);
                view.evaluateJavascript(MD_RENDER, null);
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

            String inject = "<script>" + FETCH_SHIM + STATE_RESTORE + MD_RENDER + "</script>";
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

    // Единый «доверенный» SSL-контекст для всех запросов к Сберу.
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

        // id -> {mime, base64, fileId}. fileId пуст, если аплоад не удался.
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

        // Fallback: подмена id на data-URI (если аплоад не удался).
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

        // Сжатие: до 1280 px по длинной стороне, JPEG 70.
        private byte[] compressImage(String b64) {
            try {
                byte[] raw = Base64.decode(b64, Base64.DEFAULT);
                BitmapFactory.Options opts = new BitmapFactory.Options();
                Bitmap src = BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
                if (src == null) return raw;
                int maxSide = Math.max(src.getWidth(), src.getHeight());
                if (maxSide > 1280) {
                    float scale = 1280f / maxSide;
                    Bitmap scaled = Bitmap.createScaledBitmap(src,
                            Math.max(1, (int) (src.getWidth() * scale)),
                            Math.max(1, (int) (src.getHeight() * scale)), true);
                    if (scaled != src) src.recycle();
                    src = scaled;
                }
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                src.compress(Bitmap.CompressFormat.JPEG, 70, bos);
                src.recycle();
                return bos.toByteArray();
            } catch (Exception e) {
                try {
                    return Base64.decode(b64, Base64.DEFAULT);
                } catch (Exception e2) {
                    return null;
                }
            }
        }

        private void writeUtf(OutputStream os, String s) throws Exception {
            os.write(s.getBytes(StandardCharsets.UTF_8));
        }

        // Настоящий multipart-аплоад в /v1/files (purpose=general).
        private Resp uploadMultipart(String url, String auth, byte[] bytes, String mime) throws Exception {
            String boundary = "----dbBoundary" + Long.toHexString(System.currentTimeMillis());
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();

            if (conn instanceof javax.net.ssl.HttpsURLConnection) {
                trustAll((javax.net.ssl.HttpsURLConnection) conn);
            }

            conn.setConnectTimeout(20000);
            conn.setReadTimeout(120000);
            conn.setRequestMethod("POST");
            conn.setRequestProperty("User-Agent", "DenOneBetAI/1.0 (Android)");
            if (auth != null && !auth.isEmpty()) {
                conn.setRequestProperty("Authorization", auth);
            }
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            conn.setDoOutput(true);
            conn.setChunkedStreamingMode(8192);

            OutputStream os = conn.getOutputStream();
            writeUtf(os, "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"purpose\"\r\n\r\n"
                    + "general\r\n");
            writeUtf(os, "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"file\"; filename=\"screenshot.jpg\"\r\n"
                    + "Content-Type: " + mime + "\r\n\r\n");
            os.write(bytes);
            writeUtf(os, "\r\n--" + boundary + "--\r\n");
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

        // Приём скриншота: сжать, запомнить, загрузить в /v1/files.
        // При неудаче — вернуть локальный id (fallback data-URI).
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

                int before = b64.length();
                byte[] bytes = compressImage(b64);
                if (bytes == null) {
                    return "{\"error\":" + JSONObject.quote("Не удалось прочитать скриншот") + "}";
                }
                String compB64 = Base64.encodeToString(bytes, Base64.NO_WRAP);

                String id = "dbimg_" + (++imgCounter);
                pendingImages.put(id, new String[]{mime, compB64, ""});

                writeDiagFile(BUILD_TAG + "\nСКРИНШОТ ПРИНЯТ: " + before
                        + " симв. base64 -> СЖАТО: " + compB64.length()
                        + " симв. (тип " + mime + ")\n");

                String[] targets = (url != null && url.contains("gigachat"))
                        ? new String[]{url}
                        : new String[]{"https://api.giga.chat/v1/files",
                                       "https://gigachat.devices.sberbank.ru/api/v1/files"};

                StringBuilder upLog = new StringBuilder();
                for (String t : targets) {
                    try {
                        Resp r = uploadMultipart(t, auth, bytes, mime);
                        upLog.append("АПЛОД: ").append(t).append(" -> код ").append(r.code)
                                .append(" | ответ: ").append(shorten(r.text, 400)).append("\n");
                        if (r.code >= 200 && r.code < 300) {
                            JSONObject resp = new JSONObject(r.text);
                            String fileId = resp.optString("id", "");
                            if (!fileId.isEmpty()) {
                                pendingImages.put(id, new String[]{mime, compB64, fileId});
                                writeDiagFile(BUILD_TAG + "\n" + upLog
                                        + "ФАЙЛ ЗАГРУЖЕН: " + fileId + "\n");
                                return r.text;
                            }
                        }
                    } catch (Exception e) {
                        upLog.append("АПЛОД ").append(t).append(" -> исключение ")
                                .append(e.getMessage()).append("\n");
                    }
                }

                writeDiagFile(BUILD_TAG + "\nАПЛОД НЕ УДАЛСЯ, картинка пойдёт data-URI\n" + upLog);
                JSONObject out = new JSONObject();
                out.put("id", id);
                out.put("object", "file");
                out.put("filename", "screenshot.jpg");
                out.put("size", compB64.length() * 3 / 4);
                out.put("created_at", System.currentTimeMillis() / 1000);
                return out.toString();
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "upload error" : e.getMessage();
                writeDiagFile(BUILD_TAG + "\nСКРИНШОТ — ИСКЛЮЧЕНИЕ: " + msg + "\n");
                return "{\"error\":" + JSONObject.quote(msg + " [" + BUILD_TAG + "]") + "}";
            }
        }

        // Сборка правильного тела: content -> строка, image_url -> attachments.
        private String transformBody(String body, StringBuilder attLog) {
            try {
                Object parsed = new JSONTokener(body).nextValue();
                if (!(parsed instanceof JSONObject)) return null;
                JSONObject root = (JSONObject) parsed;
                Object msgsObj = root.opt("messages");
                if (!(msgsObj instanceof JSONArray)) return null;
                JSONArray msgs = (JSONArray) msgsObj;
                boolean changed = false;
                boolean hasAnyAtt = false;

                for (int i = 0; i < msgs.length(); i++) {
                    Object mObj = msgs.opt(i);
                    if (!(mObj instanceof JSONObject)) continue;
                    JSONObject m = (JSONObject) mObj;
                    Object cObj = m.opt("content");
                    if (!(cObj instanceof JSONArray)) continue;
                    JSONArray parts = (JSONArray) cObj;

                    StringBuilder text = new StringBuilder();
                    List<String> ids = new ArrayList<String>();
                    boolean hasImage = false;

                    for (int j = 0; j < parts.length(); j++) {
                        Object p = parts.opt(j);
                        if (!(p instanceof JSONObject)) continue;
                        JSONObject pj = (JSONObject) p;
                        String type = pj.optString("type", "");
                        if ("text".equalsIgnoreCase(type)) {
                            if (text.length() > 0) text.append("\n");
                            text.append(pj.optString("text", ""));
                        } else if ("image_url".equalsIgnoreCase(type)) {
                            hasImage = true;
                            JSONObject iu = pj.optJSONObject("image_url");
                            String u = iu == null ? "" : iu.optString("url", "");
                            if (pendingImages.containsKey(u)) {
                                String fileId = pendingImages.get(u)[2];
                                if (fileId != null && !fileId.isEmpty()) {
                                    ids.add(fileId);
                                    attLog.append("КАРТИНКА ЧЕРЕЗ attachments: ")
                                            .append(u).append(" -> ").append(fileId).append("\n");
                                } else {
                                    attLog.append("КАРТИНКА: файла нет для ")
                                            .append(u).append(", fallback data-URI\n");
                                }
                            } else {
                                attLog.append("КАРТИНКА: id не найден локально: ")
                                        .append(u).append("\n");
                            }
                        }
                    }

                    if (text.length() == 0 && !hasImage) continue;
                    m.put("content", text.toString());
                    if (!ids.isEmpty()) {
                        JSONArray arr = new JSONArray();
                        for (String fid : ids) arr.put(fid);
                        m.put("attachments", arr);
                        hasAnyAtt = true;
                    }
                    changed = true;
                }

                if (!changed) return null;
                if (hasAnyAtt) {
                    root.put("max_tokens", 6000);
                }
                if (attLog.length() == 0) {
                    attLog.append("КАРТИНКА: изображений в теле не найдено\n");
                }
                return root.toString();
            } catch (Exception e) {
                attLog.append("transformBody: исключение ").append(e.getMessage()).append("\n");
                return null;
            }
        }

        private String setModel(String body, String model) {
            try {
                Object o = new JSONTokener(body).nextValue();
                if (!(o instanceof JSONObject)) return body;
                JSONObject root = (JSONObject) o;
                root.put("model", model);
                return root.toString();
            } catch (Exception e) {
                return body;
            }
        }

        private boolean isJsonOk(String s) {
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
                }

                String canon = url;
                if (canon != null && canon.contains("api.giga.chat")) {
                    canon = canon.replace("api.giga.chat/v1", "gigachat.devices.sberbank.ru/api/v1");
                    canon = canon.replace("api.giga.chat", "gigachat.devices.sberbank.ru");
                }

                String transformed = null;
                String fallbackBody = null;
                if (willSendBody && isGigaApi) {
                    StringBuilder attLog = new StringBuilder();
                    transformed = transformBody(baseBody, attLog);
                    if (transformed == null) transformed = baseBody;
                    if (attLog.length() > 0) {
                        writeDiagFile(BUILD_TAG + "\n" + attLog.toString());
                    }
                    if (transformed.contains("\"attachments\"")) {
                        fallbackBody = substituteImages(baseBody);
                    }
                    String valid = isJsonOk(transformed) ? "JSON валиден" : "JSON НЕВАЛИДЕН";
                    writeDiagFile(BUILD_TAG + "\nФИНАЛЬНОЕ ТЕЛО: длина=" + transformed.length()
                            + " символов, " + valid
                            + "\nНачало: " + shorten(transformed, 300)
                            + "\nКонец: ...(начало обрезано)" + shortenEnd(transformed, 200) + "\n");
                }

                List<String[]> attempts = new ArrayList<String[]>();
                if (willSendBody && isGigaApi) {
                    String ct = "application/json";
                    if (transformed != null && transformed.contains("\"attachments\"")) {
                        String[] models = {"GigaChat-2-Max", "GigaChat-3-Ultra", "GigaChat-2-Pro"};
                        for (String model : models) {
                            String mb = setModel(transformed, model);
                            attempts.add(new String[]{url, mb, ct, "шлюз, модель " + model});
                            attempts.add(new String[]{canon, mb, ct, "канон, модель " + model});
                        }
                        if (fallbackBody != null) {
                            attempts.add(new String[]{url, fallbackBody, ct, "шлюз, data-URI"});
                            attempts.add(new String[]{canon, fallbackBody, ct, "канон, data-URI"});
                        }
                    } else {
                        attempts.add(new String[]{url, transformed, ct, "шлюз, как есть"});
                        if (!canon.equals(url)) {
                            attempts.add(new String[]{canon, transformed, ct, "канон, как есть"});
                        }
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
                                        + "\nТело (отправлено): длина=" + (v[1] == null ? 0 : v[1].length())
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
                fileText.append("Тело (исходное):\n")
                        .append(body == null ? "пусто" : shorten(body, 4000)).append("\n");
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

        private String shorten(String s, int max) {
            if (s == null) return "";
            return s.length() <= max ? s : s.substring(0, max) + "...(обрезано)";
        }

        private String shortenEnd(String s, int max) {
            if (s == null) return "";
            return s.length() <= max ? s : s.substring(s.length() - max);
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
