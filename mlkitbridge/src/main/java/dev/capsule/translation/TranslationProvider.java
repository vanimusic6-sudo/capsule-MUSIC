/*
 * SPDX-License-Identifier: Apache-2.0
 * Independent optional local translation IPC endpoint.
 */
package dev.capsule.translation;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.Process;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Small synchronous request protocol, called only from a background client thread. */
public final class TranslationProvider extends ContentProvider {
    private final Object lock = new Object();
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
    private String allowedPackage;
    private Translator client;
    private Task<?> active;
    private ScheduledFuture<?> idleClose;
    private boolean downloadFailed;

    @Override public boolean onCreate() {
        try {
            Context context = getContext();
            ApplicationInfo info = context.getPackageManager().getApplicationInfo(
                context.getPackageName(), PackageManager.GET_META_DATA);
            allowedPackage = info.metaData.getString("capsule.translation.client");
            return allowedPackage != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void authorize() {
        Context context = getContext();
        int uid = Binder.getCallingUid();
        context.enforceCallingPermission(context.getPackageName() + ".TRANSLATE", "Translation permission required");
        if (allowedPackage == null || !allowedPackage.equals(getCallingPackage()) ||
            context.getPackageManager().checkSignatures(uid, Process.myUid()) != PackageManager.SIGNATURE_MATCH) {
            throw new SecurityException("Untrusted translation caller");
        }
    }

    private static Bundle state(String status) {
        Bundle bundle = new Bundle();
        bundle.putString("status", status);
        return bundle;
    }

    private static TranslateRemoteModel model() {
        return new TranslateRemoteModel.Builder(TranslateLanguage.RUSSIAN).build();
    }

    private boolean installed() throws Exception {
        return Tasks.await(RemoteModelManager.getInstance().isModelDownloaded(model()), 5, TimeUnit.SECONDS);
    }

    private Translator translator() {
        if (client == null) {
            client = Translation.getClient(new TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(TranslateLanguage.RUSSIAN).build());
        }
        if (idleClose != null) idleClose.cancel(false);
        return client;
    }

    private void closeClient() {
        if (idleClose != null) idleClose.cancel(false);
        idleClose = null;
        if (client != null) {
            client.close();
            client = null;
        }
    }

    private void releaseWhenIdle() {
        if (idleClose != null) idleClose.cancel(false);
        idleClose = executor.schedule(() -> {
            synchronized (lock) {
                if (active == null || active.isComplete()) closeClient();
            }
        }, 6, TimeUnit.SECONDS);
    }

    private boolean tooWarm() {
        if (Build.VERSION.SDK_INT < 29) return false;
        PowerManager manager = getContext().getSystemService(PowerManager.class);
        return manager != null && manager.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_MODERATE;
    }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        authorize();
        // Clear the IPC caller identity before using our own ML Kit storage and permissions.
        long identity = Binder.clearCallingIdentity();
        try {
            synchronized (lock) {
                if (active != null && !active.isComplete()) return state("BUSY");
                switch (method) {
                    case "status":
                        return state(installed() ? "READY" : downloadFailed ? "FAILED" : "MISSING");
                    case "download":
                        if (installed()) return state("READY");
                        downloadFailed = false;
                        Task<Void> download = translator().downloadModelIfNeeded(
                            new DownloadConditions.Builder().requireWifi().build());
                        active = download;
                        download.addOnCompleteListener(executor, task -> {
                            synchronized (lock) {
                                downloadFailed = !task.isSuccessful();
                                if (active == task) active = null;
                                releaseWhenIdle();
                            }
                        });
                        return state("BUSY");
                    case "remove":
                        closeClient();
                        Tasks.await(RemoteModelManager.getInstance().deleteDownloadedModel(model()), 12, TimeUnit.SECONDS);
                        downloadFailed = false;
                        return state("MISSING");
                    case "translate":
                        if (arg == null || arg.trim().isEmpty() || arg.getBytes(StandardCharsets.UTF_8).length > 2400) {
                            return state("FAILED");
                        }
                        if (tooWarm()) return state("THERMAL");
                        if (!installed()) return state("MISSING");
                        Task<String> inference = translator().translate(arg);
                        active = inference;
                        inference.addOnCompleteListener(executor, task -> {
                            synchronized (lock) {
                                if (active == task) active = null;
                                releaseWhenIdle();
                            }
                        });
                        String output = Tasks.await(inference, 15, TimeUnit.SECONDS);
                        if (output == null || output.length() > 24000) return state("FAILED");
                        Bundle result = state("READY");
                        result.putString("text", output);
                        return result;
                    default:
                        throw new IllegalArgumentException("Unknown local translation operation");
                }
            }
        } catch (Exception ignored) {
            // Never include source text, model output, or identifying information in logs.
            return state("FAILED");
        } finally {
            Binder.restoreCallingIdentity(identity);
        }
    }

    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) { throw new UnsupportedOperationException(); }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String s, String[] a) { throw new UnsupportedOperationException(); }
}
