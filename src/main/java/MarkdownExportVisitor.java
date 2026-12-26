import java.nio.charset.StandardCharsets;

/**
 * 具体访问者：把文档元素导出为 Markdown 文本。
 */
public class MarkdownExportVisitor implements DocumentVisitor {
    private final StringBuilder markdown = new StringBuilder();

    @Override
    public void visit(Paragraph paragraph) {
        markdown.append(paragraph.getText()).append("\n\n");
    }

    @Override
    public void visit(Table table) {
        appendRow(table.getHeaders());

        markdown.append("|");
        for (int i = 0; i < table.getHeaders().length; i++) {
            markdown.append(" --- |");
        }
        markdown.append("\n");

        for (String[] row : table.getRows()) {
            appendRow(row);
        }
        markdown.append("\n");
    }

    private void appendRow(String[] cells) {
        markdown.append("|");
        for (String cell : cells) {
            markdown.append(" ").append(escapeCell(cell)).append(" |");
        }
        markdown.append("\n");
    }

    private String escapeCell(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\\", "\\\\")
                .replace("|", "\\|")
                .replace("\r\n", "<br>")
                .replace("\n", "<br>")
                .replace("\r", "<br>");
    }

    public byte[] getResult() {
        return markdown.toString().trim().getBytes(StandardCharsets.UTF_8);
    }
}
