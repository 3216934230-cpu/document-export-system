import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocumentReaderTest {
    @TempDir
    Path tempDir;

    @Test
    void txtStillReadsParagraphsAndTable() throws IOException {
        Path file = tempDir.resolve("NOTES.TXT");
        Files.writeString(file, "\uFEFF标题\r\n\r\n"
                + "| 列一 | 列二 |\r\n"
                + "| :--- | ---: |\r\n"
                + "| A\\|B | C\\\\D |\r\n", StandardCharsets.UTF_8);

        Document document = DocumentReader.read(file);

        assertEquals("标题\n\n"
                + "| 列一 | 列二 |\n"
                + "| --- | --- |\n"
                + "| A\\|B | C\\\\D |", markdown(document));
    }

    @Test
    void docxReadsParagraphsAndTableInOriginalOrder() throws IOException {
        Path file = tempDir.resolve("sample.docx");
        try (XWPFDocument word = new XWPFDocument()) {
            word.createParagraph().createRun().setText("第一段");
            XWPFTable table = word.createTable(2, 3);
            String[][] values = {
                    {"列一", "列二", "列三"},
                    {"A", "B", "C"}
            };
            for (int row = 0; row < values.length; row++) {
                for (int column = 0; column < values[row].length; column++) {
                    table.getRow(row).getCell(column).setText(values[row][column]);
                }
            }
            word.createParagraph().createRun().setText("最后一段");
            try (OutputStream output = Files.newOutputStream(file)) {
                word.write(output);
            }
        }

        Document document = DocumentReader.read(file);

        assertEquals("第一段\n\n"
                + "| 列一 | 列二 | 列三 |\n"
                + "| --- | --- | --- |\n"
                + "| A | B | C |\n\n"
                + "最后一段", markdown(document));
    }

    @Test
    void pdfExtractsEachNonEmptyTextLineAsParagraph() throws IOException {
        Path file = tempDir.resolve("sample.pdf");
        try (PDDocument pdf = new PDDocument()) {
            PDPage page = new PDPage();
            pdf.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(pdf, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(72, 720);
                content.showText("Visitor Pattern");
                content.newLineAtOffset(0, -18);
                content.showText("Exports to HTML and Markdown.");
                content.endText();
            }
            pdf.save(file.toFile());
        }

        Document document = DocumentReader.read(file);

        assertEquals("Visitor Pattern\n\nExports to HTML and Markdown.", markdown(document));
    }

    @Test
    void blankPdfGivesClearMessage() throws IOException {
        Path file = tempDir.resolve("blank.pdf");
        try (PDDocument pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.save(file.toFile());
        }

        IOException error = assertThrows(IOException.class, () -> DocumentReader.read(file));

        assertTrue(error.getMessage().contains("OCR"));
    }

    @Test
    void unsupportedOrMissingFileIsRejected() throws IOException {
        Path markdown = tempDir.resolve("notes.md");
        Files.writeString(markdown, "# 标题", StandardCharsets.UTF_8);

        IllegalArgumentException unsupported = assertThrows(
                IllegalArgumentException.class, () -> DocumentReader.read(markdown));
        assertTrue(unsupported.getMessage().contains(".txt、.docx、.pdf"));

        IOException missing = assertThrows(
                IOException.class, () -> DocumentReader.read(tempDir.resolve("missing.pdf")));
        assertTrue(missing.getMessage().contains("找不到输入文档"));
    }

    private static String markdown(Document document) throws IOException {
        MarkdownExportVisitor visitor = new MarkdownExportVisitor();
        document.accept(visitor);
        return new String(visitor.getResult(), StandardCharsets.UTF_8);
    }
}
