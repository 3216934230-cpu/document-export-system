import java.nio.charset.StandardCharsets;

/**
 * 具体访问者：把文档元素导出为独立的 HTML 页面。
 */
public class HtmlExportVisitor implements DocumentVisitor {
    private final StringBuilder html = new StringBuilder();

    @Override
    public void visit(Paragraph paragraph) {
        html.append("  <p>").append(escapeHtml(paragraph.getText())).append("</p>\n");
    }

    @Override
    public void visit(Table table) {
        html.append("  <table>\n");
        html.append("    <thead>\n      <tr>");
        for (String header : table.getHeaders()) {
            html.append("<th>").append(escapeHtml(header)).append("</th>");
        }
        html.append("</tr>\n    </thead>\n    <tbody>\n");

        for (String[] row : table.getRows()) {
            html.append("      <tr>");
            for (String cell : row) {
                html.append("<td>").append(escapeHtml(cell)).append("</td>");
            }
            html.append("</tr>\n");
        }
        html.append("    </tbody>\n  </table>\n");
    }

    public byte[] getResult() {
        StringBuilder page = new StringBuilder();
        page.append("<!DOCTYPE html>\n");
        page.append("<html lang=\"zh-CN\">\n");
        page.append("<head>\n");
        page.append("  <meta charset=\"UTF-8\">\n");
        page.append("  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n");
        page.append("  <title>文档导出结果</title>\n");
        page.append("  <style>\n");
        page.append("    body { max-width: 880px; margin: 40px auto; padding: 0 24px; color: #222; line-height: 1.8; font-family: \"Microsoft YaHei\", sans-serif; }\n");
        page.append("    table { width: 100%; border-collapse: collapse; margin: 20px 0; }\n");
        page.append("    th, td { border: 1px solid #999; padding: 8px 12px; text-align: left; }\n");
        page.append("    th { background-color: #f2f2f2; }\n");
        page.append("  </style>\n");
        page.append("</head>\n");
        page.append("<body>\n");
        page.append("<article>\n");
        page.append(html);
        page.append("</article>\n");
        page.append("</body>\n");
        page.append("</html>\n");
        return page.toString().getBytes(StandardCharsets.UTF_8);
    }

    private String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
