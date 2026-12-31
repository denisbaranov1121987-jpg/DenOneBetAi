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

    private static final String BUILD_TAG = "сборка 31.12.7";

    private static final boolean isServerHiccup(int code) {
        return code == 502 || code == 503 || code == 504;
    }
    private static final long RETRY_PAUSE_MS = 10000;
    private static final int RETRY_COUNT = 2;
    private static final int READ_TIMEOUT_MS = 120000;

    private static final String GW_CHAT = "https://api.giga.chat/v1/chat/completions";
    private static final String CANON_CHAT = "https://gigachat.devices.sberbank.ru/api/v1/chat/completions";
    private static final String GW_FILES = "https://api.giga.chat/v1/files";
    private static final String CANON_FILES = "https://gigachat.devices.sberbank.ru/api/v1/files";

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

    private static final String MD_RENDER =
        "(function(){if(window.__dbMd){return;}window.__dbMd=true;"
      + "function esc(s){return s.replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');}"
      + "function inline(s){"
      + "s=s.replace(/\\*\\*([^*]+)\\*\\*/g,'<b>$1</b>');"
      + "s=s.replace(/`([^`]+)`/g,'<code>$1</code>');"
      + "s=s.replace(/(^|[\\s(])\\*([^*\\n]+)\\*(?=[\\s).,;:!?]|$)/g,'$1<i>$2</i>');"
      + "return s;}"
      + "function render(el){"
      + "var src=el.textContent;"
      + "if(!src||src.length<20||el.getAttribute('data-dbmd')){return;}"
      + "if(!/(^|\\n)\\s*(#{1,3}\\s|\\*\\*|[-*]\\s|\\d+\\.\\s|\\|)/.test(src)){return;}"
      + "var lines=src.split('\\n');"
      + "var html=[];var listType=null;var table=null;"
      + "function flushList(){if(listType){html.push(listType==='ul'?'</ul>':'</ol>');listType=null;}}"
      + "function flushTable(){"
      + "if(table&&table.length){"
      + "html.push('<table style=\"border-collapse:collapse;margin:8px 0;width:100%\">');"
      + "for(var i=0;i<table.length;i++){"
      + "var row=table[i].replace(/^\\||\\|$/g,'').split('|');"
      + "var tr='<tr>';"
      + "for(var j=0;j<row.length;j++){"
      + "var cell=row[j].trim();"
      + "if(!cell){continue;}"
      + "if(/^[-:\\s]+$/.test(cell)){continue;}"
      + "var tag=(i===0)?'th':'td';"
      + "var st='border:1px solid #ccc;padding:4px 8px;text-align:left;'+(i===0?'font-weight:bold':'');"
      + "tr+='<'+tag+' style=\"'+st+'\">'+inline(cell)+'</'+tag+'>';"
      + "}"
      + "tr+='</tr>';html.push(tr);"
      + "}"
      + "html.push('</table>');"
      + "}"
      + "table=null;}"
      + "for(var i=0;i<lines.length;i++){"
      + "var t=lines[i].trim();"
      + "if(/^\\|/.test(t)&&/\\|$/.test(t)){"
      + "flushList();"
      + "if(!table){table=[];}"
      + "if(!/^[\\s|:-]+$/.test(t)){table.push(t);}"
      + "continue;}"
      + "if(table){flushTable();}"
      + "if(t===''){flushList();continue;}"
      + "var hm=t.match(/^(#{1,4})\\s+(.*)$/);"
      + "if(hm){flushList();var lv=hm[1].length+2;if(lv>5){lv=5;}"
      + "html.push('<h'+lv+' style=\"margin:10px 0 6px\">'+inline(hm[2])+'</h'+lv+'>');continue;}"
      + "var um=t.match(/^[-*\\u2022]\\s+(.*)$/);"
      + "if(um){if(listType!=='ul'){flushList();listType='ul';html.push('<ul>');}"
      + "html.push('<li>'+inline(um[1])+'</li>');continue;}"
      + "var om=t.match(/^(\\d+)[.)]\\s+(.*)$/);"
      + "if(om){if(listType!=='ol'){flushList();listType='ol';html.push('<ol>');}"
      + "html.push('<li>'+inline(om[2])+'</li>');continue;}"
      + "flushList();html.push('<p style=\"margin:6px 0\">'+inline(t)+'</p>');"
      + "}"
      + "flushList();flushTable();"
      + "el.setAttribute('data-dbmd','1');"
      + "el.innerHTML=html.join('');"
      + "}"
      + "function scan(){"
      + "try{"
      + "var nodes=document.querySelectorAll('div,span,p,td,section,article,li');"
      + "for(var i=0;i<nodes.length;i++){"
      + "var el=nodes[i];"
      + "if(el.getAttribute('data-dbmd')){continue;}"
      + "if(el.children.length>0){continue;}"
      + "var txt=el.textContent||'';"
      + "if(txt.length<20||txt.length>200000){continue;}"
      + "if(/(^|\\n)\\s*(#{1,3}\\s|\\*\\*|[-*]\\s|\\d+\\.\\s|\\|)/.test(txt)){render(el);}"
      + "}"
      + "}catch(e){}}"
      + "var tm=null;"
      + "var mo=new MutationObserver(function(){"
      + "if(tm){clearTimeout(tm);}"
      + "tm=setTimeout(scan,300);"
      + "});"
      + "try{mo.observe(document.body,{childList:true,subtree:true,characterData:true});}catch(e){}"
      + "setTimeout(scan,500);"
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

        // id -> {mime, base64, fileId(может быть null)}
        // fileId != null  => картинка уйдёт в чат через "attachments"
        // fileId == null  => fallback: data-URI прямо в теле запроса
        private final Map<String, String[]> pendingImages = new HashMap<String, String[]>();
        private int imgCounter = 0;

        private Resp doOnce(String url, String method, String headersJson,
                            String body, String contentType) throws Exception {
            byte[] data = (body == null || body.isEmpty())
                    ? null : body.getBytes(StandardCharsets.UTF_8);
            return doOnceBytes(url, method, headersJson, data, contentType);
        }

        private Resp doOnceBytes(String url, String method, String headersJson,
                                 byte[] data, String contentType) throws Exception {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();

            if (conn instanceof javax.net.ssl.HttpsURLConnection) {
                trustAll((javax.net.ssl.HttpsURLConnection) conn);
            }

            conn.setConnectTimeout(20000);
            conn.setReadTimeout(READ_TIMEOUT_MS);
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

        // ---- Сжатие скриншота: до 1280 px по длинной стороне, JPEG 70 ----
        private String compressImage(String b64) {
            try {
                byte[] raw = Base64.decode(b64, Base64.DEFAULT);
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
                int w = o.outWidth, h = o.outHeight;
                if (w <= 0 || h <= 0) return null;

                int sample = 1;
                int maxSide = Math.max(w, h);
                while (maxSide / (sample * 2) >= 1280) sample *= 2;

                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = sample;
                Bitmap bm = BitmapFactory.decodeByteArray(raw, 0, raw.length, o2);
                if (bm == null) return null;

                int mw = Math.max(bm.getWidth(), bm.getHeight());
                if (mw > 1280) {
                    float scale = 1280f / mw;
                    int nw = Math.round(bm.getWidth() * scale);
                    int nh = Math.round(bm.getHeight() * scale);
                    Bitmap s2 = Bitmap.createScaledBitmap(bm, nw, nh, true);
                    if (s2 != bm) bm.recycle();
                    bm = s2;
                }

                ByteArrayOutputStream j = new ByteArrayOutputStream();
                bm.compress(Bitmap.CompressFormat.JPEG, 70, j);
                bm.recycle();
                return Base64.encodeToString(j.toByteArray(), Base64.NO_WRAP);
            } catch (Exception e) {
                return null;
            }
        }

        // ---- Реальная загрузка файла в хранилище GigaChat (multipart) ----
        private String uploadToFilesAt(String primary, String b64, String mime,
                                       String auth, StringBuilder log) {
            String second = primary.contains("api.giga.chat") ? CANON_FILES : GW_FILES;
            String[] urls = (primary.equals(second)) ? new String[]{primary} : new String[]{primary, second};
            byte[] decoded;
            try {
                decoded = Base64.decode(b64, Base64.DEFAULT);
            } catch (Exception e) {
                log.append("АПЛОД: не удалось декодировать base64\n");
                return null;
            }
            String bearer = auth.startsWith("Bearer") ? auth : "Bearer " + auth;
            for (int i = 0; i < urls.length; i++) {
                String u = urls[i];
                try {
                    String boundary = "----DenOneBet" + System.currentTimeMillis();
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    StringBuilder sb = new StringBuilder();
                    sb.append("--").append(boundary).append("\r\n");
                    sb.append("Content-Disposition: form-data; name=\"file\"; filename=\"screenshot.jpg\"\r\n");
                    sb.append("Content-Type: ").append(mime).append("\r\n\r\n");
                    bos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                    bos.write(decoded);
                    sb = new StringBuilder();
                    sb.append("\r\n--").append(boundary).append("\r\n");
                    sb.append("Content-Disposition: form-data; name=\"purpose\"\r\n\r\n");
                    sb.append("general\r\n");
                    sb.append("--").append(boundary).append("--\r\n");
                    bos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                    byte[] mp = bos.toByteArray();

                    StringBuilder hj = new StringBuilder();
                    hj.append("{\"Authorization\":").append(JSONObject.quote(bearer)).append("}");

                    Resp r = doOnceBytes(u, "POST", hj.toString(), mp,
                            "multipart/form-data; boundary=" + boundary);
                    log.append("АПЛОД ").append(i + 1).append(": ").append(u)
                       .append(" -> код ").append(r.code)
                       .append(" | ответ: ").append(shorten(r.text, 300)).append("\n");
                    if (r.code < 300) {
                        try {
                            JSONObject j = new JSONObject(r.text);
                            String fid = j.optString("id", "");
                            if (!fid.isEmpty()) return fid;
                        } catch (Exception ignored) {}
                    }
                } catch (Exception e) {
                    log.append("АПЛОД ").append(i + 1).append(": ").append(u)
                       .append(" -> исключение ").append(e.getMessage()).append("\n");
                }
            }
            return null;
        }

        // ---- Преобразование тела запроса: dbimg_x -> attachments ----
        // Одним проходом: находим image_url с локальным id, достаём fileId
        // из pendingImages и сразу добавляем поле attachments. Ничего не
        // теряется между подменой и добавлением (ошибка сборки 31.12.6).
        private String transformBody(String body, StringBuilder log) {
            try {
                Object parsed = new JSONTokener(body).nextValue();
                if (!(parsed instanceof JSONObject)) return null;
                JSONObject root = (JSONObject) parsed;
                Object msgsObj = root.opt("messages");
                if (!(msgsObj instanceof JSONArray)) return null;
                JSONArray msgs = (JSONArray) msgsObj;
                boolean changed = false;
                boolean hasFileId = false;

                for (int i = 0; i < msgs.length(); i++) {
                    Object mObj = msgs.opt(i);
                    if (!(mObj instanceof JSONObject)) continue;
                    JSONObject m = (JSONObject) mObj;
                    Object cObj = m.opt("content");
                    if (!(cObj instanceof JSONArray)) {
                        // content строкой: внутри может лежать dbimg_x или uuid
                        String cs = m.optString("content", "");
                        if (cs.contains("dbimg_")) {
                            String text = cs;
                            String fileId = null;
                            boolean touched = false;
                            for (Map.Entry<String, String[]> e : pendingImages.entrySet()) {
                                String id = e.getKey();
                                String fid = e.getValue().length > 2 ? e.getValue()[2] : null;
                                if (text.contains(id)) {
                                    touched = true;
                                    if (fid != null) {
                                        fileId = fid;
                                        text = text.replace(id, "");
                                        log.append("КАРТИНКА ЧЕРЕЗ attachments: ").append(id)
                                           .append(" -> ").append(fid).append("\n");
                                    } else {
                                        String mime = e.getValue()[0];
                                        String b64 = e.getValue()[1];
                                        text = text.replace(id, "data:" + mime + ";base64," + b64);
                                        log.append("КАРТИНКА: локальный fallback data-URI (аплод не удался)\n");
                                    }
                                }
                            }
                            if (fileId != null) {
                                m.put("content", text.trim());
                                JSONArray at = new JSONArray();
                                at.put(fileId);
                                m.put("attachments", at);
                                hasFileId = true;
                            } else if (touched) {
                                m.put("content", text);
                            }
                            changed = true;
                        }
                        continue;
                    }
                    JSONArray parts = (JSONArray) cObj;
                    StringBuilder text = new StringBuilder();
                    JSONArray newParts = new JSONArray();
                    String fileId = null;
                    boolean fallbackImage = false;

                    for (int j = 0; j < parts.length(); j++) {
                        Object po = parts.opt(j);
                        if (!(po instanceof JSONObject)) { newParts.put(po); continue; }
                        JSONObject p = (JSONObject) po;
                        if ("text".equalsIgnoreCase(p.optString("type"))) {
                            if (text.length() > 0) text.append("\n");
                            text.append(p.optString("text", ""));
                        } else if (p.has("image_url")) {
                            JSONObject iu = p.optJSONObject("image_url");
                            String u = iu == null ? "" : iu.optString("url", "");
                            if (u.startsWith("dbimg_")) {
                                String[] meta = pendingImages.get(u);
                                if (meta != null && meta.length > 2 && meta[2] != null) {
                                    fileId = meta[2];
                                    log.append("КАРТИНКА ЧЕРЕЗ attachments: ").append(u)
                                       .append(" -> ").append(meta[2]).append("\n");
                                } else {
                                    String mime = meta == null ? "image/jpeg" : meta[0];
                                    String b64 = meta == null ? "" : meta[1];
                                    JSONObject iu2 = new JSONObject();
                                    iu2.put("url", "data:" + mime + ";base64," + b64);
                                    JSONObject p2 = new JSONObject();
                                    p2.put("type", "image_url");
                                    p2.put("image_url", iu2);
                                    newParts.put(p2);
                                    fallbackImage = true;
                                    log.append("КАРТИНКА: локальный fallback data-URI (аплод не удался)\n");
                                }
                            } else if (!u.isEmpty()) {
                                fileId = u;
                                log.append("КАРТИНКА ЧЕРЕЗ attachments (id от JS): ").append(u).append("\n");
                            } else {
                                newParts.put(p);
                            }
                        } else {
                            newParts.put(p);
                        }
                    }

                    if (fileId != null) {
                        m.put("content", text.toString());
                        JSONArray at = new JSONArray();
                        at.put(fileId);
                        m.put("attachments", at);
                        hasFileId = true;
                        changed = true;
                    } else if (fallbackImage) {
                        m.put("content", newParts);
                        changed = true;
                    }
                }

                if (!changed) return null;
                if (hasFileId) {
                    root.put("max_tokens", 6000);
                }
                return root.toString();
            } catch (Exception e) {
                log.append("transformBody: исключение ").append(e.getMessage()).append("\n");
                return null;
            }
        }

        private String setModel(String body, String model) {
            try {
                Object parsed = new JSONTokener(body).nextValue();
                if (parsed instanceof JSONObject) {
                    JSONObject root = (JSONObject) parsed;
                    root.put("model", model);
                    return root.toString();
                }
            } catch (Exception ignored) {}
            return body;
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

                String canon = url;
                if (canon != null && canon.contains("api.giga.chat")) {
                    canon = canon.replace("api.giga.chat/v1", "gigachat.devices.sberbank.ru/api/v1");
                    canon = canon.replace("api.giga.chat", "gigachat.devices.sberbank.ru");
                }

                String baseBody = body;
                if (willSendBody && isGigaApi) {
                    String norm = normalizeJson(baseBody);
                    if (norm != null) baseBody = norm;

                    StringBuilder tlog = new StringBuilder();
                    String transformed = transformBody(baseBody, tlog);
                    if (transformed != null) {
                        baseBody = transformed;
                        writeDiagFile(BUILD_TAG + "\n" + tlog.toString()
                                + "ФИНАЛЬНОЕ ТЕЛО: длина=" + baseBody.length() + ", JSON валиден\n"
                                + "Начало: " + shorten(baseBody, 300) + "\n"
                                + "Конец: ...(обрезано)" + tail(baseBody, 300) + "\n");
                    } else {
                        writeDiagFile(BUILD_TAG + "\nФИНАЛЬНОЕ ТЕЛО (без преобразования): длина=" + baseBody.length() + "\n"
                                + "Начало: " + shorten(baseBody, 300) + "\n");
                    }
                }

                boolean hasAttachments = baseBody != null && baseBody.contains("\"attachments\"");
                String[] visionModels = {"GigaChat-2-Max", "GigaChat-3-Ultra", "GigaChat-2-Pro"};
                String ct = "application/json";

                List<String[]> attempts = new ArrayList<String[]>();
                if (willSendBody && isGigaApi) {
                    if (hasAttachments) {
                        for (String m : visionModels) {
                            String b = setModel(baseBody, m);
                            attempts.add(new String[]{GW_CHAT, b, ct, "шлюз, модель " + m});
                            attempts.add(new String[]{GW_CHAT, asciiEscape(b), ct, "шлюз ASCII, модель " + m});
                            attempts.add(new String[]{CANON_CHAT, b, ct, "канон, модель " + m});
                        }
                    } else {
                        attempts.add(new String[]{url, baseBody, ct, "шлюз, как есть"});
                        attempts.add(new String[]{url, asciiEscape(baseBody), ct, "шлюз, ASCII"});
                        if (!canon.equals(url)) {
                            attempts.add(new String[]{canon, baseBody, ct, "канон, как есть"});
                        }
                    }
                } else {
                    String ct2 = willSendBody
                            ? (hasPageCT && !pageCT.isEmpty() ? pageCT : null)
                            : null;
                    attempts.add(new String[]{url, body, ct2, "как есть"});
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

        // Приём скриншота из JS. Сжимает, грузит в /v1/files (purpose=general),
        // при успехе запоминает fileId. Если не вышло — оставляет локально
        // для fallback через data-URI.
        @JavascriptInterface
        public String uploadFile(String url, String auth, String dataUrl) {
            try {
                String mime = "image/jpeg";
                String b64 = dataUrl == null ? "" : dataUrl;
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
                String compressed = compressImage(b64);
                String useB64 = compressed != null ? compressed : b64;
                String useMime = "image/jpeg";

                String id = "dbimg_" + (++imgCounter);
                StringBuilder ulog = new StringBuilder();
                String fileId = null;
                if (auth != null && !auth.isEmpty()) {
                    String filesUrl = (url != null && url.contains("/v1/files")) ? url : GW_FILES;
                    fileId = uploadToFilesAt(filesUrl, useB64, useMime, auth, ulog);
                } else {
                    ulog.append("АПЛОД: нет токена — сразу локальный fallback\n");
                }

                pendingImages.put(id, new String[]{useMime, useB64, fileId});

                writeDiagFile(BUILD_TAG + "\nСКРИНШОТ ПРИНЯТ: " + before
                        + " симв. base64 -> СЖАТО: " + useB64.length() + " симв. (тип " + useMime + ")\n"
                        + ulog.toString()
                        + (fileId != null
                            ? "ФАЙЛ ЗАГРУЖЕН: " + fileId + "\n"
                            : "АПЛОД НЕ УДАЛСЯ — картинка пойдёт локальным fallback\n"));

                JSONObject out = new JSONObject();
                out.put("id", id);
                out.put("object", "file");
                out.put("filename", "screenshot.jpg");
                out.put("size", useB64.length() * 3 / 4);
                out.put("created_at", System.currentTimeMillis() / 1000);
                return out.toString();
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "upload error" : e.getMessage();
                writeDiagFile(BUILD_TAG + "\nСКРИНШОТ — ИСКЛЮЧЕНИЕ: " + msg + "\n");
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

        private String tail(String s, int max) {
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
