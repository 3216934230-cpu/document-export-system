import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 从 Word .docx 文档读取顶层段落和表格，并组装成文档对象结构。
 */
public final class DocxDocumentReader {
    private DocxDocumentReader() {
    }

    public static Document read(Path file) throws IOException {
        try (InputStream input = Files.newInputStream(file);
             XWPFDocument wordDocument = new XWPFDocument(input)) {
            Document document = new Document();
            for (IBodyElement element : wordDocument.getBodyElements()) {
                if (element instanceof XWPFParagraph paragraph) {
                    String text = paragraph.getText();
                    if (text != null && !text.isBlank()) {
                        document.addElement(new Paragraph(text.strip()));
                    }
                } else if (element instanceof XWPFTable table) {
                    addTable(document, table);
                }
            }
            return document;
        } catch (IOException | RuntimeException e) {
            throw new IOException("读取 DOCX 失败：请确认文件是有效的 Word .docx 文档（"
                    + file.getFileName() + "）", e);
        }
    }

    private static void addTable(Document document, XWPFTable table) {
        List<XWPFTableRow> wordRows = table.getRows();
        if (wordRows.isEmpty()) {
            return;
        }

        // 合并单元格会造成各行的单元格数量不同，这里按最宽的一行统一列数。
        int columns = 0;
        for (XWPFTableRow row : wordRows) {
            columns = Math.max(columns, row.getTableCells().size());
        }
        if (columns == 0) {
            return;
        }

        String[] headers = readRow(wordRows.get(0), columns);
        String[][] rows = new String[wordRows.size() - 1][];
        for (int i = 1; i < wordRows.size(); i++) {
            rows[i - 1] = readRow(wordRows.get(i), columns);
        }
        document.addElement(new Table(headers, rows));
    }

    private static String[] readRow(XWPFTableRow row, int columns) {
        List<XWPFTableCell> cells = row.getTableCells();
        String[] values = new String[columns];
        for (int i = 0; i < columns; i++) {
            if (i < cells.size()) {
                String text = cells.get(i).getText();
                values[i] = text == null ? "" : text.replace("\r\n", "\n").replace('\r', '\n').strip();
            } else {
                values[i] = "";
            }
        }
        return values;
    }
}
