package com.pda.uhfdemo.utils;

import com.pda.uhfdemo.entity.BindInfo;

import org.junit.Test;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class CsvImportParserTest {
    @Test
    public void parsesHeadersQuotedGoodsAndIgnoresEmptyRows() throws Exception {
        String csv = "\uFEFFEPC,Goods\r\n"
                + "300833B2DDD9014000000001,\"Product A, blue\"\r\n"
                + "\r\n"
                + "300833B2DDD9014000000002,\"Product \"\"B\"\"\nsecond line\"\r\n";

        List<BindInfo> records = CsvImportParser.parse(new StringReader(csv));

        assertEquals(2, records.size());
        assertEquals("300833B2DDD9014000000001", records.get(0).getEpc());
        assertEquals("Product A, blue", records.get(0).getName());
        assertEquals("Product \"B\"\nsecond line", records.get(1).getName());
    }

    @Test
    public void supportsReversedColumnsAndLargeFiles() throws Exception {
        StringBuilder csv = new StringBuilder("Goods,EPC\n");
        for (int i = 0; i < 1200; i++) {
            csv.append("Product ").append(i).append(",epc-").append(i).append('\n');
        }

        List<BindInfo> records = CsvImportParser.parse(new StringReader(csv.toString()));

        assertEquals(1200, records.size());
        assertEquals("epc-1199", records.get(1199).getEpc());
        assertEquals("Product 1199", records.get(1199).getName());
    }

    @Test
    public void matchesEpcAndGoodsHeadersRegardlessOfCase() throws Exception {
        List<BindInfo> records = CsvImportParser.parse(
                new StringReader("gOoDs,ePc\nGold ring,epc-1\n"));

        assertEquals(1, records.size());
        assertEquals("epc-1", records.get(0).getEpc());
        assertEquals("Gold ring", records.get(0).getName());
    }

    @Test
    public void rejectsMissingHeadersAndMalformedCsv() throws Exception {
        assertInvalid("Tag,Name\nepc-1,Product\n");
        assertInvalid("EPC,Goods\nepc-1,\"unfinished\n");
        assertInvalid("EPC,Goods\nepc-1,Product,extra\n");
    }

    private void assertInvalid(String csv) throws Exception {
        try {
            CsvImportParser.parse(new StringReader(csv));
            fail("Expected malformed CSV to be rejected.");
        } catch (IOException expected) {
            // Expected validation failure.
        }
    }
}
