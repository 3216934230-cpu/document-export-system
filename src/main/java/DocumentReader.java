import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * 输入入口：根据扩展名选择 TXT、DOCX 或 PDF 读取器，
 * 把不同来源的内容统一转换为相同的 Document 对象结构。
 */
public final class DocumentReader {
    private DocumentReader() {
    }

    public static Document read(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IOException("找不到输入文档：" + file.toAbsolutePath().normalize());
        }

        String fileName = file.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String extension = dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        return switch (extension) {
            case "txt" -> TxtDocumentReader.read(file);
            case "docx" -> DocxDocumentReader.read(file);
            case "pdf" -> PdfDocumentReader.read(file);
            default -> throw new IllegalArgumentException(
                    "不支持的输入格式：" + fileName + "；仅支持 .txt、.docx、.pdf");
        };
    }
}
