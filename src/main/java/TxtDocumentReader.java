import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 从 UTF-8 文本文件读取内容，并组装成文档对象结构。
 * 每个非空行是一个段落；连续以 | 开头的行组成一张表格。
 */
public final class TxtDocumentReader {
    private static final Pattern SEPARATOR_CELL = Pattern.compile(":?-{3,}:?");

    private TxtDocumentReader() {
    }

    public static Document read(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IOException("找不到输入文档：" + file.toAbsolutePath().normalize());
        }

        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        if (!lines.isEmpty()) {
            lines.set(0, stripBom(lines.get(0)));
        }

        Document document = new Document();
        List<String> tableLines = new ArrayList<>();
        int tableStartLine = 0;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).strip();
            int lineNumber = i + 1;
            if (line.startsWith("|")) {
                if (tableLines.isEmpty()) {
                    tableStartLine = lineNumber;
                }
                tableLines.add(line);
            } else {
                if (!tableLines.isEmpty()) {
                    addTable(document, tableLines, tableStartLine);
                    tableLines.clear();
                }
                if (!line.isEmpty()) {
                    document.addElement(new Paragraph(line));
                }
            }
        }
        if (!tableLines.isEmpty()) {
            addTable(document, tableLines, tableStartLine);
        }
        return document;
    }

    private static String stripBom(String line) {
        return !line.isEmpty() && line.charAt(0) == '\uFEFF' ? line.substring(1) : line;
    }

    private static void addTable(Document document, List<String> lines, int startLine) {
        if (lines.size() < 3) {
            throw new IllegalArgumentException("第 " + startLine + " 行：表格需要表头、分隔行和至少一行数据");
        }

        String[] headers = parseRow(lines.get(0), startLine).toArray(new String[0]);
        List<String> separator = parseRow(lines.get(1), startLine + 1);
        boolean validSeparator = separator.size() == headers.length
                && separator.stream().allMatch(cell -> SEPARATOR_CELL.matcher(cell).matches());
        if (!validSeparator) {
            throw new IllegalArgumentException("第 " + (startLine + 1) + " 行：分隔行应为 " + separatorExample(headers.length));
        }

        String[][] rows = new String[lines.size() - 2][];
        for (int i = 2; i < lines.size(); i++) {
            List<String> cells = parseRow(lines.get(i), startLine + i);
            if (cells.size() != headers.length) {
                throw new IllegalArgumentException("第 " + (startLine + i) + " 行：该行有 "
                        + cells.size() + " 列，表头有 " + headers.length + " 列");
            }
            rows[i - 2] = cells.toArray(new String[0]);
        }
        document.addElement(new Table(headers, rows));
    }

    private static String separatorExample(int columns) {
        return "|" + " --- |".repeat(columns);
    }

    private static List<String> parseRow(String line, int lineNumber) {
        if (line.length() < 2 || !line.endsWith("|") || isEscaped(line, line.length() - 1)) {
            throw new IllegalArgumentException("第 " + lineNumber + " 行：表格行必须以 | 开头和结尾");
        }

        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        int end = line.length() - 1;
        for (int i = 1; i < end; i++) {
            char ch = line.charAt(i);
            if (ch == '\\' && i + 1 < end) {
                char escaped = line.charAt(i + 1);
                if (escaped == '|' || escaped == '\\') {
                    cell.append(escaped);
                    i++;
                } else if (escaped == 'n') {
                    cell.append('\n');
                    i++;
                } else {
                    cell.append(ch);
                }
            } else if (ch == '|') {
                cells.add(cell.toString().strip());
                cell.setLength(0);
            } else {
                cell.append(ch);
            }
        }
        cells.add(cell.toString().strip());
        return cells;
    }

    private static boolean isEscaped(String line, int index) {
        int backslashes = 0;
        for (int i = index - 1; i >= 0 && line.charAt(i) == '\\'; i--) {
            backslashes++;
        }
        return backslashes % 2 == 1;
    }
}
