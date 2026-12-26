import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * 具体访问者：把文档导出为真正的 Word .docx 文件。
 * 段落、表头和数据行都由访问者生成，文档元素本身不依赖 POI。
 */
public class DocxExportVisitor implements DocumentVisitor {
    private static final String HEADER_FILL = "DCE6F1";
    private static final String BORDER_COLOR = "8C9BAB";

    private final XWPFDocument wordDocument = new XWPFDocument();

    @Override
    public void visit(Paragraph paragraph) {
        XWPFParagraph wordParagraph = wordDocument.createParagraph();
        XWPFRun run = wordParagraph.createRun();
        run.setFontSize(11);
        writeText(run, paragraph.getText());
    }

    @Override
    public void visit(Table table) {
        String[] headers = table.getHeaders();
        String[][] rows = table.getRows();
        XWPFTable wordTable = wordDocument.createTable(rows.length + 1, headers.length);
        wordTable.setCellMargins(80, 110, 80, 110);
        setBorders(wordTable);

        fillRow(wordTable.getRow(0), headers, true);
        for (int i = 0; i < rows.length; i++) {
            fillRow(wordTable.getRow(i + 1), rows[i], false);
        }
    }

    private static void setBorders(XWPFTable table) {
        XWPFTable.XWPFBorderType single = XWPFTable.XWPFBorderType.SINGLE;
        table.setTopBorder(single, 4, 0, BORDER_COLOR);
        table.setBottomBorder(single, 4, 0, BORDER_COLOR);
        table.setLeftBorder(single, 4, 0, BORDER_COLOR);
        table.setRightBorder(single, 4, 0, BORDER_COLOR);
        table.setInsideHBorder(single, 4, 0, BORDER_COLOR);
        table.setInsideVBorder(single, 4, 0, BORDER_COLOR);
    }

    private static void fillRow(XWPFTableRow row, String[] values, boolean header) {
        for (int i = 0; i < values.length; i++) {
            XWPFTableCell cell = row.getCell(i);
            if (cell == null) {
                continue;
            }
            if (header) {
                cell.setColor(HEADER_FILL);
            }

            XWPFParagraph paragraph = cell.getParagraphs().get(0);
            XWPFRun run = paragraph.createRun();
            run.setBold(header);
            run.setFontSize(10);
            writeText(run, values[i]);
        }
    }

    /**
     * 把文本写入一个 Word run；文本内部的换行用真正的 Word 换行表示。
     */
    private static void writeText(XWPFRun run, String text) {
        String normalized = text == null ? "" : text.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            run.setText(lines[i]);
            if (i < lines.length - 1) {
                run.addBreak();
            }
        }
    }

    @Override
    public byte[] getResult() throws IOException {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream();
             XWPFDocument document = wordDocument) {
            document.write(output);
            return output.toByteArray();
        }
    }
}
