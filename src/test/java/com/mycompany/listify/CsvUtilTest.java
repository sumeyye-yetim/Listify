package com.mycompany.listify;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class CsvUtilTest {

    @Test
    void plainValuesAreQuoted() {
        assertEquals("\"Read chapter 7\"", CsvUtil.cell("Read chapter 7"));
        assertEquals("\"\"", CsvUtil.cell(null));
        assertEquals("\"\"", CsvUtil.cell(""));
    }

    @Test
    void quotesAreDoubled() {
        assertEquals("\"say \"\"hi\"\"\"", CsvUtil.cell("say \"hi\""));
    }

    @Test
    void formulasAreNeutralised() {
        assertEquals("\"'=HYPERLINK(\"\"http://x\"\")\"", CsvUtil.cell("=HYPERLINK(\"http://x\")"));
        assertEquals("\"'+1\"", CsvUtil.cell("+1"));
        assertEquals("\"'-2\"", CsvUtil.cell("-2"));
        assertEquals("\"'@SUM(A1)\"", CsvUtil.cell("@SUM(A1)"));
    }
}
