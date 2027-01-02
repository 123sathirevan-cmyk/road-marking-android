package com.jack.fivelakh;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final int REQ_FILE = 41;
    private WebView web;
    private ValueCallback<Uri[]> fileCb;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(true);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                fileCb = callback;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("application/json");
                i.addCategory(Intent.CATEGORY_OPENABLE);
                try {
                    startActivityForResult(Intent.createChooser(i, "Backup file select pannunga"), REQ_FILE);
                } catch (Exception e) {
                    fileCb = null;
                    return false;
                }
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "Android");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE && fileCb != null) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                result = new Uri[]{data.getData()};
            }
            fileCb.onReceiveValue(result);
            fileCb = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    private boolean notificationAccessEnabled() {
        String enabled = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return enabled != null && enabled.contains(getPackageName());
    }

    public class Bridge {
        @JavascriptInterface
        public String getSliceState() {
            try {
                SharedPreferences sp = getSharedPreferences(SliceNotificationListener.PREFS, MODE_PRIVATE);
                JSONObject o = new JSONObject();
                o.put("access", notificationAccessEnabled());
                o.put("paused", sp.getBoolean("paused", false));
                o.put("pending", new JSONArray(sp.getString("pending", "[]")));
                o.put("lastTime", sp.getLong("lastTime", 0));
                o.put("lastType", sp.getString("lastType", ""));
                o.put("lastBank", sp.getString("lastBank", ""));
                if (sp.contains("lastAmount")) o.put("lastAmount", sp.getFloat("lastAmount", 0));
                if (sp.contains("lastBalance")) o.put("lastBalance", sp.getFloat("lastBalance", 0));
                return o.toString();
            } catch (Exception e) {
                return "{\"access\":false,\"pending\":[]}";
            }
        }

        @JavascriptInterface
        public void ackSlicePending(String idsJson) {
            try {
                JSONArray ack = new JSONArray(idsJson);
                SharedPreferences sp = getSharedPreferences(SliceNotificationListener.PREFS, MODE_PRIVATE);
                JSONArray pending = new JSONArray(sp.getString("pending", "[]"));
                JSONArray keep = new JSONArray();
                for (int i = 0; i < pending.length(); i++) {
                    JSONObject o = pending.optJSONObject(i);
                    if (o == null) continue;
                    boolean done = false;
                    for (int j = 0; j < ack.length(); j++) {
                        if (o.optString("id").equals(ack.optString(j))) { done = true; break; }
                    }
                    if (!done) keep.put(o);
                }
                sp.edit().putString("pending", keep.toString()).apply();
            } catch (Exception ignored) {
            }
        }

        @JavascriptInterface
        public void openNotificationSettings() {
            runOnUiThread(() -> {
                try {
                    startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
                } catch (Exception e) {
                    try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                    catch (Exception ignored) { }
                }
            });
        }

        @JavascriptInterface
        public void setSlicePaused(boolean paused) {
            getSharedPreferences(SliceNotificationListener.PREFS, MODE_PRIVATE)
                    .edit().putBoolean("paused", paused).apply();
        }

        @JavascriptInterface
        public String getReminderState() {
            SharedPreferences sp = getSharedPreferences(ReminderReceiver.PREFS, MODE_PRIVATE);
            try {
                JSONObject o = new JSONObject();
                o.put("enabled", sp.getBoolean("enabled", false));
                o.put("hour", sp.getInt("hour", 20));
                o.put("minute", sp.getInt("minute", 0));
                return o.toString();
            } catch (Exception e) {
                return "{\"enabled\":false,\"hour\":20,\"minute\":0}";
            }
        }

        @JavascriptInterface
        public void setReminder(boolean enabled, int hour, int minute) {
            getSharedPreferences(ReminderReceiver.PREFS, MODE_PRIVATE).edit()
                    .putBoolean("enabled", enabled)
                    .putInt("hour", hour)
                    .putInt("minute", minute)
                    .apply();
            if (enabled) {
                if (Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                           != PackageManager.PERMISSION_GRANTED) {
                    runOnUiThread(() -> requestPermissions(
                            new String[]{Manifest.permission.POST_NOTIFICATIONS}, 42));
                }
                ReminderReceiver.schedule(MainActivity.this);
            } else {
                ReminderReceiver.cancel(MainActivity.this);
            }
        }

        @JavascriptInterface
        public void saveFile(String name, String content) {
            runOnUiThread(() -> {
                try {
                    if (Build.VERSION.SDK_INT >= 29) {
                        ContentValues cv = new ContentValues();
                        cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                        cv.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                        cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                        Uri uri = getContentResolver().insert(
                                MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                        if (uri == null) throw new Exception("no uri");
                        OutputStream os = getContentResolver().openOutputStream(uri);
                        if (os == null) throw new Exception("no stream");
                        os.write(content.getBytes("UTF-8"));
                        os.close();
                    } else {
                        File f = new File(getExternalFilesDir(null), name);
                        FileOutputStream fos = new FileOutputStream(f);
                        fos.write(content.getBytes("UTF-8"));
                        fos.close();
                    }
                    Toast.makeText(MainActivity.this,
                            "Backup Downloads-la save aayiduchu", Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this,
                            "Backup save mudiyala: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        }
    }
}
