package com.pda.uhfdemo.utils;

import com.pda.uhfdemo.entity.BindInfo;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.xml.XMLConstants;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;

import jxl.Sheet;
import jxl.Workbook;
import jxl.read.biff.BiffException;

public final class ExcelImportParser {
    private static final String OFFICE_RELATIONSHIPS =
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships";

    private ExcelImportParser() {
    }

    public static List<BindInfo> parseXls(File file) throws IOException {
        Workbook workbook = null;
        try {
            workbook = Workbook.getWorkbook(file);
            if (workbook.getNumberOfSheets() == 0) {
                throw new IOException("The Excel workbook does not contain a worksheet.");
            }
            Sheet sheet = workbook.getSheet(0);
            int headerRow = -1;
            int epcColumn = -1;
            int goodsColumn = -1;
            for (int row = 0; row < sheet.getRows(); row++) {
                String[] values = getRow(sheet, row);
                if (isEmptyRow(values)) {
                    continue;
                }
                int[] columns = findRequiredColumns(values);
                headerRow = row;
                epcColumn = columns[0];
                goodsColumn = columns[1];
                break;
            }
            if (headerRow < 0) {
                throw new IOException("The Excel worksheet is empty or missing its header row.");
            }

            List<BindInfo> records = new ArrayList<>();
            for (int row = headerRow + 1; row < sheet.getRows(); row++) {
                String epc = cell(sheet, epcColumn, row).trim();
                String goods = cell(sheet, goodsColumn, row).trim();
                addRecord(records, epc, goods, row + 1);
            }
            return records;
        } catch (BiffException error) {
            throw new IOException("The selected .xls file is invalid or could not be read.", error);
        } finally {
            if (workbook != null) {
                workbook.close();
            }
        }
    }

