package com.pda.uhfdemo.utils;

import com.pda.uhfdemo.entity.BindInfo;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import jxl.Workbook;
import jxl.write.Label;
import jxl.write.WritableSheet;
import jxl.write.WritableWorkbook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class ExcelImportParserTest {
    @Test
    public void parsesXlsxWithReversedHeadersAndExtraColumns() throws Exception {
        File file = createXlsx(
                "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                        + "<si><t>gOoDs</t></si><si><t>ePc</t></si>"
                        + "<si><t>Gold ring</t></si><si><t>epc-1</t></si>"
                        + "<si><t>Ignored</t></si></sst>",
                "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                        + "<sheetData><row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c>"
                        + "<c r=\"B1\" t=\"s\"><v>1</v></c><c r=\"C1\" t=\"s\"><v>4</v></c></row>"
                        + "<row r=\"2\"><c r=\"A2\" t=\"s\"><v>2</v></c>"
                        + "<c r=\"B2\" t=\"s\"><v>3</v></c></row></sheetData></worksheet>");
        try {
            List<BindInfo> records = ExcelImportParser.parseXlsx(file);

            assertEquals(1, records.size());
            assertEquals("epc-1", records.get(0).getEpc());
            assertEquals("Gold ring", records.get(0).getName());
        } finally {
            file.delete();
        }
    }

    @Test
    public void parsesXlsxWithRichSharedStringsAndInlineWorksheetCells() throws Exception {
        File file = createXlsx(
                "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                        + "<si><r><t>EP</t></r><r><t>C</t></r></si>"
                        + "<si><t>Goods</t></si></sst>",
                "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                        + "<sheetData><row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c>"
                        + "<c r=\"B1\" t=\"s\"><v>1</v></c></row>"
                        + "<row r=\"2\"><c r=\"A2\" t=\"inlineStr\"><is><t>epc-inline</t></is></c>"
                        + "<c r=\"B2\" t=\"inlineStr\"><is><t>Silver ring</t></is></c></row>"
                        + "</sheetData></worksheet>");
        try {
            List<BindInfo> records = ExcelImportParser.parseXlsx(file);

            assertEquals(1, records.size());
            assertEquals("epc-inline", records.get(0).getEpc());
            assertEquals("Silver ring", records.get(0).getName());
        } finally {
            file.delete();
        }
    }

    @Test
    public void parsesLegacyXls() throws Exception {
        File file = File.createTempFile("bind-import-test-", ".xls");
        writeXls(file, false);
        try {
            List<BindInfo> records = ExcelImportParser.parseXls(file);
            assertEquals(1, records.size());
            assertEquals("epc-1", records.get(0).getEpc());
            assertEquals("Gold ring", records.get(0).getName());
        } finally {
            file.delete();
        }
    }

    @Test
    public void rejectsXlsRowsWithMissingRequiredValues() throws Exception {
        File file = File.createTempFile("bind-import-test-", ".xls");
        writeXls(file, true);
        try {
            ExcelImportParser.parseXls(file);
            fail("Expected the incomplete row to be rejected.");
        } catch (IOException expected) {
            // Expected validation failure.
        } finally {
            file.delete();
        }
    }

    @Test
    public void rejectsXlsxWithMissingRequiredColumns() throws Exception {
        File file = createXlsx(null,
                "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                        + "<sheetData><row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>Tag</t></is></c>"
                        + "<c r=\"B1\" t=\"inlineStr\"><is><t>Name</t></is></c></row>"
                        + "</sheetData></worksheet>");
        try {
            ExcelImportParser.parseXlsx(file);
            fail("Expected missing required headers to be rejected.");
        } catch (IOException expected) {
            // Expected validation failure.
        } finally {
            file.delete();
        }
    }

    private File createXlsx(String sharedStrings, String worksheet) throws IOException {
        File file = File.createTempFile("bind-import-test-", ".xlsx");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            addEntry(zip, "xl/workbook.xml",
                    "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                            + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                            + "<sheets><sheet name=\"Bindings\" sheetId=\"1\" r:id=\"rId1\"/>"
                            + "</sheets></workbook>");
            addEntry(zip, "xl/_rels/workbook.xml.rels",
                    "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" "
                            + "Target=\"worksheets/sheet1.xml\"/></Relationships>");
            if (sharedStrings != null) {
                addEntry(zip, "xl/sharedStrings.xml", sharedStrings);
            }
            addEntry(zip, "xl/worksheets/sheet1.xml", worksheet);
        }
        return file;
    }

    private void writeXls(File file, boolean includeInvalidRow) throws Exception {
        WritableWorkbook workbook = Workbook.createWorkbook(file);
        WritableSheet sheet = workbook.createSheet("Bindings", 0);
        sheet.addCell(new Label(0, 0, "ePc"));
        sheet.addCell(new Label(1, 0, "gOoDs"));
        sheet.addCell(new Label(0, 1, "epc-1"));
        sheet.addCell(new Label(1, 1, "Gold ring"));
        if (includeInvalidRow) {
            sheet.addCell(new Label(0, 2, "epc-2"));
        }
        workbook.write();
        workbook.close();
    }

    private void addEntry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
