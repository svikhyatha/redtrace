package io.github.svikhyatha.redtrace.analyzer.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvParserTest {
    @Test
    void simpleRows() {
        List<Map<String, String>> r = CsvParser.parse("a,b\n1,2\n3,4\n");
        assertEquals(2, r.size());
        assertEquals("1", r.get(0).get("a"));
        assertEquals("4", r.get(1).get("b"));
    }

    @Test
    void quotedFieldWithCommasAndDoubledQuotes() {
        List<Map<String, String>> r = CsvParser.parse("\"job\",\"why\"\n\"mvn (jdk25, 25, verify)\",\"say \"\"hi\"\"\"\n");
        assertEquals("mvn (jdk25, 25, verify)", r.get(0).get("job"));
        assertEquals("say \"hi\"", r.get(0).get("why"));
    }

    @Test
    void crlfAndNoTrailingNewline() {
        List<Map<String, String>> r = CsvParser.parse("a,b\r\n1,2\r\n3,4");
        assertEquals(2, r.size());
        assertEquals("3", r.get(1).get("a"));
    }

    @Test
    void blankLinesSkipped() {
        List<Map<String, String>> r = CsvParser.parse("\na,b\n\n1,2\n\n");
        assertEquals(1, r.size());
    }

    @Test
    void newlineInsideQuotes() {
        List<Map<String, String>> r = CsvParser.parse("a,b\n\"x\ny\",2\n");
        assertEquals("x\ny", r.get(0).get("a"));
    }

    @Test
    void emptyFieldsKept() {
        List<Map<String, String>> r = CsvParser.parse("a,b,c\n1,,\n,\"\",3\n");
        assertEquals("", r.get(0).get("b"));
        assertEquals("", r.get(0).get("c"));
        assertEquals("", r.get(1).get("a"));
        assertEquals("", r.get(1).get("b"));
        assertEquals("3", r.get(1).get("c"));
    }

    @Test
    void wrongFieldCountFails() {
        Throwable t = assertThrows(IllegalArgumentException.class, () -> CsvParser.parse("a,b\n1,2,3\n"));
        assertTrue(t.getMessage().contains("data row 1"));
    }

    @Test
    void unterminatedQuoteFails() {
        assertThrows(IllegalArgumentException.class, () -> CsvParser.parse("a,b\n\"x,2\n"));
    }

    @Test
    void textAfterClosingQuoteFails() {
        assertThrows(IllegalArgumentException.class, () -> CsvParser.parse("a,b\n\"x\"y,2\n"));
    }

    @Test
    void quoteInsideUnquotedFieldFails() {
        assertThrows(IllegalArgumentException.class, () -> CsvParser.parse("a,b\nx\"y\",2\n"));
    }

    @Test
    void duplicateAndEmptyHeaderFail() {
        assertThrows(IllegalArgumentException.class, () -> CsvParser.parse("a,a\n1,2\n"));
        assertThrows(IllegalArgumentException.class, () -> CsvParser.parse("a,\n1,2\n"));
    }

    @Test
    void emptyTextFails() {
        assertThrows(IllegalArgumentException.class, () -> CsvParser.parse(""));
        assertThrows(IllegalArgumentException.class, () -> CsvParser.parse("\n\n"));
    }

    @Test
    void readStripsBomAndRejectsBadUtf8(@TempDir Path tmp) throws IOException {
        Path ok = tmp.resolve("ok.csv");
        Files.write(ok, new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'a', ',', 'b', '\n', '1', ',', '2', '\n'});
        assertEquals("1", CsvParser.read(ok).get(0).get("a"));
        Path bad = tmp.resolve("bad.csv");
        Files.write(bad, "a\n".getBytes(StandardCharsets.UTF_8));
        Files.write(bad, new byte[] {'a', '\n', (byte) 0xFF, '\n'});
        assertThrows(IOException.class, () -> CsvParser.read(bad));
    }
}
