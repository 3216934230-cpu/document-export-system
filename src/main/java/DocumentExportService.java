import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * 文档导出的公共业务入口：控制台界面和 Swing 界面都只负责收集选择，
 * 扫描文件、读取文档、调用访问者、写出结果都交给这个服务完成。
 */
public final class DocumentExportService {
    private DocumentExportService() {
    }

    /**
     * 扫描目录第一层支持的输入文档，按文件名排序；不递归子目录。
     * 目录不存在时抛出 IOException；目录为空时返回空列表。
     */
    public static List<Path> scanInputDirectory(Path inputDir) throws IOException {
        Objects.requireNonNull(inputDir, "inputDir");
        if (!Files.isDirectory(inputDir)) {
            throw new IOException("找不到输入目录：" + inputDir.toAbsolutePath().normalize());
        }
        try (Stream<Path> files = Files.list(inputDir)) {
            return files
                    .filter(Files::isRegularFile)
                    .filter(path -> !path.getFileName().toString().startsWith("~$"))
                    .filter(DocumentExportService::isSupportedInput)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
        }
    }

    public static boolean isSupportedInput(Path file) {
        if (file == null || file.getFileName() == null) {
            return false;
        }
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".txt") || name.endsWith(".docx") || name.endsWith(".pdf");
    }

    /**
     * 读取全部输入并在内存中生成所选格式，全部成功后才写入输出目录，避免只写出半批文件。
     * 返回本次实际生成的文件列表，供界面显示结果。
     */
    public static ExportResult export(List<Path> inputFiles, Path outputDir,
                                      List<ExportFormat> selectedFormats) throws IOException {
        Objects.requireNonNull(inputFiles, "inputFiles");
        Objects.requireNonNull(outputDir, "outputDir");
        Objects.requireNonNull(selectedFormats, "selectedFormats");
        if (inputFiles.isEmpty()) {
            throw new IllegalArgumentException("请先添加至少一个待导出的文档。");
        }
        if (selectedFormats.isEmpty()) {
            throw new IllegalArgumentException("请至少选择一种导出格式。");
        }

        // 保持选择顺序并去重，避免界面上重复的格式导致同一个文件被生成两次。
        Set<ExportFormat> formats = new LinkedHashSet<>();
        for (ExportFormat format : selectedFormats) {
            if (format == null) {
                throw new IllegalArgumentException("导出格式不能为空。");
            }
            formats.add(format);
        }

        Path resultDir = outputDir.toAbsolutePath().normalize();
        if (Files.exists(resultDir) && !Files.isDirectory(resultDir)) {
            throw new IOException("输出位置不是文件夹：" + resultDir);
        }

        List<Path> inputs = new ArrayList<>();
        Set<Path> seen = new LinkedHashSet<>();
        for (Path inputFile : inputFiles) {
            if (inputFile == null) {
                throw new IllegalArgumentException("输入文档不能为空。");
            }
            Path normalized = inputFile.toAbsolutePath().normalize();
            if (!seen.add(normalized)) {
                continue;
            }
            if (!Files.isRegularFile(normalized)) {
                throw new IOException("找不到输入文档：" + normalized);
            }
            if (!isSupportedInput(normalized)) {
                throw new IllegalArgumentException("不支持的输入格式：" + normalized.getFileName()
                        + "；仅支持 .txt、.docx、.pdf");
            }
            inputs.add(normalized);
        }
        checkUniqueBaseNames(inputs);

        // 先检查输出位置：若会把同名输入文档覆盖（例如输入、输出选同一个文件夹并导出 TXT），直接拒绝。
        for (Path inputFile : inputs) {
            for (ExportFormat format : formats) {
                Path outputFile = outputFileFor(resultDir, inputFile, format);
                if (sameFile(outputFile, inputFile)) {
                    throw new IllegalArgumentException("输出文件会覆盖输入文档：" + outputFile
                            + "。请更换输出目录或取消该格式。");
                }
            }
        }

        // 第一阶段：全部读取、全部生成，只放在内存里，不写盘。
        Map<Path, Document> loadedDocuments = new LinkedHashMap<>();
        for (Path inputFile : inputs) {
            loadedDocuments.put(inputFile, DocumentReader.read(inputFile));
        }

        Map<Path, byte[]> outputs = new LinkedHashMap<>();
        List<ExportedFile> exportedFiles = new ArrayList<>();
        for (Map.Entry<Path, Document> entry : loadedDocuments.entrySet()) {
            for (ExportFormat format : formats) {
                // 每次导出都使用新的访问者实例，避免上一次导出的内容残留。
                DocumentVisitor visitor = format.newVisitor();
                entry.getValue().accept(visitor);
                Path outputFile = outputFileFor(resultDir, entry.getKey(), format);
                if (outputs.putIfAbsent(outputFile, visitor.getResult()) != null) {
                    throw new IllegalStateException("输出文件名冲突：" + outputFile);
                }
                exportedFiles.add(new ExportedFile(entry.getKey(), format, outputFile));
            }
        }

        // 第二阶段：全部成功后才统一写盘。
        Files.createDirectories(resultDir);
        for (Map.Entry<Path, byte[]> entry : outputs.entrySet()) {
            Files.write(entry.getKey(), entry.getValue());
        }
        return new ExportResult(loadedDocuments.size(), exportedFiles);
    }

    private static Path outputFileFor(Path resultDir, Path inputFile, ExportFormat format) {
        return resultDir.resolve(baseName(inputFile) + "." + format.getExtension()).normalize();
    }

    private static String baseName(Path file) {
        String name = file.getFileName().toString();
        return name.substring(0, name.lastIndexOf('.'));
    }

    private static void checkUniqueBaseNames(List<Path> inputFiles) {
        Map<String, Path> usedBaseNames = new HashMap<>();
        for (Path inputFile : inputFiles) {
            String key = baseName(inputFile).toLowerCase(Locale.ROOT);
            Path previous = usedBaseNames.putIfAbsent(key, inputFile);
            if (previous != null) {
                throw new IllegalArgumentException("输入文件去掉扩展名后重名：" + previous.getFileName()
                        + " 和 " + inputFile.getFileName() + "。请改名，以免输出文件互相覆盖。");
            }
        }
    }

    private static boolean sameFile(Path first, Path second) {
        return first.toAbsolutePath().normalize().toString()
                .equalsIgnoreCase(second.toAbsolutePath().normalize().toString());
    }

    /** 一个实际写出的文件：来自哪个输入、使用哪种格式、保存到哪里。 */
    public record ExportedFile(Path sourceFile, ExportFormat format, Path outputFile) {
    }

    /** 一次导出的结果；文件列表不可修改。 */
    public record ExportResult(int inputCount, List<ExportedFile> files) {
        public ExportResult {
            if (inputCount < 0) {
                throw new IllegalArgumentException("inputCount must not be negative");
            }
            files = List.copyOf(files);
        }

        public int exportedFileCount() {
            return files.size();
        }
    }
}
