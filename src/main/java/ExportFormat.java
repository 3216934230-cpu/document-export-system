import java.util.function.Supplier;

/**
 * 系统支持的导出格式：把“格式名称、文件扩展名、对应的访问者”放在一起管理。
 * 新增一种导出格式时，只需要增加一个访问者和这里的一项。
 */
public enum ExportFormat {
    TXT("纯文本", "txt", TxtExportVisitor::new),
    DOCX("Word 文档", "docx", DocxExportVisitor::new),
    PDF("PDF 文档", "pdf", PdfExportVisitor::new),
    HTML("HTML 网页", "html", HtmlExportVisitor::new),
    MARKDOWN("Markdown", "md", MarkdownExportVisitor::new);

    private final String label;
    private final String extension;
    private final Supplier<DocumentVisitor> visitorFactory;

    ExportFormat(String label, String extension, Supplier<DocumentVisitor> visitorFactory) {
        this.label = label;
        this.extension = extension;
        this.visitorFactory = visitorFactory;
    }

    public String getLabel() {
        return label;
    }

    public String getExtension() {
        return extension;
    }

    public DocumentVisitor newVisitor() {
        return visitorFactory.get();
    }
}
