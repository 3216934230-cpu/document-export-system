import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExportVisitorTest {
    @TempDir
    Path tempDir;

    @Test
    void txtEscapesTableCellsAndCanBeReadAgain() throws IOException {
        Document document = new Document();
        document.addElement(new Paragraph("访问者模式导出测试"));
        document.addElement(new Paragraph("第二段"));
        document.addElement(new Table(
                new String[]{"符号", "换行", "空值"},
                new String[][]{
                        {"a|b", "第一行\n第二行", "c\\d"},
                        {"", "x", "y"}
                }));
        document.addElement(new Paragraph("结束"));

        TxtExportVisitor visitor = new TxtExportVisitor();
        byte[] bytes = export(document, visitor);

        String expected = "访问者模式导出测试\n\n"
                + "第二段\n\n"
                + "| 符号 | 换行 | 空值 |\n"
                + "| --- | --- | --- |\n"
                + "| a\\|b | 第一行\\n第二行 | c\\\\d |\n"
                + "|  | x | y |\n\n"
                + "结束";
        assertEquals(expected, new String(bytes, StandardCharsets.UTF_8));

        Path txtFile = tempDir.resolve("roundtrip.txt");
        Files.write(txtFile, bytes);
        Document reread = DocumentReader.read(txtFile);
        assertEquals(markdown(document), markdown(reread));
    }

    @Test
    void docxContainsRealParagraphsAndStyledTableAndCanBeReadAgain() throws IOException {
        Document document = sampleDocument(false);
        byte[] bytes = export(document, new DocxExportVisitor());

        assertTrue(bytes.length > 1000);
        try (XWPFDocument word = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            assertEquals(3, word.getParagraphs().size());
            String multilineParagraph = word.getParagraphs().get(1).getText();
            assertTrue(multilineParagraph.contains("第一行"), multilineParagraph);
            assertTrue(multilineParagraph.contains("第二行"), multilineParagraph);

            assertEquals(1, word.getTables().size());
            XWPFTable table = word.getTables().get(0);
            assertEquals(3, table.getRows().size());
            assertEquals("角色", table.getRow(0).getCell(0).getText());
            assertEquals("DCE6F1", table.getRow(0).getCell(0).getColor());
            assertTrue(table.getRow(0).getCell(0).getParagraphs().get(0).getRuns().get(0).isBold());
            assertFalse(table.getRow(1).getCell(0).getParagraphs().get(0).getRuns().get(0).isBold());

            String multilineCell = table.getRow(2).getCell(1).getText();
            assertTrue(multilineCell.contains("输出"), multilineCell);
            assertTrue(multilineCell.contains("多行"), multilineCell);
        }

        Path docxFile = tempDir.resolve("roundtrip.docx");
        Files.write(docxFile, bytes);
        Document reread = DocumentReader.read(docxFile);
        assertEquals(markdown(document), markdown(reread));
    }

    @Test
    void pdfContainsChineseParagraphsAndTableAndFallsBackForUnsupportedSymbols() throws IOException {
        Document document = sampleDocument(true);
        document.addElement(new Paragraph("符号 🚀 无法显示时降级为问号，不中断导出。"));
        byte[] bytes = export(document, new PdfExportVisitor());

        assertTrue(bytes.length > 1000);
        try (PDDocument pdf = Loader.loadPDF(bytes)) {
            assertEquals(1, pdf.getNumberOfPages());
            String flatText = new PDFTextStripper().getText(pdf).replaceAll("\\s+", "");
            assertTrue(flatText.contains("访问者模式导出测试"), flatText);
            assertTrue(flatText.contains("第一行"), flatText);
            assertTrue(flatText.contains("第二行"), flatText);
            assertTrue(flatText.contains("角色职责"), flatText);
            assertTrue(flatText.contains("段落输出文本"), flatText);
            assertTrue(flatText.contains("多行|带竖线"), flatText);
            assertTrue(flatText.contains("反斜线"), flatText);
            assertTrue(flatText.contains("结束段落：导出完成。"), flatText);
            assertTrue(flatText.contains("符号?无法显示时降级为问号"), flatText);
        }
    }

    @Test
    void pdfPaginatesParagraphsAndRepeatsTableHeaderOnFollowingPages() throws IOException {
        Document longDocument = new Document();
        for (int i = 1; i <= 32; i++) {
            longDocument.addElement(new Paragraph("第 " + i + " 段：检查多个段落和自动换行后的分页效果。"));
        }
        longDocument.addElement(new Paragraph("长文档结束标记"));

        byte[] longPdfBytes = export(longDocument, new PdfExportVisitor());
        try (PDDocument pdf = Loader.loadPDF(longPdfBytes)) {
            assertTrue(pdf.getNumberOfPages() > 1);
            String flatText = new PDFTextStripper().getText(pdf).replaceAll("\\s+", "");
            assertTrue(flatText.contains("第1段"), flatText);
            assertTrue(flatText.contains("长文档结束标记"), flatText);
        }

        String[][] rows = new String[40][];
        for (int i = 1; i <= rows.length; i++) {
            rows[i - 1] = new String[]{"编号" + i, "数据" + i};
        }
        Document tableDocument = new Document();
        tableDocument.addElement(new Table(new String[]{"编号列", "内容列"}, rows));

        byte[] tablePdfBytes = export(tableDocument, new PdfExportVisitor());
        try (PDDocument pdf = Loader.loadPDF(tablePdfBytes)) {
            assertTrue(pdf.getNumberOfPages() > 1);
            String flatText = new PDFTextStripper().getText(pdf).replaceAll("\\s+", "");
            assertEquals(pdf.getNumberOfPages(), occurrences(flatText, "编号列"));
            assertTrue(flatText.contains("编号1数据1"), flatText);
            assertTrue(flatText.contains("编号40数据40"), flatText);
        }
    }

    private static Document sampleDocument(boolean withUnsupportedSymbol) {
        Document document = new Document();
        document.addElement(new Paragraph("访问者模式导出测试"));
        document.addElement(new Paragraph(
                "第一行\n第二行，中英文混排 with English words，检查自动换行和真正的换行。"));
        document.addElement(new Table(
                new String[]{"角色", "职责"},
                new String[][]{
                        {"段落", "输出文本"},
                        {"表格", "输出\n多行 | 带竖线 \\ 反斜线"}
                }));
        document.addElement(new Paragraph("结束段落：导出完成。"));
        if (withUnsupportedSymbol) {
            document.addElement(new Paragraph("符号 🚀 无法显示时降级为问号，不中断导出。"));
        }
        return document;
    }

    private static byte[] export(Document document, DocumentVisitor visitor) throws IOException {
        document.accept(visitor);
        return visitor.getResult();
    }

    private static String markdown(Document document) throws IOException {
        MarkdownExportVisitor visitor = new MarkdownExportVisitor();
        document.accept(visitor);
        return new String(visitor.getResult(), StandardCharsets.UTF_8);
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
