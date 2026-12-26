import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsoleExportMenuTest {
    @Test
    void eachNumberSelectsExactlyOneFormat() throws IOException {
        ExportFormat[] formats = ExportFormat.values();
        assertEquals(5, formats.length);
        for (int i = 0; i < formats.length; i++) {
            List<ExportFormat> selected = ConsoleExportMenu.choose(
                    reader("  " + (i + 1) + "  \n"), discardOutput());
            assertEquals(List.of(formats[i]), selected);
        }
    }

    @Test
    void lastOptionSelectsEveryFormatInDisplayOrder() throws IOException {
        assertEquals(
                List.of(ExportFormat.TXT, ExportFormat.DOCX, ExportFormat.PDF,
                        ExportFormat.HTML, ExportFormat.MARKDOWN),
                ConsoleExportMenu.choose(reader("6\n"), discardOutput()));
    }

    @Test
    void invalidInputPrintsHintAndKeepsWaiting() throws IOException {
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(captured, true, StandardCharsets.UTF_8);

        List<ExportFormat> selected = ConsoleExportMenu.choose(
                reader("abc\n0\n9\n7\n2\n"), output);

        assertEquals(List.of(ExportFormat.DOCX), selected);
        String text = captured.toString(StandardCharsets.UTF_8);
        assertTrue(text.contains("1. 纯文本 (.txt)"), text);
        assertTrue(text.contains("2. Word 文档 (.docx)"), text);
        assertTrue(text.contains("3. PDF 文档 (.pdf)"), text);
        assertTrue(text.contains("4. HTML 网页 (.html)"), text);
        assertTrue(text.contains("5. Markdown (.md)"), text);
        assertTrue(text.contains("6. 全部导出（上述 5 种格式）"), text);
        assertEquals(4, occurrences(text, "输入无效，请输入 1-6 的数字。"));
    }

    @Test
    void endOfInputFailsWithClearMessage() {
        IOException error = assertThrows(IOException.class,
                () -> ConsoleExportMenu.choose(reader(""), discardOutput()));
        assertEquals("控制台输入已结束，未选择导出格式。", error.getMessage());
    }

    private static BufferedReader reader(String input) {
        return new BufferedReader(new StringReader(input));
    }

    private static PrintStream discardOutput() {
        return new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
    }

    private static int occurrences(String text, String target) {
        int count = 0;
        for (int from = 0; ; ) {
            int index = text.indexOf(target, from);
            if (index < 0) {
                return count;
            }
            count++;
            from = index + target.length();
        }
    }
}
