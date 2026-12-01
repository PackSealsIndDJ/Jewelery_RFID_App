package com.pda.uhfdemo.utils;

import com.pda.uhfdemo.entity.BindInfo;

import java.io.IOException;
import java.io.PushbackReader;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

public final class CsvImportParser {
    private CsvImportParser() {
    }

    public static List<BindInfo> parse(Reader source) throws IOException {
        List<List<String>> rows = parseRows(source);
        int headerRow = -1;
        int epcColumn = -1;
        int goodsColumn = -1;
        for (int i = 0; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            if (isEmptyRow(row)) {
                continue;
            }
            if (row.size() != 2) {
                throw new IOException("CSV must contain exactly two columns: EPC and Goods.");
            }
            String first = row.get(0).replace("\uFEFF", "").trim();
            String second = row.get(1).trim();
            if ("EPC".equalsIgnoreCase(first) && "Goods".equalsIgnoreCase(second)) {
                epcColumn = 0;
                goodsColumn = 1;
            } else if ("Goods".equalsIgnoreCase(first) && "EPC".equalsIgnoreCase(second)) {
                goodsColumn = 0;
                epcColumn = 1;
            } else {
                throw new IOException("CSV must include EPC and Goods column headers.");
            }
            headerRow = i;
            break;
        }
        if (headerRow < 0) {
            throw new IOException("The CSV file is empty or missing its header row.");
        }

        List<BindInfo> records = new ArrayList<>();
        for (int i = headerRow + 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            if (isEmptyRow(row)) {
                continue;
            }
            if (row.size() != 2) {
                throw new IOException("Malformed CSV row " + (i + 1) + ": expected two columns.");
            }
            String epc = row.get(epcColumn).trim();
            String goods = row.get(goodsColumn).trim();
            if (epc.isEmpty() || goods.isEmpty()) {
                throw new IOException("Malformed CSV row " + (i + 1) + ": EPC and Goods are required.");
            }
            records.add(new BindInfo(epc, goods));
        }
        return records;
    }

    private static boolean isEmptyRow(List<String> row) {
        for (String value : row) {
            if (!value.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static List<List<String>> parseRows(Reader source) throws IOException {
        PushbackReader reader = new PushbackReader(source, 1);
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        boolean afterQuote = false;
        boolean rowStarted = false;
        int current;
        while ((current = reader.read()) != -1) {
            char character = (char) current;
            if (quoted) {
                if (character == '"') {
                    int next = reader.read();
                    if (next == '"') {
                        field.append('"');
                    } else {
                        quoted = false;
                        afterQuote = true;
                        if (next != -1) {
                            reader.unread(next);
                        }
                    }
                } else {
                    field.append(character);
                }
                rowStarted = true;
                continue;
            }

            if (afterQuote) {
                if (character == ',') {
                    addField(row, field);
                    afterQuote = false;
                    rowStarted = true;
                } else if (character == '\r' || character == '\n') {
                    addField(row, field);
                    addRow(rows, row);
                    afterQuote = false;
                    rowStarted = false;
                    consumeLineFeed(reader, character);
                } else if (!Character.isWhitespace(character)) {
                    throw new IOException("Malformed CSV: unexpected text after a quoted value.");
                }
            } else if (character == '"') {
                if (field.length() != 0) {
                    throw new IOException("Malformed CSV: quote inside an unquoted value.");
                }
                quoted = true;
                rowStarted = true;
            } else if (character == ',') {
                addField(row, field);
                rowStarted = true;
            } else if (character == '\r' || character == '\n') {
                addField(row, field);
                addRow(rows, row);
                rowStarted = false;
                consumeLineFeed(reader, character);
            } else {
                field.append(character);
                rowStarted = true;
            }
        }
        if (quoted) {
            throw new IOException("Malformed CSV: a quoted value was not closed.");
        }
        if (rowStarted || field.length() > 0 || !row.isEmpty() || afterQuote) {
            addField(row, field);
            addRow(rows, row);
        }
        return rows;
    }

    private static void addField(List<String> row, StringBuilder field) {
        row.add(field.toString());
        field.setLength(0);
    }

    private static void addRow(List<List<String>> rows, List<String> row) {
        rows.add(new ArrayList<>(row));
        row.clear();
    }

    private static void consumeLineFeed(PushbackReader reader, char lineEnding) throws IOException {
        if (lineEnding == '\r') {
            int next = reader.read();
            if (next != '\n' && next != -1) {
                reader.unread(next);
            }
        }
    }
}
