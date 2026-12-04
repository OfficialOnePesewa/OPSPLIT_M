package com.op.splitmerger;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public class MainActivity extends Activity {

    private static final int FILE_CHOOSER_CODE = 1001;
    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } catch (Exception ignored) {
            }
        }

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> filePathCallback, FileChooserParams fileChooserParams) {
                MainActivity.this.filePathCallback = filePathCallback;
                Intent intent = fileChooserParams.createIntent();
                try {
                    startActivityForResult(intent, FILE_CHOOSER_CODE);
                } catch (Exception e) {
                    MainActivity.this.filePathCallback = null;
                    return false;
                }
                return true;
            }
        });

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_CODE && filePathCallback != null) {
            Uri[] results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
    }

    public class AndroidBridge {

        @JavascriptInterface
        public String getInstalledApps() {
            JSONArray arr = new JSONArray();
            PackageManager pm = getPackageManager();
            List<ApplicationInfo> apps = pm.getInstalledApplications(0);

            for (ApplicationInfo info : apps) {
                try {
                    JSONObject item = new JSONObject();
                    CharSequence label = pm.getApplicationLabel(info);
                    item.put("name", label != null ? label.toString() : info.packageName);
                    item.put("packageName", info.packageName);

                    boolean isSplit = info.splitPublicSourceDirs != null && info.splitPublicSourceDirs.length > 0;
                    int splitCount = isSplit ? (info.splitPublicSourceDirs.length + 1) : 1;
                    item.put("isSplit", isSplit);
                    item.put("splitCount", splitCount);
                    arr.put(item);
                } catch (Exception ignored) {
                }
            }
            return arr.toString();
        }

        @JavascriptInterface
        public boolean detectPairip(String packageName) {
            try {
                ApplicationInfo info = getPackageManager().getApplicationInfo(packageName, 0);
                List<String> paths = new ArrayList<>();
                paths.add(info.publicSourceDir);
                if (info.splitPublicSourceDirs != null) {
                    Collections.addAll(paths, info.splitPublicSourceDirs);
                }

                for (String path : paths) {
                    try (ZipFile zip = new ZipFile(path)) {
                        Enumeration<? extends ZipEntry> entries = zip.entries();
                        while (entries.hasMoreElements()) {
                            String name = entries.nextElement().getName().toLowerCase(Locale.US);
                            if (name.contains("pairip") || name.endsWith("libpairipcore.so")) {
                                return true;
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            return false;
        }

        @JavascriptInterface
        public String extractInstalledApp(String packageName, String suffix, String ext, boolean stripSig) {
            try {
                ApplicationInfo info = getPackageManager().getApplicationInfo(packageName, 0);
                List<String> sources = new ArrayList<>();
                sources.add(info.publicSourceDir);
                if (info.splitPublicSourceDirs != null) {
                    Collections.addAll(sources, info.splitPublicSourceDirs);
                }

                File outDir = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS), "OPSPLIT_M");
                if (!outDir.exists()) {
                    outDir.mkdirs();
                }

                String safeSuffix = (suffix == null || suffix.isEmpty()) ? "_opsplit_m" : suffix;
                String safeExt = (ext == null || ext.isEmpty()) ? ".apk" : ext;
                File outFile = new File(outDir, packageName + safeSuffix + safeExt);

                if (".apk".equals(safeExt)) {
                    mergeApks(sources, outFile, stripSig);
                } else {
                    bundleApks(sources, outFile);
                }
                return outFile.getAbsolutePath();
            } catch (Exception e) {
                return "ERROR: " + e.getMessage();
            }
        }

        private void mergeApks(List<String> apkPaths, File outFile, boolean stripSig) throws Exception {
            Set<String> seen = new HashSet<>();
            byte[] buf = new byte[16384];

            try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outFile))) {
                for (int i = 0; i < apkPaths.size(); i++) {
                    try (ZipFile zf = new ZipFile(apkPaths.get(i))) {
                        Enumeration<? extends ZipEntry> entries = zf.entries();
                        while (entries.hasMoreElements()) {
                            ZipEntry entry = entries.nextElement();
                            String name = entry.getName();
                            if (entry.isDirectory() || seen.contains(name)) continue;

                            if (stripSig && name.startsWith("META-INF/") &&
                                    (name.endsWith(".RSA") || name.endsWith(".DSA") ||
                                     name.endsWith(".EC") || name.endsWith(".SF") || name.endsWith(".MF"))) {
                                continue;
                            }
                            if (i > 0 && ("AndroidManifest.xml".equals(name) || "resources.arsc".equals(name))) {
                                continue;
                            }

                            seen.add(name);
                            zos.putNextEntry(new ZipEntry(name));
                            try (InputStream is = zf.getInputStream(entry)) {
                                int read;
                                while ((read = is.read(buf)) > 0) {
                                    zos.write(buf, 0, read);
                                }
                            }
                            zos.closeEntry();
                        }
                    }
                }
            }
        }

        private void bundleApks(List<String> apkPaths, File outFile) throws Exception {
            byte[] buf = new byte[16384];
            try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outFile))) {
                for (String path : apkPaths) {
                    File f = new File(path);
                    zos.putNextEntry(new ZipEntry(f.getName()));
                    try (FileInputStream fis = new FileInputStream(f)) {
                        int read;
                        while ((read = fis.read(buf)) > 0) {
                            zos.write(buf, 0, read);
                        }
                    }
                    zos.closeEntry();
                }
            }
        }
    }
}
