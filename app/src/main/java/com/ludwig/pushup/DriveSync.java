package com.ludwig.pushup;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;

import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.common.api.Scope;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Instant sync to the user's own Google Drive, in the hidden app folder (appDataFolder) that only this app can see.
 * One file, pumpitup-sync.json. The page merges the downloaded copy with what's on the phone, then uploads the result.
 */
final class DriveSync {
    static final int REQ_AUTH = 40;
    private static final String SCOPE = "https://www.googleapis.com/auth/drive.appdata";
    private static final String FILE = "pumpitup-sync.json";
    private static final String API = "https://www.googleapis.com/drive/v3/";
    private static final String UP = "https://www.googleapis.com/upload/drive/v3/files";

    interface TokenCb { void ok(String token); void fail(String why); }

    private final MainActivity a;
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private volatile String token;
    private volatile long tokenAt;
    private TokenCb pending;

    DriveSync(MainActivity a) { this.a = a; }

    private SharedPreferences p() { return ReminderReceiver.prefs(a); }

    String status() {
        try {
            SharedPreferences p = p();
            return new JSONObject().put("on", p.getBoolean("drive_on", false)).put("email", p.getString("drive_email", ""))
                    .put("last", p.getLong("drive_last", 0)).toString();
        } catch (Exception e) { return "{\"on\":false}"; }
    }

    void signIn() {
        getToken(true, new TokenCb() {
            public void ok(final String t) {
                p().edit().putBoolean("drive_on", true).apply();
                bg.execute(new Runnable() {
                    public void run() {
                        String email = "";
                        try { email = new JSONObject(http("GET", API + "about?fields=user(emailAddress)", t, null, null))
                                .getJSONObject("user").optString("emailAddress", ""); } catch (Exception ignored) { }
                        p().edit().putString("drive_email", email).apply();
                        a.js("window.__drive&&__drive('signedin'," + JSONObject.quote(email) + ")");
                    }
                });
            }
            public void fail(String why) { a.js("window.__drive&&__drive('error'," + JSONObject.quote(nice(why)) + ")"); }
        });
    }

    void signOut() {
        token = null;
        p().edit().putBoolean("drive_on", false).remove("drive_email").remove("drive_id").apply();
    }

    /** Download the Drive copy and hand it to the page (empty text if there is none yet). */
    void download() {
        getToken(false, new TokenCb() {
            public void ok(final String t) {
                bg.execute(new Runnable() {
                    public void run() {
                        try {
                            String id = fileId(t);
                            String text = id == null ? "" : http("GET", API + "files/" + id + "?alt=media", t, null, null);
                            a.js("window.__driveGot&&__driveGot(true," + JSONObject.quote(text) + ")");
                        } catch (Exception e) { failed(e); }
                    }
                });
            }
            public void fail(String why) { a.js("window.__drive&&__drive('signin'," + JSONObject.quote(nice(why)) + ")"); }
        });
    }

    void upload(final String json) {
        getToken(false, new TokenCb() {
            public void ok(final String t) {
                bg.execute(new Runnable() {
                    public void run() {
                        try {
                            byte[] data = json.getBytes("UTF-8");
                            String id = fileId(t);
                            if (id != null) {
                                http("PATCH", UP + "/" + id + "?uploadType=media", t, "application/json", data);
                            } else {
                                String b = "pumpitup_part";
                                ByteArrayOutputStream body = new ByteArrayOutputStream();
                                body.write(("--" + b + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"
                                        + "{\"name\":\"" + FILE + "\",\"parents\":[\"appDataFolder\"]}\r\n--" + b
                                        + "\r\nContent-Type: application/json\r\n\r\n").getBytes("UTF-8"));
                                body.write(data);
                                body.write(("\r\n--" + b + "--").getBytes("UTF-8"));
                                String r = http("POST", UP + "?uploadType=multipart&fields=id", t, "multipart/related; boundary=" + b, body.toByteArray());
                                p().edit().putString("drive_id", new JSONObject(r).optString("id")).apply();
                            }
                            long now = System.currentTimeMillis();
                            p().edit().putLong("drive_last", now).apply();
                            a.js("window.__drive&&__drive('saved'," + now + ")");
                        } catch (Exception e) { failed(e); }
                    }
                });
            }
            public void fail(String why) { a.js("window.__drive&&__drive('signin'," + JSONObject.quote(nice(why)) + ")"); }
        });
    }

