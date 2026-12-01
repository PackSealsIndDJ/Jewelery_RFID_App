package com.pda.uhfdemo.utils;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;

import com.pda.uhfdemo.entity.BindInfo;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CsvImportManager {
    private static final ExecutorService EXECUTOR =
            Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "csv-import"));
    private static final Handler MAIN_THREAD = new Handler(Looper.getMainLooper());

    private CsvImportManager() {
    }

    public interface Callback {
        void onComplete(BindingStore.ImportSummary result);
        void onError(String message);
    }

    public interface BindingListRefreshListener {
        void refreshBindings();
    }

    public static void importCsv(ContentResolver resolver, Uri uri, Callback callback) {
        EXECUTOR.execute(() -> {
            try {
                if (!isCsvFile(resolver, uri)) {
                    throw new IOException("Please select a CSV file.");
                }
                List<BindInfo> records;
                try (InputStream input = resolver.openInputStream(uri)) {
                    if (input == null) {
                        throw new IOException("The selected file could not be opened.");
                    }
                    records = CsvImportParser.parse(new InputStreamReader(input, StandardCharsets.UTF_8));
                }
                BindingStore.ImportSummary result = BindingStore.importBindings(records);
                MAIN_THREAD.post(() -> callback.onComplete(result));
            } catch (Exception error) {
                String message = error.getMessage() == null
                        ? "Could not import the selected CSV file." : error.getMessage();
                MAIN_THREAD.post(() -> callback.onError(message));
            }
        });
    }

    private static boolean isCsvFile(ContentResolver resolver, Uri uri) throws IOException {
        String displayName = null;
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                displayName = cursor.getString(0);
            }
        }
        if (displayName != null) {
            return displayName.toLowerCase(java.util.Locale.ROOT).endsWith(".csv");
        }
        String mimeType = resolver.getType(uri);
        return "text/csv".equalsIgnoreCase(mimeType)
                || "application/csv".equalsIgnoreCase(mimeType)
                || "text/comma-separated-values".equalsIgnoreCase(mimeType);
    }

}
