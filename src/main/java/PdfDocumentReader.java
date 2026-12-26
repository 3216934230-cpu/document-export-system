import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;
import java.nio.file.Path;

/**
 * 从可复制文字的 PDF 中提取文本，每个非空文本行作为一个段落。
 * PDF 本身不保存段落、表格等语义，因此这里不尝试还原表格。
 */
public final class PdfDocumentReader {
    private PdfDocumentReader() {
    }

    public static Document read(Path file) throws IOException {
        String text;
        try (PDDocument pdfDocument = Loader.loadPDF(file.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            stripper.setLineSeparator("\n");
            text = stripper.getText(pdfDocument);
        } catch (IOException | RuntimeException e) {
            throw new IOException("读取 PDF 失败：请确认文件未加密且是有效的 PDF（"
                    + file.getFileName() + "）", e);
        }

        Document document = new Document();
        boolean hasText = false;
        for (String line : text.split("\\R")) {
            String value = line.strip();
            if (!value.isEmpty()) {
                document.addElement(new Paragraph(value));
                hasText = true;
            }
        }
        if (!hasText) {
            throw new IOException("未能从 PDF 中提取出文字，可能是扫描件或纯图片 PDF，"
                    + "本系统暂不支持 OCR（" + file.getFileName() + "）");
        }
        return document;
    }
}
