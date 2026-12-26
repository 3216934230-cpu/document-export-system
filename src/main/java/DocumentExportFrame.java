import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;

/**
 * Swing 桌面界面：只负责收集“哪些文档、哪些格式、输出到哪里”，
 * 读取、访问者调用和写盘全部交给 DocumentExportService。
 */
public final class DocumentExportFrame extends JFrame {
    private static final Color BACKGROUND = new Color(0xF3F6FB);
    private static final Color CARD = Color.WHITE;
    private static final Color INK = new Color(0x1E293B);
    private static final Color MUTED = new Color(0x64748B);
    private static final Color MUTED_DARK = new Color(0x475569);
    private static final Color BORDER = new Color(0xE2E8F0);
    private static final Color PRIMARY = new Color(0x2563EB);
    private static final Color PRIMARY_DARK = new Color(0x1D4ED8);
    private static final Color SUCCESS = new Color(0x15803D);
    private static final Color ERROR = new Color(0xB91C1C);
    private static final Color WARNING = new Color(0xB45309);
    private static final Color LOG_BACKGROUND = new Color(0xF8FAFC);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static String fontFamily = Font.SANS_SERIF;

    private final Path inputDirectory;
    private final DefaultListModel<Path> documentModel = new DefaultListModel<>();
    private final JList<Path> documentList = new JList<>(documentModel);
    private final CardLayout listCards = new CardLayout();
    private final JPanel listContainer = new JPanel(listCards);
    private final JLabel countLabel = new TagLabel("0 个文档", PRIMARY_DARK, new Color(0xEAF2FF), Font.BOLD, 12);
    private final List<FormatCard> formatCards = new ArrayList<>();
    private final JTextField outputField = new JTextField();
    private Path outputDirectory;
    private final JLabel statusLabel = new JLabel("请选择文档和格式");
    private final JProgressBar progressBar = new JProgressBar();
    private final FlatButton exportButton = new FlatButton("开始导出", ButtonStyle.PRIMARY, 15);
    private final FlatButton openOutputButton = new FlatButton("打开输出目录", ButtonStyle.GHOST);
    private final JTextPane logPane = new JTextPane();
    private final StyledDocument logDocument = logPane.getStyledDocument();
    private final List<JComponent> editableControls = new ArrayList<>();
    private boolean busy;

    /**
     * 程序默认入口：在事件分发线程中创建并显示窗口。
     */
    public static void launch(Path inputDirectory, Path outputDirectory) {
        SwingUtilities.invokeLater(() -> {
            installLookAndFeel();
            DocumentExportFrame frame = new DocumentExportFrame(inputDirectory, outputDirectory);
            frame.setVisible(true);
        });
    }

    private DocumentExportFrame(Path inputDirectory, Path outputDirectory) {
        super("文档导出中心 · 访问者模式");
        this.inputDirectory = inputDirectory.toAbsolutePath().normalize();
        this.outputDirectory = outputDirectory.toAbsolutePath().normalize();
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setContentPane(buildContent());
        updateOutputDisplay();
        setMinimumSize(new Dimension(1000, 740));
        setSize(1160, 810);
        setLocationRelativeTo(null);
        loadInitialDocuments();
    }

    private static void installLookAndFeel() {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (Exception ignored) {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception alsoIgnored) {
                // 使用 JDK 默认外观继续。
            }
        }