    void onResult(int res, Intent data) {
        TokenCb cb = pending;
        pending = null;
        if (cb == null) return;
        if (res != Activity.RESULT_OK) { cb.fail("cancelled"); return; }
        try {
            AuthorizationResult r = Identity.getAuthorizationClient(a).getAuthorizationResultFromIntent(data);
            if (r.getAccessToken() == null) { cb.fail("no access"); return; }
            token = r.getAccessToken();
            tokenAt = System.currentTimeMillis();
            cb.ok(token);
        } catch (Exception e) { cb.fail(String.valueOf(e.getMessage())); }
    }

    private void getToken(final boolean interactive, final TokenCb cb) {
        if (token != null && System.currentTimeMillis() - tokenAt < 40 * 60 * 1000L) { cb.ok(token); return; }
        a.runOnUiThread(new Runnable() {
            public void run() {
                try {
                    AuthorizationRequest req = AuthorizationRequest.builder()
                            .setRequestedScopes(Collections.singletonList(new Scope(SCOPE))).build();
                    Identity.getAuthorizationClient(a).authorize(req)
                            .addOnSuccessListener(new com.google.android.gms.tasks.OnSuccessListener<AuthorizationResult>() {
                                public void onSuccess(AuthorizationResult r) {
                                    if (r.hasResolution()) {
                                        if (!interactive || r.getPendingIntent() == null) { cb.fail("signin"); return; }
                                        pending = cb;
                                        try {
                                            a.startIntentSenderForResult(r.getPendingIntent().getIntentSender(), REQ_AUTH, null, 0, 0, 0);
                                        } catch (Exception e) { pending = null; cb.fail(String.valueOf(e.getMessage())); }
                                    } else if (r.getAccessToken() != null) {
                                        token = r.getAccessToken();
                                        tokenAt = System.currentTimeMillis();
                                        cb.ok(token);
                                    } else cb.fail("no access");
                                }
                            })
                            .addOnFailureListener(new com.google.android.gms.tasks.OnFailureListener() {
                                public void onFailure(Exception e) { cb.fail(String.valueOf(e.getMessage())); }
                            });
                } catch (Exception e) { cb.fail(String.valueOf(e.getMessage())); }
            }
        });
    }

    private String fileId(String t) throws Exception {
        String q = URLEncoder.encode("name='" + FILE + "'", "UTF-8");
        JSONArray f = new JSONObject(http("GET", API + "files?spaces=appDataFolder&orderBy=modifiedTime%20desc&fields=files(id)&q=" + q, t, null, null))
                .optJSONArray("files");
        return f != null && f.length() > 0 ? f.getJSONObject(0).getString("id") : null;
    }

    private void failed(Exception e) {
        if (e instanceof AuthError) token = null;
        a.js("window.__drive&&__drive('error'," + JSONObject.quote(e instanceof AuthError ? "Google sign-in expired, trying again next time" : nice(e.getMessage())) + ")");
    }

    private static String nice(String why) {
        if (why == null) return "Sync failed";
        if (why.contains("cancelled")) return "Sign-in cancelled";
        if (why.contains("signin")) return "Tap Sign in with Google again";
        if (why.contains("10:") || why.contains("DEVELOPER_ERROR")) return "Google setup not finished (check the SHA-1 and package name)";
        if (why.contains("Unable to resolve host") || why.contains("timeout")) return "No internet, will sync later";
        return why.length() > 120 ? why.substring(0, 120) : why;
    }

    static final class AuthError extends Exception { }

    private static String http(String method, String url, String token, String ctype, byte[] body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        if ("PATCH".equals(method)) { c.setRequestMethod("POST"); c.setRequestProperty("X-HTTP-Method-Override", "PATCH"); }
        else c.setRequestMethod(method);
        c.setRequestProperty("Authorization", "Bearer " + token);
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", ctype);
            OutputStream o = c.getOutputStream();
            o.write(body);
            o.close();
        }
        int code = c.getResponseCode();
        InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
        String s = "";
        if (in != null) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            s = bo.toString("UTF-8");
        }
        c.disconnect();
        if (code == 401) throw new AuthError();
        if (code >= 400) throw new Exception("Drive error " + code);
        return s;
    }
}
