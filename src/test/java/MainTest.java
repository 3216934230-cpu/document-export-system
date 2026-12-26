import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainTest {
    @TempDir
    Path tempDir;

    @Test
    void oneSelectedFormatWritesOnlyThatFileAndReportsIt() throws IOException {
        for (int i = 0; i < ExportFormat.values().length; i++) {
            ExportFormat format = ExportFormat.values()[i];
            Path caseDir = tempDir.resolve(format.name());
            Path inputDir = caseDir.resolve("input");
            Path resultDir = caseDir.resolve("Result");
            Files.createDirectories(inputDir);
            Files.writeString(inputDir.resolve("notes.txt"), "菜单导出测试\n\n这是正文。",
                    StandardCharsets.UTF_8);
            ByteArrayOutputStream captured = new ByteArrayOutputStream();

            Main.run(inputDir, resultDir, new BufferedReader(
                            new StringReader((i + 1) + "\n")),
                    new PrintStream(captured, true, StandardCharsets.UTF_8));

            String expectedFileName = "notes." + format.getExtension();
            assertEquals(Set.of(expectedFileName), outputNames(resultDir));
            assertTrue(Files.size(resultDir.resolve(expectedFileName)) > 0);
            String consoleText = captured.toString(StandardCharsets.UTF_8);
            assertTrue(consoleText.contains(format.getLabel() + " 文件已保存："), consoleText);
            assertTrue(consoleText.contains("导出完成：共处理 1 个文档，导出 1 个文件。"), consoleText);
        }
    }

    @Test
    void consoleChoiceThreeExportsChinesePdfOnly() throws IOException {
        Path inputDir = tempDir.resolve("pdf-input");
        Path resultDir = tempDir.resolve("pdf-result");
        Files.createDirectories(inputDir);
        Files.writeString(inputDir.resolve("notes.txt"), "PDF 菜单导出测试\n\n中文正文会写入排版结果。",
                StandardCharsets.UTF_8);

        Main.run(inputDir, resultDir, new BufferedReader(new StringReader("3\n")),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));

        assertEquals(Set.of("notes.pdf"), outputNames(resultDir));
        try (PDDocument pdf = Loader.loadPDF(resultDir.resolve("notes.pdf").toFile())) {
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.replaceAll("\\s+", "").contains("PDF菜单导出测试"), text);
            assertTrue(text.replaceAll("\\s+", "").contains("中文正文会写入排版结果"), text);
        }
    }

    @Test
    void optionSixWritesFiveFormatsPerDocument() throws IOException {
        Path inputDir = tempDir.resolve("all-input");
        Path resultDir = tempDir.resolve("all-result");
        Files.createDirectories(inputDir);
        Files.writeString(inputDir.resolve("notes.txt"), "全部格式导出测试\n\n正文。",
                StandardCharsets.UTF_8);
        ByteArrayOutputStream captured = new ByteArrayOutputStream();

        Main.run(inputDir, resultDir, new BufferedReader(new StringReader("6\n")),
                new PrintStream(captured, true, StandardCharsets.UTF_8));

        assertEquals(Set.of("notes.txt", "notes.docx", "notes.pdf", "notes.html", "notes.md"),
                outputNames(resultDir));
        for (String name : outputNames(resultDir)) {
            assertTrue(Files.size(resultDir.resolve(name)) > 0, name);
        }
        try (XWPFDocument word = new XWPFDocument(
                Files.newInputStream(resultDir.resolve("notes.docx")))) {
            assertEquals("全部格式导出测试", word.getParagraphs().get(0).getText());
        }
        String consoleText = captured.toString(StandardCharsets.UTF_8);
        assertTrue(consoleText.contains("导出完成：共处理 1 个文档，导出 5 个文件。"), consoleText);
    }

    private static Set<String> outputNames(Path resultDir) throws IOException {
        try (Stream<Path> files = Files.list(resultDir)) {
            return files.map(path -> path.getFileName().toString())
                    .collect(Collectors.toSet());
        }
    }
}