    public static List<BindInfo> parseXlsx(File file) throws IOException {
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry workbookEntry = zip.getEntry("xl/workbook.xml");
            ZipEntry relationshipsEntry = zip.getEntry("xl/_rels/workbook.xml.rels");
            if (workbookEntry == null || relationshipsEntry == null) {
                throw new IOException("The selected .xlsx file is not a valid Excel workbook.");
            }

            WorkbookSheetHandler workbookHandler = new WorkbookSheetHandler();
            parseXml(zip, workbookEntry, workbookHandler);
            if (workbookHandler.firstSheetRelationshipId == null) {
                throw new IOException("The Excel workbook does not contain a worksheet.");
            }

            RelationshipsHandler relationshipsHandler =
                    new RelationshipsHandler(workbookHandler.firstSheetRelationshipId);
            parseXml(zip, relationshipsEntry, relationshipsHandler);
            if (relationshipsHandler.sheetPath == null) {
                throw new IOException("The Excel worksheet could not be found.");
            }

            List<String> sharedStrings = new ArrayList<>();
            ZipEntry sharedStringsEntry = zip.getEntry("xl/sharedStrings.xml");
            if (sharedStringsEntry != null) {
                parseXml(zip, sharedStringsEntry, new SharedStringsHandler(sharedStrings));
            }

            ZipEntry sheetEntry = zip.getEntry(relationshipsHandler.sheetPath);
            if (sheetEntry == null) {
                throw new IOException("The Excel worksheet could not be found.");
            }
            WorksheetHandler worksheetHandler = new WorksheetHandler(sharedStrings);
            parseXml(zip, sheetEntry, worksheetHandler);
            if (!worksheetHandler.headerFound) {
                throw new IOException("The Excel worksheet is empty or missing its header row.");
            }
            return worksheetHandler.records;
        }
    }

    private static void parseXml(ZipFile zip, ZipEntry entry, DefaultHandler handler)
            throws IOException {
        try (InputStream input = zip.getInputStream(entry)) {
            SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(true);
            setFeatureIfSupported(factory, XMLConstants.FEATURE_SECURE_PROCESSING, true);
            setFeatureIfSupported(factory,
                    "http://apache.org/xml/features/disallow-doctype-decl", true);
            setFeatureIfSupported(factory,
                    "http://xml.org/sax/features/external-general-entities", false);
            setFeatureIfSupported(factory,
                    "http://xml.org/sax/features/external-parameter-entities", false);
            setFeatureIfSupported(factory,
                    "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            XMLReader reader = factory.newSAXParser().getXMLReader();
            reader.setEntityResolver((publicId, systemId) -> {
                throw new SAXException("External XML entities are not permitted.");
            });
            reader.setContentHandler(handler);
            reader.parse(new InputSource(input));
        } catch (ParserConfigurationException error) {
            throw new IOException("The selected .xlsx file contains invalid Excel data.", error);
        } catch (SAXException error) {
            Exception cause = error.getException();
            if (cause instanceof IOException) {
                throw (IOException) cause;
            }
            throw new IOException("The selected .xlsx file contains invalid Excel data.", error);
        }
    }

    private static void setFeatureIfSupported(SAXParserFactory factory, String feature,
                                              boolean enabled) {
        try {
            factory.setFeature(feature, enabled);
        } catch (ParserConfigurationException | SAXNotRecognizedException
                 | SAXNotSupportedException ignored) {
            // Android XML parsers support different feature sets; external entities are blocked
            // by the resolver below even when a parser does not recognize these options.
        }
    }

    private static String resolveSheetPath(String target) throws IOException {
        String path = target.startsWith("/") ? target.substring(1) : "xl/" + target;
        List<String> parts = new ArrayList<>();
        for (String part : path.split("/")) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }
            if ("..".equals(part)) {
                if (parts.isEmpty()) {
                    throw new IOException("The Excel worksheet path is invalid.");
                }
                parts.remove(parts.size() - 1);
            } else {
                parts.add(part);
            }
        }
        StringBuilder normalizedPath = new StringBuilder();
        for (String part : parts) {
            if (normalizedPath.length() > 0) {
                normalizedPath.append('/');
            }
            normalizedPath.append(part);
        }
        return normalizedPath.toString();
    }

    private static String[] getRow(Sheet sheet, int row) {
        String[] values = new String[sheet.getColumns()];
        for (int column = 0; column < values.length; column++) {
            values[column] = cell(sheet, column, row);
        }
        return values;
    }

    private static String cell(Sheet sheet, int column, int row) {
        String value = sheet.getCell(column, row).getContents();
        return value == null ? "" : value;
    }

    private static boolean isEmptyRow(String[] values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static int[] findRequiredColumns(String[] values) throws IOException {
        int epcColumn = -1;
        int goodsColumn = -1;
        for (int column = 0; column < values.length; column++) {
            String header = normalizeHeader(values[column]);
            if ("EPC".equalsIgnoreCase(header)) {
                if (epcColumn >= 0) {
                    throw missingHeaders();
                }
                epcColumn = column;
            } else if ("Goods".equalsIgnoreCase(header)) {
                if (goodsColumn >= 0) {
                    throw missingHeaders();
                }
                goodsColumn = column;
            }
        }
        if (epcColumn < 0 || goodsColumn < 0) {
            throw missingHeaders();
        }
        return new int[]{epcColumn, goodsColumn};
    }

    private static String normalizeHeader(String header) {
        return header == null ? "" : header.replace("\uFEFF", "").trim();
    }

    private static IOException missingHeaders() {
        return new IOException("The Excel worksheet must include EPC and Goods column headers.");
    }

    private static void addRecord(List<BindInfo> records, String epc, String goods, int row)
            throws IOException {
        if (epc.isEmpty() && goods.isEmpty()) {
            return;
        }
        if (epc.isEmpty() || goods.isEmpty()) {
            throw new IOException("Malformed Excel row " + row + ": EPC and Goods are required.");
        }
        records.add(new BindInfo(epc, goods));
    }

    private static String localName(String localName, String qualifiedName) {
        if (localName != null && !localName.isEmpty()) {
            return localName;
        }
        int separator = qualifiedName.indexOf(':');
        return separator >= 0 ? qualifiedName.substring(separator + 1) : qualifiedName;
    }

    private static final class WorkbookSheetHandler extends DefaultHandler {
        private String firstSheetRelationshipId;

        @Override
        public void startElement(String uri, String localName, String qualifiedName,
                                Attributes attributes) {
            if (firstSheetRelationshipId != null
                    || !"sheet".equals(localName(localName, qualifiedName))) {
                return;
            }
            firstSheetRelationshipId = attributes.getValue(OFFICE_RELATIONSHIPS, "id");
            if (firstSheetRelationshipId == null) {
                for (int i = 0; i < attributes.getLength(); i++) {
                    if ("id".equals(localName(attributes.getLocalName(i), attributes.getQName(i)))
                            && attributes.getQName(i).contains(":")) {
                        firstSheetRelationshipId = attributes.getValue(i);
                        break;
                    }
                }
            }
        }
    }

    private static final class RelationshipsHandler extends DefaultHandler {
        private final String expectedId;
        private String sheetPath;

        private RelationshipsHandler(String expectedId) {
            this.expectedId = expectedId;
        }

        @Override
        public void startElement(String uri, String localName, String qualifiedName,
                                Attributes attributes) throws SAXException {
            if (!"Relationship".equals(localName(localName, qualifiedName))) {
                return;
            }
            String id = attributes.getValue("Id");
            String target = attributes.getValue("Target");
            String type = attributes.getValue("Type");
            if (expectedId.equals(id) && target != null && type != null
                    && type.endsWith("/worksheet")) {
                try {
                    sheetPath = resolveSheetPath(target);
                } catch (IOException error) {
                    throw new SAXException(error);
                }
            }
        }
    }

    private static final class SharedStringsHandler extends DefaultHandler {
        private final List<String> sharedStrings;
        private StringBuilder currentString;
        private boolean inString;
        private boolean inText;

        private SharedStringsHandler(List<String> sharedStrings) {
            this.sharedStrings = sharedStrings;
        }

        @Override
        public void startElement(String uri, String localName, String qualifiedName,
                                Attributes attributes) {
            String name = localName(localName, qualifiedName);
            if ("si".equals(name)) {
                currentString = new StringBuilder();
                inString = true;
            } else if ("t".equals(name) && inString) {
                inText = true;
            }
        }

        @Override
        public void characters(char[] characters, int start, int length) {
            if (inText && currentString != null) {
                currentString.append(characters, start, length);
            }
        }

        @Override
        public void endElement(String uri, String localName, String qualifiedName) {
            String name = localName(localName, qualifiedName);
            if ("t".equals(name)) {
                inText = false;
            } else if ("si".equals(name) && currentString != null) {
                sharedStrings.add(currentString.toString());
                currentString = null;
                inString = false;
            }
        }
    }

    private static final class WorksheetHandler extends DefaultHandler {
        private final List<String> sharedStrings;
        private final TreeMap<Integer, String> row = new TreeMap<>();
        private final List<BindInfo> records = new ArrayList<>();
        private int currentColumn = -1;
        private int nextColumn;
        private int rowNumber;
        private String cellType;
        private StringBuilder cellValue;
        private boolean inValue;
        private boolean inText;
        private boolean headerFound;
        private int epcColumn;
        private int goodsColumn;

        private WorksheetHandler(List<String> sharedStrings) {
            this.sharedStrings = sharedStrings;
        }

        @Override
        public void startElement(String uri, String localName, String qualifiedName,
                                Attributes attributes) {
            String name = localName(localName, qualifiedName);
            if ("row".equals(name)) {
                row.clear();
                rowNumber = parseRowNumber(attributes.getValue("r"), rowNumber + 1);
                nextColumn = 0;
            } else if ("c".equals(name)) {
                currentColumn = columnIndex(attributes.getValue("r"), nextColumn);
                nextColumn = currentColumn + 1;
                cellType = attributes.getValue("t");
                cellValue = new StringBuilder();
            } else if (("v".equals(name) || "t".equals(name)) && cellValue != null) {
                if ("v".equals(name)) {
                    inValue = true;
                } else if ("inlineStr".equals(cellType)) {
                    inText = true;
                }
            }
        }

        @Override
        public void characters(char[] characters, int start, int length) {
            if (cellValue != null && (inValue || inText)) {
                cellValue.append(characters, start, length);
            }
        }

        @Override
        public void endElement(String uri, String localName, String qualifiedName)
                throws SAXException {
            String name = localName(localName, qualifiedName);
            if ("v".equals(name)) {
                inValue = false;
            } else if ("t".equals(name)) {
                inText = false;
            } else if ("c".equals(name) && cellValue != null) {
                String value = cellValue.toString();
                if ("s".equals(cellType)) {
                    try {
                        int index = Integer.parseInt(value);
                        if (index < 0 || index >= sharedStrings.size()) {
                            throw new SAXException(new IOException(
                                    "The Excel file references invalid shared data."));
                        }
                        value = sharedStrings.get(index);
                    } catch (NumberFormatException error) {
                        throw new SAXException(new IOException("The Excel file contains invalid cell data.",
                                error));
                    }
                }
                row.put(currentColumn, value);
                cellValue = null;
            } else if ("row".equals(name)) {
                processRow();
            }
        }

        private void processRow() throws SAXException {
            boolean empty = true;
            for (String value : row.values()) {
                if (value != null && !value.trim().isEmpty()) {
                    empty = false;
                    break;
                }
            }
            if (empty) {
                return;
            }
            if (!headerFound) {
                String[] headers = new String[row.isEmpty() ? 0 : row.lastKey() + 1];
                for (Map.Entry<Integer, String> entry : row.entrySet()) {
                    headers[entry.getKey()] = entry.getValue();
                }
                try {
                    int[] columns = findRequiredColumns(headers);
                    epcColumn = columns[0];
                    goodsColumn = columns[1];
                    headerFound = true;
                } catch (IOException error) {
                    throw new SAXException(error);
                }
                return;
            }
            String epc = row.get(epcColumn);
            String goods = row.get(goodsColumn);
            try {
                addRecord(records, epc == null ? "" : epc.trim(),
                        goods == null ? "" : goods.trim(), rowNumber);
            } catch (IOException error) {
                throw new SAXException(error);
            }
        }

        private static int parseRowNumber(String value, int fallback) {
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }

        private static int columnIndex(String reference, int fallback) {
            if (reference == null || reference.isEmpty()) {
                return fallback;
            }
            int column = 0;
            int letters = 0;
            for (int i = 0; i < reference.length(); i++) {
                char character = Character.toUpperCase(reference.charAt(i));
                if (character < 'A' || character > 'Z') {
                    break;
                }
                column = column * 26 + character - 'A' + 1;
                letters++;
            }
            return letters == 0 ? fallback : column - 1;
        }
    }
}
