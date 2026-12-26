import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 具体访问者：把文档排版成 A4 PDF。
 * 段落按页面宽度换行，表格自动分页并在新页重复表头；中文字体默认使用 Windows 自带的黑体。
 */
public class PdfExportVisitor implements DocumentVisitor {
    /** 可用 -Ddocument.export.pdf.font=字体文件路径 指定其他中文 TrueType (.ttf) 字体。 */
    private static final String FONT_PROPERTY = "document.export.pdf.font";

    private final List<PdfBlock> blocks = new ArrayList<>();

    @Override
    public void visit(Paragraph paragraph) {
        blocks.add(new ParagraphBlock(paragraph.getText()));
    }

    @Override
    public void visit(Table table) {
        String[] headers = table.getHeaders().clone();
        String[][] sourceRows = table.getRows();
        String[][] rows = new String[sourceRows.length][];
        for (int i = 0; i < sourceRows.length; i++) {
            rows[i] = sourceRows[i].clone();
        }
        blocks.add(new TableBlock(headers, rows));
    }

    @Override
    public byte[] getResult() throws IOException {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Path fontPath = findFontPath();
            PDType0Font font;
            try (InputStream input = Files.newInputStream(fontPath)) {
                // embedSubset=true：只嵌入实际用到的字形，避免把整套中文字体塞进 PDF。
                font = PDType0Font.load(document, input, true);
            } catch (IOException | RuntimeException e) {
                throw new IOException("无法加载 PDF 中文字体 " + fontPath + "：" + e.getMessage(), e);
            }

            PdfRenderer renderer = new PdfRenderer(document, font);
            try {
                renderer.render(blocks);
            } finally {
                renderer.close();
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    private static Path findFontPath() throws IOException {
        String configured = System.getProperty(FONT_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            Path path = Path.of(configured.trim());
            if (!Files.isRegularFile(path)) {
                throw new IOException("指定的 PDF 中文字体文件不存在：" + path);
            }
            return path;
        }

        String windowsDir = System.getenv("WINDIR");
        if (windowsDir == null || windowsDir.isBlank()) {
            windowsDir = "C:\\Windows";
        }
        Path fontsDir = Path.of(windowsDir, "Fonts");
        for (String name : List.of("simhei.ttf", "simfang.ttf", "simkai.ttf", "Deng.ttf")) {
            Path candidate = fontsDir.resolve(name);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }

        throw new IOException("未找到 PDF 中文字体。需要 Windows 自带的 simhei.ttf 等 TrueType 中文字体，"
                + "或通过 -D" + FONT_PROPERTY + "=字体文件路径 指定一个中文 .ttf 字体。");
    }

    private sealed interface PdfBlock permits ParagraphBlock, TableBlock {
    }

    private record ParagraphBlock(String text) implements PdfBlock {
    }

    private record TableBlock(String[] headers, String[][] rows) implements PdfBlock {
    }

    /**
     * 单次导出使用的排版器。坐标以每页左上角为起点，cursorY 表示下一段内容的上边界。
     */
    private static final class PdfRenderer {
        private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
        private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
        private static final float MARGIN = 50f;
        private static final float CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN;

        private static final float BODY_SIZE = 11f;
        private static final float BODY_LEADING = 18f;
        private static final float PARAGRAPH_GAP = 8f;

        private static final float TABLE_SIZE = 10f;
        private static final float TABLE_LEADING = 15f;
        private static final float CELL_PADDING_X = 6f;
        private static final float CELL_PADDING_Y = 5f;
        private static final float TABLE_GAP = 10f;

        private static final float[] TEXT_COLOR = {0.12f, 0.15f, 0.19f};
        private static final float[] HEADER_FILL = {0.86f, 0.90f, 0.94f};
        private static final float[] GRID_COLOR = {0.55f, 0.62f, 0.69f};

        private final PDDocument document;
        private final PDType0Font font;
        private final Map<Integer, Boolean> glyphCache = new HashMap<>();
        private PDPageContentStream content;
        private float cursorY = PAGE_HEIGHT - MARGIN;

        private PdfRenderer(PDDocument document, PDType0Font font) {
            this.document = document;
            this.font = font;
        }

        private void render(List<PdfBlock> blocks) throws IOException {
            newPage();
            for (PdfBlock block : blocks) {
                if (block instanceof ParagraphBlock paragraph) {
                    renderParagraph(paragraph.text());
                } else if (block instanceof TableBlock table) {
                    renderTable(table);
                }
            }
        }

        private void newPage() throws IOException {
            if (content != null) {
                content.close();
            }
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            content = new PDPageContentStream(document, page);
            cursorY = PAGE_HEIGHT - MARGIN;
        }

        private void close() throws IOException {
            if (content != null) {
                content.close();
                content = null;
            }
        }

        private void renderParagraph(String rawText) throws IOException {
            List<String> lines = wrapText(rawText, CONTENT_WIDTH, BODY_SIZE);
            for (String line : lines) {
                if (cursorY - BODY_LEADING < MARGIN) {
                    newPage();
                }
                if (!line.isEmpty()) {
                    writeLine(line, MARGIN, cursorY - BODY_SIZE, BODY_SIZE);
                }
                cursorY -= BODY_LEADING;
            }
            cursorY -= PARAGRAPH_GAP;
        }

        private void renderTable(TableBlock table) throws IOException {
            String[] headers = table.headers();
            int columns = headers.length;
            if (columns == 0) {
                throw new IOException("无法导出空表头的表格。");
            }
            float columnWidth = CONTENT_WIDTH / columns;
            List<List<String>> headerCells = wrapCells(headers, columnWidth, TABLE_SIZE);

            // 表头可能刚好在当前页底部放不下，先为它和至少一行数据预留空间。
            if (cursorY - MARGIN < headerHeight(headerCells) + CELL_PADDING_Y * 2 + TABLE_LEADING) {
                newPage();
            }
            drawHeader(headerCells, columnWidth);

            for (String[] row : table.rows()) {
                if (row.length != columns) {
                    throw new IOException("无法导出列数与表头不一致的表格。");
                }
                drawDataRow(wrapCells(row, columnWidth, TABLE_SIZE), columnWidth, headerCells);
            }
            cursorY -= TABLE_GAP;
        }

        private void drawHeader(List<List<String>> headerCells, float columnWidth) throws IOException {
            int totalLines = maxLines(headerCells);
            int startLine = 0;
            while (startLine < totalLines) {
                int fit = linesThatFit(0);
                if (fit < 1) {
                    newPage();
                    fit = linesThatFit(0);
                    if (fit < 1) {
                        throw new IOException("PDF 表格表头过长，当前页面无法排版。");
                    }
                }
                int lineCount = Math.min(fit, totalLines - startLine);
                drawRowSegment(headerCells, columnWidth, true, startLine, lineCount);
                startLine += lineCount;
                if (startLine < totalLines) {
                    newPage();
                }
            }
        }

        private void drawDataRow(List<List<String>> cellLines, float columnWidth,
                                 List<List<String>> headerCells) throws IOException {
            int totalLines = maxLines(cellLines);
            int startLine = 0;
            while (startLine < totalLines) {
                int fit = linesThatFit(CELL_PADDING_Y * 2);
                if (fit < 1) {
                    newPage();
                    drawHeader(headerCells, columnWidth);
                    fit = linesThatFit(CELL_PADDING_Y * 2);
                    if (fit < 1) {
                        throw new IOException("PDF 表格表头过长，当前页面无法容纳数据行。");
                    }
                }
                int lineCount = Math.min(fit, totalLines - startLine);
                drawRowSegment(cellLines, columnWidth, false, startLine, lineCount);
                startLine += lineCount;
                if (startLine < totalLines) {
                    newPage();
                    drawHeader(headerCells, columnWidth);
                }
            }
        }

        private int linesThatFit(float extraHeight) {
            float available = cursorY - MARGIN - extraHeight;
            return (int) Math.floor(available / TABLE_LEADING);
        }

        private float headerHeight(List<List<String>> headerCells) {
            return maxLines(headerCells) * TABLE_LEADING + CELL_PADDING_Y * 2;
        }

        private void drawRowSegment(List<List<String>> cellLines, float columnWidth, boolean header,
                                    int startLine, int lineCount) throws IOException {
            float rowHeight = lineCount * TABLE_LEADING + CELL_PADDING_Y * 2;
            float rowTop = cursorY;
            float rowBottom = rowTop - rowHeight;
            int columns = cellLines.size();

            if (header) {
                content.setNonStrokingColor(HEADER_FILL[0], HEADER_FILL[1], HEADER_FILL[2]);
                content.addRect(MARGIN, rowBottom, CONTENT_WIDTH, rowHeight);
                content.fill();
            }

            content.setStrokingColor(GRID_COLOR[0], GRID_COLOR[1], GRID_COLOR[2]);
            content.setLineWidth(0.5f);
            for (int column = 0; column <= columns; column++) {
                float x = MARGIN + column * columnWidth;
                content.moveTo(x, rowTop);
                content.lineTo(x, rowBottom);
                content.stroke();
            }
            content.addRect(MARGIN, rowBottom, CONTENT_WIDTH, rowHeight);
            content.stroke();

            content.setNonStrokingColor(TEXT_COLOR[0], TEXT_COLOR[1], TEXT_COLOR[2]);
            for (int column = 0; column < columns; column++) {
                List<String> lines = cellLines.get(column);
                for (int lineOffset = 0; lineOffset < lineCount; lineOffset++) {
                    int lineIndex = startLine + lineOffset;
                    if (lineIndex >= lines.size() || lines.get(lineIndex).isEmpty()) {
                        continue;
                    }
                    float baseline = rowTop - CELL_PADDING_Y - TABLE_SIZE + 1f - lineOffset * TABLE_LEADING;
                    float x = MARGIN + column * columnWidth + CELL_PADDING_X;
                    writeLine(lines.get(lineIndex), x, baseline, TABLE_SIZE);
                }
            }
            cursorY = rowBottom;
        }

        private void writeLine(String line, float x, float baseline, float fontSize) throws IOException {
            content.beginText();
            content.setFont(font, fontSize);
            content.newLineAtOffset(x, baseline);
            content.showText(line);
            content.endText();
        }

        private List<List<String>> wrapCells(String[] cells, float columnWidth, float fontSize)
                throws IOException {
            float maxWidth = columnWidth - 2 * CELL_PADDING_X;
            List<List<String>> wrapped = new ArrayList<>();
            for (String cell : cells) {
                wrapped.add(wrapText(cell, maxWidth, fontSize));
            }
            return wrapped;
        }

        private static int maxLines(List<List<String>> wrappedCells) {
            int max = 1;
            for (List<String> lines : wrappedCells) {
                max = Math.max(max, lines.size());
            }
            return max;
        }

        /**
         * 规范空白字符并替换字体不含的字形，避免 showText 中途抛错。
         */
        private String sanitize(String raw) throws IOException {
            if (raw == null) {
                return "";
            }
            String normalized = raw.replace("\r\n", "\n").replace('\r', '\n');
            StringBuilder result = new StringBuilder();
            for (int offset = 0; offset < normalized.length(); ) {
                int codePoint = normalized.codePointAt(offset);
                offset += Character.charCount(codePoint);
                if (codePoint == '\n') {
                    result.append('\n');
                } else if (codePoint == '\t' || codePoint == '\u00A0'
                        || Character.isWhitespace(codePoint)) {
                    result.append(' ');
                } else if (codePoint == '\u200D' || codePoint == '\uFE0E' || codePoint == '\uFE0F') {
                    // 零宽连接符和变体选择符不单独占位。
                } else if (canEncode(codePoint)) {
                    result.appendCodePoint(codePoint);
                } else if (canEncode('?')) {
                    result.append('?');
                }
            }
            return result.toString();
        }

        /**
         * 用 PDFBox 的实际编码能力判断字形是否存在。
         * 不使用 PDFBox 3.0.8 的 PDType0Font.hasGlyph：部分中文字体上它会误报常用字缺失。
         */
        private boolean canEncode(int codePoint) throws IOException {
            Boolean cached = glyphCache.get(codePoint);
            if (cached == null) {
                try {
                    font.getStringWidth(new String(Character.toChars(codePoint)));
                    cached = true;
                } catch (IllegalArgumentException e) {
                    cached = false;
                }
                glyphCache.put(codePoint, cached);
            }
            return cached;
        }

        private List<String> wrapText(String raw, float maxWidth, float fontSize) throws IOException {
            String text = sanitize(raw);
            List<String> lines = new ArrayList<>();
            for (String logicalLine : text.split("\n", -1)) {
                if (logicalLine.isEmpty()) {
                    lines.add("");
                } else {
                    lines.addAll(wrapLogicalLine(logicalLine, maxWidth, fontSize));
                }
            }
            if (lines.isEmpty()) {
                lines.add("");
            }
            return lines;
        }

        /**
         * 中文可以逐字换行；连续的 ASCII 非空白字符尽量作为单词整体换行，过长时再按字符拆分。
         */
        private List<String> wrapLogicalLine(String line, float maxWidth, float fontSize)
                throws IOException {
            List<String> lines = new ArrayList<>();
            StringBuilder current = new StringBuilder();

            for (String token : tokenize(line)) {
                if (token.equals(" ")) {
                    if (current.length() > 0 && current.charAt(current.length() - 1) != ' ') {
                        current.append(' ');
                    }
                    continue;
                }

                if (fits(current + token, maxWidth, fontSize)) {
                    current.append(token);
                    continue;
                }

                if (current.length() > 0) {
                    lines.add(current.toString().stripTrailing());
                    current.setLength(0);
                }

                if (fits(token, maxWidth, fontSize)) {
                    current.append(token);
                    continue;
                }

                for (int offset = 0; offset < token.length(); ) {
                    int codePoint = token.codePointAt(offset);
                    String character = new String(Character.toChars(codePoint));
                    offset += Character.charCount(codePoint);
                    if (current.length() > 0 && !fits(current + character, maxWidth, fontSize)) {
                        lines.add(current.toString());
                        current.setLength(0);
                    }
                    current.append(character);
                }
            }

            if (current.length() > 0) {
                lines.add(current.toString().stripTrailing());
            }
            if (lines.isEmpty()) {
                lines.add("");
            }
            return lines;
        }

        private static List<String> tokenize(String line) {
            List<String> tokens = new ArrayList<>();
            StringBuilder asciiWord = new StringBuilder();
            for (int offset = 0; offset < line.length(); ) {
                int codePoint = line.codePointAt(offset);
                offset += Character.charCount(codePoint);
                if (codePoint == ' ') {
                    flushWord(tokens, asciiWord);
                    tokens.add(" ");
                } else if (codePoint < 128) {
                    asciiWord.appendCodePoint(codePoint);
                } else {
                    flushWord(tokens, asciiWord);
                    tokens.add(new String(Character.toChars(codePoint)));
                }
            }
            flushWord(tokens, asciiWord);
            return tokens;
        }

        private static void flushWord(List<String> tokens, StringBuilder asciiWord) {
            if (asciiWord.length() > 0) {
                tokens.add(asciiWord.toString());
                asciiWord.setLength(0);
            }
        }

        private boolean fits(CharSequence text, float maxWidth, float fontSize) throws IOException {
            return textWidth(text.toString(), fontSize) <= maxWidth;
        }

        private float textWidth(String text, float fontSize) throws IOException {
            return font.getStringWidth(text) / 1000f * fontSize;
        }
    }
}
