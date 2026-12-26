import java.nio.charset.StandardCharsets;

/**
 * 具体访问者：把文档导出为 UTF-8 纯文本。
 * 段落直接输出；表格沿用系统约定的轻量竖线格式，因此普通导出结果可以再次作为 TXT 输入。
 */
public class TxtExportVisitor implements DocumentVisitor {
    private final StringBuilder text = new StringBuilder();

    @Override
    public void visit(Paragraph paragraph) {
        text.append(paragraph.getText()).append("\n\n");
    }

    @Override
    public void visit(Table table) {
        appendRow(table.getHeaders());

        text.append("|");
        for (int i = 0; i < table.getHeaders().length; i++) {
            text.append(" --- |");
        }
        text.append("\n");

        for (String[] row : table.getRows()) {
            appendRow(row);
        }
        text.append("\n");
    }

    private void appendRow(String[] cells) {
        text.append("|");
        for (String cell : cells) {
            text.append(" ").append(escapeCell(cell)).append(" |");
        }
        text.append("\n");
    }

    private String escapeCell(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\r\n", "\n")
                .replace('\r', '\n')
                .replace("\\", "\\\\")
                .replace("|", "\\|")
                .replace("\n", "\\n");
    }

    @Override
    public byte[] getResult() {
        return text.toString().strip().getBytes(StandardCharsets.UTF_8);
    }
}
