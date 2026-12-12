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
import java.io.OutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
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

    public static void importFile(ContentResolver resolver, File cacheDirectory, Uri uri,
                                  Callback callback) {
        EXECUTOR.execute(() -> {
            File importFile = null;
            try {
                ImportFileType fileType = getFileType(resolver, uri);
                if (fileType == ImportFileType.UNSUPPORTED) {
                    throw new IOException("Unsupported file type. Select a .csv, .xls, or .xlsx file.");
                }
                if (cacheDirectory == null || (!cacheDirectory.isDirectory()
                        && !cacheDirectory.mkdirs())) {
                    throw new IOException("Could not prepare temporary storage for the import.");
                }
                String suffix = fileType == ImportFileType.XLS ? ".xls"
                        : fileType == ImportFileType.XLSX ? ".xlsx" : ".csv";
                importFile = File.createTempFile("bind-import-", suffix, cacheDirectory);
                copyToFile(resolver, uri, importFile);

                List<BindInfo> records;
                if (fileType == ImportFileType.CSV) {
                    try (InputStream input = new java.io.FileInputStream(importFile)) {
                        records = CsvImportParser.parse(
                                new InputStreamReader(input, StandardCharsets.UTF_8));
                    }
                } else if (fileType == ImportFileType.XLS) {
                    records = ExcelImportParser.parseXls(importFile);
                } else {
                    records = ExcelImportParser.parseXlsx(importFile);
                }
                if (records.isEmpty()) {
                    throw new IOException("The selected file contains no importable data rows.");
                }
                BindingStore.ImportSummary result = BindingStore.importBindings(records);
                MAIN_THREAD.post(() -> callback.onComplete(result));
            } catch (Exception error) {
                String message = error.getMessage() == null
                        ? "Could not read the selected file." : error.getMessage();
                MAIN_THREAD.post(() -> callback.onError(message));
            } finally {
                if (importFile != null && importFile.exists() && !importFile.delete()) {
                    importFile.deleteOnExit();
                }
            }
        });
    }

    private static ImportFileType getFileType(ContentResolver resolver, Uri uri) throws IOException {
        String displayName = null;
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                displayName = cursor.getString(0);
            }
        }
        if (displayName != null) {
            String name = displayName.toLowerCase(Locale.ROOT);
            if (name.endsWith(".csv")) return ImportFileType.CSV;
            if (name.endsWith(".xls")) return ImportFileType.XLS;
            if (name.endsWith(".xlsx")) return ImportFileType.XLSX;
            return ImportFileType.UNSUPPORTED;
        }
        String mimeType = resolver.getType(uri);
        if ("text/csv".equalsIgnoreCase(mimeType)
                || "application/csv".equalsIgnoreCase(mimeType)
                || "text/comma-separated-values".equalsIgnoreCase(mimeType)) {
            return ImportFileType.CSV;
        }
        if ("application/vnd.ms-excel".equalsIgnoreCase(mimeType)
                || "application/msexcel".equalsIgnoreCase(mimeType)
                || "application/xls".equalsIgnoreCase(mimeType)) {
            return ImportFileType.XLS;
        }
        if ("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                .equalsIgnoreCase(mimeType)
                || "application/xlsx".equalsIgnoreCase(mimeType)) {
            return ImportFileType.XLSX;
        }
        return ImportFileType.UNSUPPORTED;
    }

    private static void copyToFile(ContentResolver resolver, Uri uri, File destination)
            throws IOException {
        try (InputStream input = resolver.openInputStream(uri);
             OutputStream output = new FileOutputStream(destination)) {
            if (input == null) {
                throw new IOException("The selected file could not be opened.");
            }
            byte[] buffer = new byte[16 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
        }
    }

    private enum ImportFileType {
        CSV, XLS, XLSX, UNSUPPORTED
    }

}
