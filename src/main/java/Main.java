import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * 程序入口：直接运行进入 Swing 图形界面；加 --console 参数则进入原来的控制台菜单。
 */
public class Main {
    public static void main(String[] args) throws IOException {
        if (args != null && Arrays.asList(args).contains("--console")) {
            runConsole();
            return;
        }
        DocumentExportFrame.launch(Path.of("input"), Path.of("Result"));
    }

    private static void runConsole() throws IOException {
        BufferedReader console = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8));
        run(Path.of("input"), Path.of("Result"), console, System.out);
    }

    /**
     * 原来的控制台流程，保留给 --console 模式和自动测试使用；
     * 具体的读取、访问者调用和写盘由 DocumentExportService 完成。
     */
    static void run(Path inputDir, Path resultDir, BufferedReader console, PrintStream out)
            throws IOException {
        List<Path> inputFiles = DocumentExportService.scanInputDirectory(inputDir);
        if (inputFiles.isEmpty()) {
            throw new IOException("input 目录中没有可处理的 .txt、.docx 或 .pdf 文件："
                    + inputDir.toAbsolutePath().normalize());
        }

        List<ExportFormat> selectedFormats = ConsoleExportMenu.choose(console, out);
        DocumentExportService.ExportResult result =
                DocumentExportService.export(inputFiles, resultDir, selectedFormats);

        Path previousSource = null;
        for (DocumentExportService.ExportedFile exported : result.files()) {
            if (!exported.sourceFile().equals(previousSource)) {
                previousSource = exported.sourceFile();
                out.println("已读取文档：" + exported.sourceFile());
            }
            out.println("  " + exported.format().getLabel() + " 文件已保存："
                    + exported.outputFile());
        }
        out.println("导出完成：共处理 " + result.inputCount() + " 个文档，导出 "
                + result.exportedFileCount() + " 个文件。");
    }
}
