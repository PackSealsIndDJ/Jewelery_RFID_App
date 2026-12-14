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
                String sourceName = displayName(resolver, uri);
                ImportFileType fileType = getFileType(resolver, uri, sourceName);
                if (fileType == ImportFileType.UNSUPPORTED) {
                    throw new IOException("Unsupported file type. Select a .csv or Excel workbook file.");
                }
                if (cacheDirectory == null || (!cacheDirectory.isDirectory()
                        && !cacheDirectory.mkdirs())) {
                    throw new IOException("Could not prepare temporary storage for the import.");
                }
                String suffix = getSuffix(sourceName, fileType);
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

    private static ImportFileType getFileType(ContentResolver resolver, Uri uri, String displayName)
            throws IOException {
        if (displayName != null) {
            String name = displayName.toLowerCase(Locale.ROOT);
            if (name.endsWith(".csv")) return ImportFileType.CSV;
            if (name.endsWith(".xls") || name.endsWith(".xlt")) return ImportFileType.XLS;
            if (name.endsWith(".xlsx") || name.endsWith(".xlsm")
                    || name.endsWith(".xltx") || name.endsWith(".xltm")) {
                return ImportFileType.XLSX;
            }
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
                || "application/vnd.ms-excel.sheet.macroenabled.12".equalsIgnoreCase(mimeType)
                || "application/vnd.openxmlformats-officedocument.spreadsheetml.template"
                .equalsIgnoreCase(mimeType)
                || "application/vnd.ms-excel.template.macroenabled.12".equalsIgnoreCase(mimeType)
                || "application/xlsx".equalsIgnoreCase(mimeType)) {
            return ImportFileType.XLSX;
        }
        return ImportFileType.UNSUPPORTED;
    }

    private static String displayName(ContentResolver resolver, Uri uri) throws IOException {
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        }
        return null;
    }

    private static String getSuffix(String displayName, ImportFileType fileType) {
        if (displayName != null) {
            String name = displayName.toLowerCase(Locale.ROOT);
            String[] supportedSuffixes = {
                    ".csv", ".xls", ".xlt", ".xlsx", ".xlsm", ".xltx", ".xltm"
            };
            for (String suffix : supportedSuffixes) {
                if (name.endsWith(suffix)) {
                    return suffix;
                }
            }
        }
        return fileType == ImportFileType.XLS ? ".xls"
                : fileType == ImportFileType.XLSX ? ".xlsx" : ".csv";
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