        fontFamily = chooseFontFamily();
        Font base = new Font(fontFamily, Font.PLAIN, 14);
        String[] fontKeys = {
                "Label.font", "Button.font", "ToggleButton.font", "CheckBox.font",
                "RadioButton.font", "TitledBorder.font", "OptionPane.messageFont",
                "OptionPane.buttonFont", "TextArea.font", "TextField.font",
                "TextPane.font", "List.font", "ProgressBar.font", "ToolTip.font"
        };
        for (String key : fontKeys) {
            UIManager.put(key, base);
        }
    }

    private static String chooseFontFamily() {
        Set<String> installed = new HashSet<>(Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String candidate : List.of("Microsoft YaHei UI", "Microsoft YaHei", "PingFang SC",
                "Noto Sans CJK SC", "Noto Sans SC", "WenQuanYi Micro Hei", "Dialog")) {
            if (installed.contains(candidate)) {
                return candidate;
            }
        }
        return Font.SANS_SERIF;
    }

    private static Font uiFont(int size, int style) {
        return new Font(fontFamily, style, size);
    }

    private JComponent buildContent() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BACKGROUND);
        root.add(createHeader(), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(0, 14));
        body.setOpaque(false);
        body.setBorder(new EmptyBorder(18, 28, 18, 28));

        JPanel cards = new JPanel(new GridBagLayout());
        cards.setOpaque(false);
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridy = 0;
        constraints.fill = GridBagConstraints.BOTH;
        constraints.weighty = 1.0;
        constraints.gridx = 0;
        constraints.weightx = 0.48;
        constraints.insets = new Insets(0, 0, 0, 18);
        cards.add(createDocumentCard(), constraints);
        constraints.gridx = 1;
        constraints.weightx = 0.52;
        constraints.insets = new Insets(0, 0, 0, 0);
        cards.add(createSettingsCard(), constraints);

        body.add(cards, BorderLayout.CENTER);
        body.add(createLogCard(), BorderLayout.SOUTH);
        root.add(body, BorderLayout.CENTER);
        return root;
    }

    private JComponent createHeader() {
        GradientPanel header = new GradientPanel(new BorderLayout());
        header.setPreferredSize(new Dimension(0, 84));
        header.setBorder(new EmptyBorder(0, 32, 0, 32));
        JLabel title = new JLabel("文档导出工作台");
        title.setFont(uiFont(26, Font.BOLD));
        title.setForeground(Color.WHITE);
        header.add(title, BorderLayout.WEST);
        return header;
    }

    private JComponent createDocumentCard() {
        RoundedPanel card = new RoundedPanel(new BorderLayout(0, 10), CARD, BORDER, 20);
        card.setBorder(new EmptyBorder(18, 22, 16, 22));

        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JPanel titleRow = new JPanel();
        titleRow.setOpaque(false);
        titleRow.setLayout(new BoxLayout(titleRow, BoxLayout.X_AXIS));
        JLabel title = sectionTitle("待导出文档");
        titleRow.add(title);
        titleRow.add(Box.createHorizontalStrut(10));
        titleRow.add(countLabel);
        titleRow.add(Box.createHorizontalGlue());
        titleRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel hint = new JLabel("支持 TXT、DOCX、PDF，可一次添加多个文件。");
        hint.setFont(uiFont(12, Font.PLAIN));
        hint.setForeground(MUTED);
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);
        heading.add(titleRow);
        heading.add(Box.createVerticalStrut(4));
        heading.add(hint);
        card.add(heading, BorderLayout.NORTH);

        documentList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        documentList.setFixedCellHeight(56);
        documentList.setBackground(CARD);
        documentList.setForeground(INK);
        documentList.setOpaque(false);
        documentList.setCellRenderer(new DocumentCellRenderer());
        documentList.setBorder(null);
        documentList.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "remove-selected");
        documentList.getActionMap().put("remove-selected", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                removeSelectedDocuments();
            }
        });

        JScrollPane scrollPane = new JScrollPane(documentList);
        scrollPane.setBorder(null);
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setBackground(CARD);
        scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);

        JPanel emptyState = createEmptyState();
        listContainer.setOpaque(false);
        listContainer.add(emptyState, "empty");
        listContainer.add(scrollPane, "list");

        RoundedPanel listFrame = new RoundedPanel(new BorderLayout(), CARD, BORDER, 12);
        listFrame.setBorder(new EmptyBorder(2, 2, 2, 2));
        listFrame.add(listContainer, BorderLayout.CENTER);
        card.add(listFrame, BorderLayout.CENTER);

        JPanel actions = new JPanel(new GridLayout(1, 4, 8, 0));
        actions.setOpaque(false);
        FlatButton addButton = new FlatButton("添加文件…", ButtonStyle.SECONDARY);
        FlatButton scanButton = new FlatButton("扫描 input 目录", ButtonStyle.SECONDARY);
        FlatButton removeButton = new FlatButton("移除所选", ButtonStyle.GHOST);
        FlatButton clearButton = new FlatButton("清空", ButtonStyle.GHOST);
        addButton.setToolTipText("从任意文件夹选择一个或多个 TXT、DOCX、PDF 文档");
        scanButton.setToolTipText("重新读取项目 input 目录第一层的文档，替换当前列表");
        removeButton.setToolTipText("移除列表中选中的文档（也可以按 Delete 键）");
        clearButton.setToolTipText("清空当前待导出文档列表");
        addButton.addActionListener(event -> chooseInputFiles());
        scanButton.addActionListener(event -> scanInputDirectory());
        removeButton.addActionListener(event -> removeSelectedDocuments());
        clearButton.addActionListener(event -> clearDocuments());
        for (JComponent control : List.of(addButton, scanButton, removeButton, clearButton)) {
            actions.add(control);
            editableControls.add(control);
        }
        card.add(actions, BorderLayout.SOUTH);
        return card;
    }

    private JPanel createEmptyState() {
        JPanel empty = new JPanel(new GridBagLayout());
        empty.setOpaque(false);
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        JLabel symbol = new JLabel("+");
        symbol.setFont(uiFont(34, Font.BOLD));
        symbol.setForeground(new Color(0x93C5FD));
        symbol.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel title = new JLabel("还没有待导出的文档");
        title.setFont(uiFont(15, Font.BOLD));
        title.setForeground(MUTED_DARK);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel hint = new JLabel("点击「添加文件…」，或扫描 input 目录");
        hint.setFont(uiFont(12, Font.PLAIN));
        hint.setForeground(MUTED);
        hint.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(symbol);
        box.add(Box.createVerticalStrut(2));
        box.add(title);
        box.add(Box.createVerticalStrut(5));
        box.add(hint);
        empty.add(box);
        return empty;
    }

    private JComponent createSettingsCard() {
        RoundedPanel card = new RoundedPanel(new BorderLayout(), CARD, BORDER, 20);
        card.setBorder(new EmptyBorder(18, 22, 16, 22));

        JPanel content = new JPanel();
        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        JLabel title = sectionTitle("导出设置");
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(title);
        content.add(Box.createVerticalStrut(12));

        JPanel formatHeader = new JPanel(new BorderLayout());
        formatHeader.setOpaque(false);
        formatHeader.setAlignmentX(Component.LEFT_ALIGNMENT);
        formatHeader.setPreferredSize(new Dimension(100, 28));
        formatHeader.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        JLabel formatTitle = fieldLabel("导出格式");
        formatHeader.add(formatTitle, BorderLayout.WEST);
        JPanel formatTools = new JPanel(new GridLayout(1, 2, 2, 0));
        formatTools.setOpaque(false);
        FlatButton selectAllButton = new FlatButton("全选", ButtonStyle.GHOST);
        FlatButton clearFormatsButton = new FlatButton("清空", ButtonStyle.GHOST);
        selectAllButton.setForeground(PRIMARY_DARK);
        clearFormatsButton.setForeground(PRIMARY_DARK);
        selectAllButton.setToolTipText("勾选全部五种导出格式");
        clearFormatsButton.setToolTipText("取消全部导出格式");
        selectAllButton.addActionListener(event -> setAllFormatsSelected(true));
        clearFormatsButton.addActionListener(event -> setAllFormatsSelected(false));
        formatTools.add(selectAllButton);
        formatTools.add(clearFormatsButton);
        editableControls.add(selectAllButton);
        editableControls.add(clearFormatsButton);
        formatHeader.add(formatTools, BorderLayout.EAST);
        content.add(formatHeader);
        content.add(Box.createVerticalStrut(6));

        JPanel formatGrid = new JPanel(new GridLayout(3, 2, 10, 7));
        formatGrid.setOpaque(false);
        formatGrid.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (ExportFormat format : ExportFormat.values()) {
            FormatCard formatCard = new FormatCard(format);
            formatCards.add(formatCard);
            editableControls.add(formatCard.checkBox);
            formatGrid.add(formatCard);
        }
        JPanel filler = new JPanel();
        filler.setOpaque(false);
        formatGrid.add(filler);
        formatGrid.setMaximumSize(new Dimension(Integer.MAX_VALUE, formatGrid.getPreferredSize().height));
        content.add(formatGrid);
        content.add(Box.createVerticalStrut(12));

        JLabel outputTitle = fieldLabel("输出位置");
        outputTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(outputTitle);
        content.add(Box.createVerticalStrut(6));

        JPanel outputRow = new JPanel(new BorderLayout(8, 0));
        outputRow.setOpaque(false);
        outputRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        outputRow.setPreferredSize(new Dimension(100, 36));
        outputRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        outputField.setEditable(false);
        outputField.setFocusable(false);
        outputField.setFont(uiFont(13, Font.PLAIN));
        outputField.setForeground(INK);
        outputField.setBackground(LOG_BACKGROUND);
        outputField.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(BORDER, 1, true), new EmptyBorder(8, 10, 8, 10)));
        FlatButton outputButton = new FlatButton("更换…", ButtonStyle.SECONDARY);
        outputButton.setToolTipText("选择导出文件保存到哪个文件夹");
        outputButton.addActionListener(event -> chooseOutputDirectory());
        editableControls.add(outputField);
        editableControls.add(outputButton);
        outputRow.add(outputField, BorderLayout.CENTER);
        outputRow.add(outputButton, BorderLayout.EAST);
        content.add(outputRow);
        content.add(Box.createVerticalStrut(5));

        JLabel outputHint = new JLabel("同名结果会覆盖；未勾选的旧格式文件不会自动删除。");
        outputHint.setFont(uiFont(12, Font.PLAIN));
        outputHint.setForeground(MUTED);
        outputHint.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(outputHint);
        content.add(Box.createVerticalGlue());

        progressBar.setIndeterminate(false);
        progressBar.setValue(0);
        progressBar.setStringPainted(false);
        progressBar.setBorderPainted(false);
        progressBar.setPreferredSize(new Dimension(0, 8));
        progressBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 8));
        progressBar.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(progressBar);
        content.add(Box.createVerticalStrut(8));

        statusLabel.setFont(uiFont(13, Font.PLAIN));
        statusLabel.setForeground(MUTED);
        statusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(statusLabel);
        content.add(Box.createVerticalStrut(8));

        exportButton.setToolTipText("读取所选文档，调用各格式访问者生成导出文件");
        exportButton.addActionListener(event -> startExport());
        exportButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        exportButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        exportButton.setPreferredSize(new Dimension(240, 44));
        editableControls.add(exportButton);
        content.add(exportButton);

        card.add(content, BorderLayout.CENTER);
        return card;
    }

    private JComponent createLogCard() {
        RoundedPanel card = new RoundedPanel(new BorderLayout(0, 8), CARD, BORDER, 18);
        card.setBorder(new EmptyBorder(12, 18, 12, 18));
        card.setPreferredSize(new Dimension(100, 170));

        JPanel heading = new JPanel(new BorderLayout());
        heading.setOpaque(false);
        JLabel title = new JLabel("导出日志");
        title.setFont(uiFont(15, Font.BOLD));
        title.setForeground(INK);
        heading.add(title, BorderLayout.WEST);

        openOutputButton.setForeground(PRIMARY_DARK);
        openOutputButton.setToolTipText("在文件资源管理器中打开当前输出目录");
        openOutputButton.addActionListener(event -> openOutputDirectory());
        editableControls.add(openOutputButton);
        heading.add(openOutputButton, BorderLayout.EAST);
        card.add(heading, BorderLayout.NORTH);

        logPane.setEditable(false);
        logPane.setFocusable(true);
        logPane.setBackground(LOG_BACKGROUND);
        logPane.setForeground(MUTED_DARK);
        logPane.setFont(uiFont(13, Font.PLAIN));
        logPane.setMargin(new Insets(8, 10, 8, 10));
        JScrollPane logScroll = new JScrollPane(logPane);
        logScroll.setBorder(new LineBorder(BORDER, 1, true));
        logScroll.getViewport().setBackground(LOG_BACKGROUND);
        logScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        logScroll.getVerticalScrollBar().setUnitIncrement(16);
        card.add(logScroll, BorderLayout.CENTER);
        return card;
    }

    private JLabel sectionTitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(uiFont(18, Font.BOLD));
        label.setForeground(INK);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    private JLabel fieldLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(uiFont(13, Font.BOLD));
        label.setForeground(INK);
        return label;
    }

    private void loadInitialDocuments() {
        appendLog("已启动。可以直接添加文件，或扫描项目 input 目录。", LogKind.INFO);
        if (!Files.isDirectory(inputDirectory)) {
            updateListState();
            appendLog("当前还没有 input 目录；点击「添加文件…」开始。", LogKind.INFO);
            updateActionState();
            return;
        }
        try {
            List<Path> files = DocumentExportService.scanInputDirectory(inputDirectory);
            setDocuments(files);
            if (files.isEmpty()) {
                appendLog("input 目录里没有可处理的文档，请添加 TXT、DOCX 或 PDF 文件。", LogKind.INFO);
            } else {
                appendLog("已扫描 input 目录，找到 " + files.size() + " 个文档。", LogKind.INFO);
            }
        } catch (IOException ex) {
            appendLog("扫描 input 目录失败：" + errorMessage(ex), LogKind.ERROR);
        }
        updateActionState();
    }

    private void setDocuments(List<Path> files) {
        documentModel.clear();
        LinkedHashSet<Path> unique = new LinkedHashSet<>();
        for (Path file : files) {
            unique.add(file.toAbsolutePath().normalize());
        }
        for (Path file : unique) {
            documentModel.addElement(file);
        }
        documentList.clearSelection();
        updateListState();
    }

    private void updateListState() {
        countLabel.setText(documentModel.size() + " 个文档");
        listCards.show(listContainer, documentModel.isEmpty() ? "empty" : "list");
    }

    private void chooseInputFiles() {
        if (busy) {
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("选择要导出的文档");
        chooser.setDialogType(JFileChooser.OPEN_DIALOG);
        chooser.setMultiSelectionEnabled(true);
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                "支持的文档 (*.txt, *.docx, *.pdf)", "txt", "docx", "pdf"));
        Path start = inputDirectory;
        if (documentModel.size() > 0 && documentModel.get(0).getParent() != null) {
            Path parent = documentModel.get(0).getParent();
            if (Files.isDirectory(parent)) {
                start = parent;
            }
        }
        if (Files.isDirectory(start)) {
            chooser.setCurrentDirectory(start.toFile());
        }
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File[] selected = chooser.getSelectedFiles();
        if (selected == null || selected.length == 0) {
            File single = chooser.getSelectedFile();
            if (single != null) {
                selected = new File[]{single};
            }
        }
        if (selected != null) {
            addDocuments(Arrays.stream(selected).map(File::toPath).toList());
        }
    }

    private void addDocuments(List<Path> files) {
        if (files == null || files.isEmpty()) {
            return;
        }
        Set<Path> existing = new LinkedHashSet<>();
        for (int i = 0; i < documentModel.size(); i++) {
            existing.add(documentModel.get(i));
        }
        int added = 0;
        int rejected = 0;
        for (Path file : files) {
            if (file == null) {
                continue;
            }
            Path normalized = file.toAbsolutePath().normalize();
            if (!Files.isRegularFile(normalized) || !DocumentExportService.isSupportedInput(normalized)) {
                rejected++;
                continue;
            }
            if (existing.add(normalized)) {
                documentModel.addElement(normalized);
                added++;
            }
        }
        updateListState();
        updateActionState();
        if (rejected > 0) {
            String message = "已忽略 " + rejected + " 个不支持的文件；仅支持 .txt、.docx、.pdf。";
            appendLog(message, LogKind.ERROR);
            showError("无法添加文件", message);
        }
        if (added > 0) {
            appendLog("已添加 " + added + " 个文件，当前共 " + documentModel.size() + " 个待导出文档。",
                    LogKind.INFO);
            documentList.ensureIndexIsVisible(documentModel.size() - 1);
        } else if (rejected == 0) {
            appendLog("没有添加新文件：所选文档已经在列表中。", LogKind.INFO);
        }
    }

    private void removeSelectedDocuments() {
        if (busy) {
            return;
        }
        int[] indices = documentList.getSelectedIndices();
        if (indices.length == 0) {
            appendLog("请先在列表中选中要移除的文档。", LogKind.INFO);
            return;
        }
        int removed = indices.length;
        for (int i = indices.length - 1; i >= 0; i--) {
            documentModel.remove(indices[i]);
        }
        documentList.clearSelection();
        updateListState();
        updateActionState();
        appendLog("已移除 " + removed + " 个文档，当前还剩 " + documentModel.size() + " 个。", LogKind.INFO);
    }

    private void clearDocuments() {
        if (busy) {
            return;
        }
        if (documentModel.isEmpty()) {
            appendLog("列表已经是空的。", LogKind.INFO);
            return;
        }
        int removed = documentModel.size();
        documentModel.clear();
        updateListState();
        updateActionState();
        appendLog("已清空 " + removed + " 个待导出文档。", LogKind.INFO);
    }

    private void scanInputDirectory() {
        if (busy) {
            return;
        }
        try {
            List<Path> files = DocumentExportService.scanInputDirectory(inputDirectory);
            setDocuments(files);
            updateActionState();
            if (files.isEmpty()) {
                appendLog("input 目录里没有可处理的文档。", LogKind.INFO);
            } else {
                appendLog("已扫描 input 目录，找到 " + files.size() + " 个文档并替换当前列表。",
                        LogKind.INFO);
            }
        } catch (IOException ex) {
            String message = errorMessage(ex);
            appendLog("扫描 input 目录失败：" + message, LogKind.ERROR);
            showError("扫描失败", message);
        }
    }

    private void chooseOutputDirectory() {
        if (busy) {
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("选择输出文件夹");
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        chooser.setAcceptAllFileFilterUsed(false);
        if (outputDirectory != null) {
            if (Files.isDirectory(outputDirectory)) {
                chooser.setCurrentDirectory(outputDirectory.toFile());
            } else if (outputDirectory.getParent() != null && Files.isDirectory(outputDirectory.getParent())) {
                chooser.setCurrentDirectory(outputDirectory.getParent().toFile());
            }
        }
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File chosen = chooser.getSelectedFile();
        if (chosen == null) {
            return;
        }
        Path directory = chosen.toPath().toAbsolutePath().normalize();
        this.outputDirectory = directory;
        updateOutputDisplay();
        appendLog("输出目录已切换为：" + directory, LogKind.INFO);
    }

    private void updateOutputDisplay() {
        outputField.setText(displayOutputPath(outputDirectory));
        outputField.setToolTipText(outputDirectory == null ? null : outputDirectory.toString());
        outputField.setCaretPosition(0);
    }

    private static String displayOutputPath(Path directory) {
        if (directory == null) {
            return "";
        }
        Path workingDirectory = Path.of("").toAbsolutePath().normalize();
        try {
            if (directory.startsWith(workingDirectory)) {
                Path relative = workingDirectory.relativize(directory);
                return relative.toString().isEmpty() ? ".\\" : ".\\" + relative;
            }
        } catch (RuntimeException ignored) {
            // 不同盘符或不同文件系统时退回完整路径。
        }
        return directory.toString();
    }

    private List<ExportFormat> selectedFormats() {
        List<ExportFormat> selected = new ArrayList<>();
        for (FormatCard card : formatCards) {
            if (card.checkBox.isSelected()) {
                selected.add(card.format);
            }
        }
        return selected;
    }

    private void setAllFormatsSelected(boolean selected) {
        if (busy) {
            return;
        }
        for (FormatCard card : formatCards) {
            card.checkBox.setSelected(selected);
        }
        refreshFormatCards();
    }

    private void refreshFormatCards() {
        for (FormatCard card : formatCards) {
            boolean selected = card.checkBox.isSelected();
            card.setFillColor(selected ? new Color(0xEFF6FF) : CARD);
            card.setOutlineColor(selected ? new Color(0x93C5FD) : BORDER);
        }
        updateActionState();
    }

    private void updateActionState() {
        if (busy) {
            return;
        }
        int fileCount = documentModel.size();
        int formatCount = selectedFormats().size();
        int outputCount = fileCount * formatCount;
        if (fileCount == 0) {
            setStatus("先添加至少一个待导出文档", MUTED);
        } else if (formatCount == 0) {
            setStatus("至少勾选一种导出格式", WARNING);
        } else {
            setStatus("已准备：" + fileCount + " 个文档，将生成 " + outputCount + " 个文件",
                    PRIMARY_DARK);
        }
        refreshExportButton();
    }

    private void refreshExportButton() {
        if (busy) {
            return;
        }
        int outputCount = documentModel.size() * selectedFormats().size();
        boolean ready = documentModel.size() > 0 && !selectedFormats().isEmpty();
        exportButton.setEnabled(ready);
        exportButton.setText(ready ? "开始导出（" + outputCount + " 个文件）" : "开始导出");
    }

    private void setStatus(String text, Color color) {
        statusLabel.setText(text);
        statusLabel.setForeground(color);
    }

    private void startExport() {
        if (busy) {
            return;
        }
        List<Path> inputs = Collections.list(documentModel.elements());
        List<ExportFormat> formats = selectedFormats();
        if (inputs.isEmpty()) {
            showError("还不能导出", "请先添加至少一个待导出的文档。");
            return;
        }
        if (formats.isEmpty()) {
            showError("还不能导出", "请至少勾选一种导出格式。");
            return;
        }
        if (outputDirectory == null) {
            showError("输出位置无效", "请点击「更换…」选择输出文件夹。");
            return;
        }

        String formatText = formats.stream().map(ExportFormat::getLabel).collect(Collectors.joining("、"));
        appendLog("开始导出：" + inputs.size() + " 个文档，格式：" + formatText + "。", LogKind.ACTION);
        setBusy(true);
        new SwingWorker<DocumentExportService.ExportResult, Void>() {
            @Override
            protected DocumentExportService.ExportResult doInBackground() throws Exception {
                return DocumentExportService.export(inputs, outputDirectory, formats);
            }

            @Override
            protected void done() {
                try {
                    DocumentExportService.ExportResult result = get();
                    setBusy(false);
                    progressBar.setIndeterminate(false);
                    progressBar.setValue(100);
                    refreshExportButton();
                    for (DocumentExportService.ExportedFile file : result.files()) {
                        appendLog("已导出 " + file.format().getLabel() + "：" + file.outputFile(),
                                LogKind.SUCCESS);
                    }
                    appendLog("导出完成：共处理 " + result.inputCount() + " 个文档，生成 "
                            + result.exportedFileCount() + " 个文件。", LogKind.SUCCESS);
                    setStatus("导出完成：共生成 " + result.exportedFileCount() + " 个文件", SUCCESS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    finishWithFailure("导出被中断，请重试。");
                } catch (ExecutionException ex) {
                    finishWithFailure(errorMessage(ex.getCause() == null ? ex : ex.getCause()));
                } catch (RuntimeException ex) {
                    finishWithFailure(errorMessage(ex));
                }
            }
        }.execute();
    }

    private void finishWithFailure(String message) {
        setBusy(false);
        progressBar.setIndeterminate(false);
        progressBar.setValue(0);
        refreshExportButton();
        appendLog("导出失败：" + message, LogKind.ERROR);
        setStatus("导出失败，请查看日志", ERROR);
        showError("导出失败", message);
    }

    private void setBusy(boolean value) {
        busy = value;
        for (JComponent control : editableControls) {
            control.setEnabled(!value);
        }
        if (value) {
            exportButton.setEnabled(false);
            exportButton.setText("正在导出…");
            progressBar.setValue(0);
            progressBar.setIndeterminate(true);
            setStatus("正在读取文档并生成文件，请稍候…", PRIMARY_DARK);
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        } else {
            setCursor(Cursor.getDefaultCursor());
        }
    }

    private void openOutputDirectory() {
        Path directory = outputDirectory;
        if (directory == null || !Files.isDirectory(directory)) {
            appendLog("输出目录还不存在，完成一次导出后再打开。", LogKind.INFO);
            return;
        }
        if (!Desktop.isDesktopSupported()
                || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            showError("无法打开目录", "当前桌面环境不支持打开文件夹，请手动打开：\n" + directory);
            return;
        }
        try {
            Desktop.getDesktop().open(directory.toFile());
        } catch (IOException | RuntimeException ex) {
            showError("无法打开目录", errorMessage(ex) + "\n请手动打开：" + directory);
        }
    }

    private void appendLog(String message, LogKind kind) {
        SimpleAttributeSet attributes = new SimpleAttributeSet();
        Color color = switch (kind) {
            case INFO -> MUTED_DARK;
            case SUCCESS -> SUCCESS;
            case ERROR -> ERROR;
            case ACTION -> PRIMARY_DARK;
        };
        StyleConstants.setForeground(attributes, color);
        StyleConstants.setFontFamily(attributes, fontFamily);
        StyleConstants.setFontSize(attributes, 13);
        StyleConstants.setBold(attributes, kind == LogKind.ERROR);
        try {
            String line = LocalTime.now().format(TIME_FORMAT) + "  " + message + "\n";
            logDocument.insertString(logDocument.getLength(), line, attributes);
            logPane.setCaretPosition(logDocument.getLength());
        } catch (BadLocationException ignored) {
            // 只在文档末尾追加，正常不会走到这里。
        }
    }

    private void showError(String title, String message) {
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.ERROR_MESSAGE);
    }

    private static String errorMessage(Throwable error) {
        if (error == null) {
            return "未知错误";
        }
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }

    private enum LogKind {
        INFO, SUCCESS, ERROR, ACTION
    }

    private enum ButtonStyle {
        PRIMARY, SECONDARY, GHOST
    }

    private final class FormatCard extends RoundedPanel {
        private final ExportFormat format;
        private final JCheckBox checkBox;

        private FormatCard(ExportFormat format) {
            super(new BorderLayout(), CARD, BORDER, 12);
            this.format = format;
            setBorder(new EmptyBorder(4, 9, 4, 9));
            checkBox = new JCheckBox(format.getLabel());
            checkBox.setOpaque(false);
            checkBox.setFont(uiFont(13, Font.PLAIN));
            checkBox.setForeground(INK);
            checkBox.setFocusPainted(false);
            checkBox.setSelected(true);
            checkBox.setToolTipText("导出为 ." + format.getExtension() + " 文件");
            checkBox.addItemListener(event -> refreshFormatCards());
            JLabel extension = new JLabel("." + format.getExtension());
            extension.setFont(uiFont(11, Font.PLAIN));
            extension.setForeground(MUTED);
            add(checkBox, BorderLayout.CENTER);
            add(extension, BorderLayout.EAST);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent event) {
                    if (FormatCard.this.isEnabled() && checkBox.isEnabled()) {
                        checkBox.doClick();
                    }
                }
            });
            refreshFormatCards();
        }

        @Override
        public void setEnabled(boolean enabled) {
            super.setEnabled(enabled);
            if (checkBox != null) {
                checkBox.setEnabled(enabled);
            }
        }
    }

    private final class DocumentCellRenderer extends JPanel implements ListCellRenderer<Path> {
        private final JLabel badge = new JLabel("", SwingConstants.CENTER);
        private final JLabel name = new JLabel();
        private final JLabel folder = new JLabel();

        private DocumentCellRenderer() {
            super(new BorderLayout(12, 0));
            setBorder(new EmptyBorder(7, 10, 7, 10));
            badge.setOpaque(true);
            badge.setForeground(Color.WHITE);
            badge.setFont(uiFont(11, Font.BOLD));
            badge.setPreferredSize(new Dimension(48, 30));
            JPanel text = new JPanel();
            text.setOpaque(false);
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
            name.setFont(uiFont(14, Font.BOLD));
            name.setForeground(INK);
            name.setAlignmentX(Component.LEFT_ALIGNMENT);
            folder.setFont(uiFont(11, Font.PLAIN));
            folder.setForeground(MUTED);
            folder.setAlignmentX(Component.LEFT_ALIGNMENT);
            text.add(name);
            text.add(Box.createVerticalStrut(2));
            text.add(folder);
            add(badge, BorderLayout.WEST);
            add(text, BorderLayout.CENTER);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Path> list, Path value,
                                                      int index, boolean isSelected, boolean cellHasFocus) {
            String extension = extensionOf(value).toUpperCase(Locale.ROOT);
            badge.setText(extension);
            badge.setBackground(switch (extension) {
                case "TXT" -> new Color(0x0EA5E9);
                case "DOCX" -> new Color(0x4F46E5);
                case "PDF" -> new Color(0xEF4444);
                default -> MUTED;
            });
            name.setText(value.getFileName().toString());
            Path parent = value.getParent();
            folder.setText(describeFolder(parent));
            setBackground(isSelected ? new Color(0xEFF6FF) : CARD);
            return this;
        }
    }

    private String describeFolder(Path parent) {
        if (parent == null) {
            return "";
        }
        if (parent.equals(inputDirectory)) {
            return "input 目录";
        }
        int count = parent.getNameCount();
        if (count == 0) {
            return "外部目录 · " + parent;
        }
        String last = parent.getName(count - 1).toString();
        if (count == 1) {
            return "外部目录 · " + last;
        }
        String previous = parent.getName(count - 2).toString();
        return "外部目录 · …\\" + previous + "\\" + last;
    }

    private static String extensionOf(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }

    private static final class GradientPanel extends JPanel {
        private GradientPanel(LayoutManager layout) {
            super(layout);
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2.setPaint(new GradientPaint(0, 0, new Color(0x172554),
                    Math.max(1, getWidth()), getHeight(), new Color(0x2563EB)));
            g2.fillRect(0, 0, getWidth(), getHeight());
            g2.dispose();
            super.paintComponent(graphics);
        }
    }

    private static class RoundedPanel extends JPanel {
        private Color fillColor;
        private Color outlineColor;
        private final int radius;

        private RoundedPanel(LayoutManager layout, Color fillColor, Color outlineColor, int radius) {
            super(layout);
            this.fillColor = fillColor;
            this.outlineColor = outlineColor;
            this.radius = radius;
            setOpaque(false);
        }

        void setFillColor(Color fillColor) {
            this.fillColor = fillColor;
            repaint();
        }

        void setOutlineColor(Color outlineColor) {
            this.outlineColor = outlineColor;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int width = Math.max(1, getWidth());
            int height = Math.max(1, getHeight());
            g2.setColor(fillColor);
            g2.fillRoundRect(0, 0, width - 1, height - 1, radius * 2, radius * 2);
            g2.setColor(outlineColor);
            g2.drawRoundRect(0, 0, width - 1, height - 1, radius * 2, radius * 2);
            g2.dispose();
            super.paintComponent(graphics);
        }
    }

    private static final class TagLabel extends JLabel {
        private final Color fillColor;

        private TagLabel(String text, Color foreground, Color fillColor, int style, int size) {
            super(text);
            this.fillColor = fillColor;
            setFont(uiFont(size, style));
            setForeground(foreground);
            setBorder(new EmptyBorder(4, 10, 4, 10));
            setOpaque(false);
            setAlignmentX(Component.LEFT_ALIGNMENT);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(fillColor);
            int arc = Math.max(1, getHeight());
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
            g2.dispose();
            super.paintComponent(graphics);
        }
    }

    /**
     * 自绘圆角按钮，避免不同系统的默认按钮外观差异太大。
     */
    private static final class FlatButton extends JButton {
        private final ButtonStyle style;

        private FlatButton(String text, ButtonStyle style) {
            this(text, style, 13);
        }

        private FlatButton(String text, ButtonStyle style, int fontSize) {
            super(text);
            this.style = style;
            setUI(new BasicButtonUI());
            setFont(uiFont(fontSize, style == ButtonStyle.PRIMARY ? Font.BOLD : Font.PLAIN));
            setForeground(style == ButtonStyle.PRIMARY ? Color.WHITE
                    : style == ButtonStyle.SECONDARY ? PRIMARY_DARK : MUTED_DARK);
            setContentAreaFilled(false);
            setFocusPainted(false);
            setBorderPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            if (style == ButtonStyle.PRIMARY) {
                setBorder(new EmptyBorder(10, 18, 10, 18));
            } else {
                setBorder(new EmptyBorder(6, 10, 6, 10));
            }
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            boolean hover = getModel().isRollover();
            boolean pressed = getModel().isPressed();
            Color fill;
            Color outline = null;
            if (style == ButtonStyle.PRIMARY) {
                fill = !isEnabled() ? new Color(0xA5C0F4)
                        : pressed ? new Color(0x1E40AF)
                        : hover ? new Color(0x1D4ED8) : PRIMARY;
            } else if (style == ButtonStyle.SECONDARY) {
                fill = !isEnabled() ? new Color(0xF8FAFC)
                        : pressed ? new Color(0xDBEAFE)
                        : hover ? new Color(0xF0F6FF) : CARD;
                outline = !isEnabled() ? BORDER
                        : (hover || pressed) ? new Color(0x93C5FD) : new Color(0xCBD5E1);
            } else {
                fill = pressed ? new Color(0xE2E8F0)
                        : hover ? new Color(0xF1F5F9) : new Color(255, 255, 255, 0);
            }

            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int width = Math.max(1, getWidth());
            int height = Math.max(1, getHeight());
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, width - 1, height - 1, 12, 12);
            if (outline != null) {
                g2.setColor(outline);
                g2.drawRoundRect(0, 0, width - 1, height - 1, 12, 12);
            }
            if (isFocusOwner() && isEnabled()) {
                g2.setColor(PRIMARY);
                g2.drawRoundRect(2, 2, width - 5, height - 5, 9, 9);
            }
            g2.dispose();

            Color originalForeground = getForeground();
            if (!isEnabled()) {
                setForeground(style == ButtonStyle.PRIMARY ? new Color(255, 255, 255, 220)
                        : new Color(0x94A3B8));
            }
            super.paintComponent(graphics);
            if (!isEnabled()) {
                setForeground(originalForeground);
            }
        }
    }
}
