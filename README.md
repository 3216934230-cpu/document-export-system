# 访问者模式 · 文档导出系统（Swing 桌面版 + 控制台版）

这是一个能在 IDEA 中直接运行的访问者模式教学示例，默认打开 **Swing 图形界面**，也可以加 `--console` 参数继续用控制台测试。系统支持 `.txt`、`.docx`、`.pdf` 输入，先把它们统一转换成由“段落、表格”组成的文档对象，再让你勾选要导出的格式：**TXT、Word（.docx）、PDF、HTML、Markdown**，也可以一次全部导出。桌面版默认扫描 `input/`，结果保存在项目根目录的 `Result/` 中。仓库自带一个简单的 `input/Test.docx` 示例，可以直接运行。

访问者模式负责**导出**：元素只负责接受访问者，具体格式由访问者决定。输入侧的三种格式由独立读取器转换成同一文档模型；Swing 界面和控制台菜单都只负责收集选择，然后调用同一个导出服务。

设计文档：[UML 类图 PNG](docs/访问者模式UML类图.png) · [可编辑 drawio](docs/访问者模式UML类图.drawio) · [SVG 矢量图](docs/访问者模式UML类图.svg)。

GitHub 仓库：<https://github.com/3216934230-cpu/document-export-system>

## 一、和 PPT 示例的对应关系

PPT 第 5～13 页用“学生被公司录用”演示访问者模式；本系统沿用它的五个角色和 `accept → visit` 的双重分派写法，只把业务换成文档导出。

| 访问者模式角色 | PPT 中的示例 | 本系统 |
| --- | --- | --- |
| 抽象元素 | `Student` | `DocumentElement` |
| 具体元素 | `Undergraduate`、`GraduateStudent` | `Paragraph`、`Table` |
| 抽象访问者 | `Visitor` | `DocumentVisitor` |
| 具体访问者 | `Company` | `TxtExportVisitor`、`DocxExportVisitor`、`PdfExportVisitor`、`HtmlExportVisitor`、`MarkdownExportVisitor` |
| 对象结构 | `ArrayList<Student>` | `Document`（内部用 `ArrayList<DocumentElement>`） |
| 客户端 | `Application` | `Main` |

调用过程（以 TXT 为例）：

```text
document.accept(txtExporter)
  → paragraph.accept(txtExporter) → txtExporter.visit(this) → visit(Paragraph)
  → table.accept(txtExporter)     → txtExporter.visit(this) → visit(Table)
```

第一次分派由元素的运行时类型决定执行哪个 `accept`；第二次分派由 `visit(this)` 中 `this` 的具体类型决定重载哪个 `visit` 方法。因此导出算法集中在访问者中，`Paragraph`、`Table` 不需要知道 TXT、Word、PDF、HTML 或 Markdown 的格式。

## 二、工程结构与依赖

这是标准 Maven 工程，源码放在 `src/main/java`，测试放在 `src/test/java`，都使用默认包。`target/` 是 Maven 生成的编译输出，可以随时重新生成。

```text
document-export-system/
├─ pom.xml
├─ README.md
├─ .gitignore
├─ input/Test.docx                自带的最简演示输入
├─ docs/                          UML、角色说明与实际运行截图
└─ src/
   ├─ main/java/
   │  ├─ Main.java
   │  ├─ DocumentExportFrame.java  Swing 图形界面
   │  ├─ DocumentExportService.java 两种界面共用的导出服务
   │  ├─ ConsoleExportMenu.java   控制台格式菜单
   │  ├─ ExportFormat.java        格式名称、扩展名与访问者工厂
   │  ├─ DocumentReader.java      按扩展名分派的读取入口
   │  ├─ TxtDocumentReader.java
   │  ├─ DocxDocumentReader.java
   │  ├─ PdfDocumentReader.java
   │  ├─ Document.java
   │  ├─ DocumentElement.java
   │  ├─ Paragraph.java
   │  ├─ Table.java
   │  ├─ DocumentVisitor.java
   │  ├─ TxtExportVisitor.java
   │  ├─ DocxExportVisitor.java
   │  ├─ PdfExportVisitor.java
   │  ├─ HtmlExportVisitor.java
   │  └─ MarkdownExportVisitor.java
   └─ test/java/
      ├─ ConsoleExportMenuTest.java
      ├─ DocumentReaderTest.java
      ├─ ExportVisitorTest.java
      └─ MainTest.java
```

`target/` 是 Maven 构建目录，`Result/` 是运行后生成的输出目录，两者都不纳入版本控制。克隆仓库后无需准备额外示例即可运行自带的 `input/Test.docx`，也可以把自己准备的 `.txt`、`.docx`、`.pdf` 放进 `input/`。

| 源码 | 职责 |
| --- | --- |
| `DocumentElement.java` | 抽象元素，只声明 `accept(DocumentVisitor visitor)` |
| `Paragraph.java` | 段落元素，保存文本，`accept` 中调用 `visitor.visit(this)` |
| `Table.java` | 表格元素，保存表头和数据行，并做基本列数校验 |
| `DocumentVisitor.java` | 抽象访问者，声明 `visit(Paragraph)`、`visit(Table)` 和 `getResult()` |
| `Document.java` | 对象结构，保存元素并依次调用每个元素的 `accept` |
| `DocumentExportService.java` | 扫描目录、校验输入与输出位置、调用访问者全部生成成功后再统一写盘；Swing 和控制台共用 |
| `DocumentExportFrame.java` | Swing 桌面窗口：文档列表、格式卡片、输出位置、进度状态、彩色日志和异步导出 |
| `TxtExportVisitor.java` | 生成 UTF-8 纯文本，表格使用带转义的竖线格式，导出结果可以再次作为 TXT 输入 |
| `DocxExportVisitor.java` | 用 Apache POI 生成真正的 Word 文档，包含段落、Word 表格、加粗表头和底色 |
| `PdfExportVisitor.java` | 用 Apache PDFBox 生成 A4 PDF，支持中文、自动换行和表格跨页续表头 |
| `HtmlExportVisitor.java` | 生成带 UTF-8 声明、样式和表格样式的完整 HTML 页面，对文本做实体转义 |
| `MarkdownExportVisitor.java` | 生成 Markdown 文本，对表格单元格做竖线、反斜杠和换行处理 |
| `ExportFormat.java` | 枚举五种格式，保存显示名称、扩展名和新访问者工厂，是菜单与访问者之间的配置表 |
| `ConsoleExportMenu.java` | 打印编号菜单，校验输入；返回一个或多个 `ExportFormat` |
| `DocumentReader.java` | 输入格式入口，根据 `.txt`、`.docx`、`.pdf` 调用相应读取器（不属于访问者角色） |
| `TxtDocumentReader.java` | 把轻量文本格式解析成段落和表格 |
| `DocxDocumentReader.java` | 用 Apache POI 读取 `.docx` 正文中的段落和表格 |
| `PdfDocumentReader.java` | 用 Apache PDFBox 提取 PDF 中的可复制文字，每行转成一个段落 |
| `Main.java` | 程序入口：默认启动 Swing 界面；带 `--console` 时走原来的控制台流程 |

`pom.xml` 中使用的依赖：

| 依赖 | 版本 | 用途 |
| --- | --- | --- |
| `org.apache.poi:poi-ooxml` | 5.5.1 | 读取和生成 Word `.docx` |
| `org.apache.pdfbox:pdfbox` | 3.0.8 | 提取输入 PDF 的文字，也用于生成输出 PDF（`PDDocument`、`PDPageContentStream`） |
| `org.apache.logging.log4j:log4j-core` | 2.24.3 | 运行时的日志实现，避免 POI 启动时提示找不到日志实现 |
| `org.junit.jupiter:junit-jupiter` | 5.12.2 | 运行自动测试（仅测试范围） |

Maven 编译插件使用 `release=17`，因此 JDK 17、21、25 都可以编译；开发时使用 JDK 25 验证通过。Swing 界面使用 JDK 自带的 Swing / Java2D，不需要额外依赖；生成 PDF 也不需要安装库或启动服务。

## 三、Swing 图形界面版（默认入口）

![桌面版导出完成截图](docs/gui-completed.png)

图为隔离测试目录中的实际运行结果：自动扫描到 2 个文档，勾选全部 5 种格式，一次导出 10 个文件后状态栏和日志均显示完成（截图时使用了额外的测试输入，仓库默认只带 `input/Test.docx`）。

界面分为三块：

- **待导出文档**：启动时自动读取 `input/` 第一层的 `.txt`、`.docx`、`.pdf` 并显示类型徽标和数量。**添加文件…** 可一次多选外部文件（重复文件不会重复加入，不支持的类型会提示并忽略）；**扫描 input 目录** 会重新扫描并替换当前列表；选中一项或多项后可按 **移除所选** 或 `Delete`；**清空** 清空列表。GUI 不要求输入一定放在 `input/`。
- **导出设置**：五张格式卡片分别是 TXT、DOCX、PDF、HTML、Markdown，默认全选；可点击整张卡片或复选框切换，也可用 **全选 / 清空**。**输出位置** 默认 `.\Result`（相对项目根目录，鼠标悬停可看绝对路径），点 **更换…** 可选择其他文件夹。状态文字实时显示“已准备：N 个文档，将生成 M 个文件”；没有文档或没有勾选格式时 **开始导出** 按钮会自动禁用。
- **导出日志**：显示启动扫描、添加/移除、开始导出、每个已生成文件及失败原因；成功后文字变绿并更新进度条。**打开输出目录** 在导出目录存在时用系统文件管理器打开；还没有目录时会在日志中提示。

点 **开始导出** 后，文件读取、访问者导出和写盘都在 `SwingWorker` 后台线程执行，窗口不会卡住；导出期间所有编辑控件会临时禁用，按钮显示“正在导出…”。**界面只用两种方式收集选择，最终都交给 `DocumentExportService.export(inputs, outputDirectory, formats)`**：每次仍由 `ExportFormat.newVisitor()` 创建新的具体访问者，再调用 `document.accept(visitor)`。因此界面层没有绕过访问者模式。

注意事项：

- 默认输出目录仍是项目根目录的 `Result/`。与以前一样，同名结果会覆盖；**未勾选的旧格式不会自动删除**，界面在输出提示和日志中都会说明本次实际生成了哪些文件。
- 添加外部文件时，仍要求所有待导出文件去掉扩展名后的主文件名互不相同（忽略大小写）；输出重名、输入与输出为同一文件、扫描件 PDF 无文字、缺中文字体等问题会弹出错误对话框并把详情追加到日志，不会写出半批文件。
- 运行工作目录仍应是项目根目录，否则启动时扫描的 `input` 和默认 `Result` 会相对于实际工作目录。此时也可以用 **添加文件…** 和 **更换…** 继续操作。

## 四、在 IDEA 中运行与控制台入口

先在命令行克隆仓库并跑一遍自动测试（也可以直接在 IDEA 中导入后测试）：

```text
git clone https://github.com/3216934230-cpu/document-export-system.git
cd document-export-system
mvn clean test
```

以下步骤以 IDEA 为例：

1. 用 IDEA 打开项目根目录 `document-export-system`，确保打开的是含 `pom.xml` 的这一层。
2. 如果右下角提示加载 Maven 项目就点加载；也可以右键 `pom.xml` → **Add as Maven Project**，再在 Maven 工具窗口点 **Reload All Maven Projects**。首次加载需要联网下载依赖。
3. 在 **File → Project Structure → Project** 中确认 JDK 是 17 或更高版本。
4. 在 `input/` 的**第一层**准备要导出的文件。仓库自带一个简单的 `input/Test.docx`（两行文本），不加新文件也能直接演示；也可以继续放入自己的 `.txt`、`.docx`、`.pdf` 文件。
5. 打开 `src/main/java/Main.java`，点击 `main` 方法左侧的绿色三角运行。默认会打开第三节的 Swing 桌面窗口。IDEA 默认使用项目根目录作为工作目录；若工作目录不是项目根目录，请把运行配置的 Working directory 改成项目根目录。
6. **想继续用控制台测试**：打开 **Run → Edit Configurations…**，在 `Main` 的 **Program arguments** 中填 `--console` 并保存，再运行即可看到原来的控制台菜单。它仍会扫描 `input/` 并输出到 `Result/`，按提示输入编号并回车：

```text
请选择导出格式：
  1. 纯文本 (.txt)
  2. Word 文档 (.docx)
  3. PDF 文档 (.pdf)
  4. HTML 网页 (.html)
  5. Markdown (.md)
  6. 全部导出（上述 5 种格式）
请输入编号 1-6：
```

菜单会一直等待，直到输入合法编号。例如输入 `3` 回车，系统只为每个输入文档生成 PDF；输入 `6` 回车则一次生成全部五种格式。

| 输入编号 | 输出文件 | 仓库自带样例的输出数量 |
| --- | --- | --- |
| `1` | `Result/<原文件名>.txt` | 1 |
| `2` | `Result/<原文件名>.docx` | 1 |
| `3` | `Result/<原文件名>.pdf` | 1 |
| `4` | `Result/<原文件名>.html` | 1 |
| `5` | `Result/<原文件名>.md` | 1 |
| `6` | 以上五种全部生成 | 5 |

例如输入 `input/Test.docx`，选择的格式为 PDF，得到 `Result/Test.pdf`；选择全部导出时得到：

| 输入 | TXT | Word | PDF | HTML | Markdown |
| --- | --- | --- | --- | --- | --- |
| `input/Test.docx` | `Result/Test.txt` | `Result/Test.docx` | `Result/Test.pdf` | `Result/Test.html` | `Result/Test.md` |

`Result/` 下的文件都是本次运行产物，已被 `.gitignore` 排除，不会提交到仓库。

说明：

- **只写本次选中的格式**。生成全部内容前先在内存中准备，访问者全部成功后才统一写盘；同一输入主文件名、同一格式的输出会覆盖旧文件。
- 系统**不会自动删除** `Result/` 中以前运行留下的其他格式文件。例如先选过 `6`，再选 `3`，旧的 `.txt`、`.docx`、`.html`、`.md` 仍然在目录里，但本次只更新了 `.pdf`。想只看到 PDF，可手动删掉旧结果，或先清空 `Result/`。
- 输入了非数字、超范围数字或只有空格时，会提示 `输入无效，请输入 1-6 的数字。` 并重新等待输入。
- 如果运行配置关闭了控制台标准输入或输入流提前结束，会抛出 `IOException: 控制台输入已结束，未选择导出格式。`；正常在 IDEA Run 控制台输入编号即可。
- 如果要在命令行运行测试，可在项目根目录执行（确保 `JAVA_HOME` 指向 JDK 17+，且 `mvn` 在 PATH 中）：

```text
mvn clean test
```

## 五、三种输入怎么读取

| 输入 | 读取方式 | 边界 |
| --- | --- | --- |
| `.txt` | 按下面约定的轻量格式解析段落和表格 | 不是完整 Markdown 解析器 |
| `.docx` | 读取 Word 正文顶层的段落和表格，保持它们在正文里的先后顺序 | 必须是有效的 `.docx`（OOXML）；不是把 `.doc` 改后缀 |
| `.pdf` | 提取可复制的文本，按位置排序后拆成非空行，每行一个段落 | 只提取文字，不还原段落语义和表格；不是扫描件 OCR |

### 1. TXT 轻量格式

以 UTF-8 保存一个 `.txt` 文件（例如自行创建 `input/document.txt`），规则如下：

- **段落**：每个非空行是一个段落，去掉行首尾空白；空行只用于分隔，不生成空段落。
- **表格**：连续以 `|` 开头并以 `|` 结尾的行组成一张表格。第一行是表头，第二行是分隔行，后面至少有一行数据，各行列数必须与表头一致。
- **分隔行**：每列至少 3 个 `-`，例如 `| --- | --- |`；也支持 `:---`、`---:` 标记对齐（只读取列数据，不改变样式）。
- **单元格转义**：用 `|` 分隔，两端空白自动去掉。竖线写成 `\|`，反斜杠写成 `\\`，单元格内的换行写成 `\n`。普通段落按整行读取，里面的 `|` 不需要转义。

```text
| 角色 | 职责 |
| --- | --- |
| 访问者 | 定义对文档元素的操作 |
| 文档元素 | 提供 accept 方法 |
```

`# 标题`、`**加粗**` 等写法在这里只是普通段落文本；这些符号原样出现在 Markdown 输出中时，仍可能被 Markdown 预览器当作语法。UTF-8 BOM 会被忽略，Windows 的 CRLF 换行也能读取。

### 2. Word `.docx`

使用 Apache POI 的 `XWPFDocument` 遍历正文顶层元素：

- 非空 `XWPFParagraph` 转成段落，文字去掉首尾空白；空段落跳过。
- `XWPFTable` 转成表格：第一行是表头，其余行是数据；单元格文字去掉首尾空白。空表跳过；合并单元格等原因导致某行单元格数量不足时，在行尾补空字符串，列数按最多的一行对齐。
- 支持正文里的普通文字、中文和普通表格。**不保留**字体、字号、颜色、加粗、图片、文本框、页眉页脚等排版；这些不属于本示例的文档模型。`input/Test.docx` 是最简单的 DOCX 输入样例，读取出的仍是同一个段落/表格模型。

### 3. PDF

使用 Apache PDFBox 的 `PDFTextStripper` 读取，并开启按位置排序：

- 每个非空文本行转换成一个 `Paragraph`，然后走同一套访问者导出，PDF 输入也可以导出成 TXT、Word 或其他格式。PDF 页面的自动换行可能被拆成多个段落，表格的列也可能被拆散；这是只提取文字、不重建结构的正常表现。
- 有效 PDF 但没有任何可提取文字时，例如扫描件或纯图片 PDF，会报错并说明暂不支持 OCR。
- 加密或损坏的 PDF 无法读取，会给出“请确认文件未加密且是有效的 PDF”的错误提示。
- PDF 输入同理：把任何含可复制文字且未加密的 PDF 放进 `input/` 即可演示。仓库没有附带 PDF 样例。

### 4. 批量规则与报错

- 只扫描 `input/` 第一层，不递归子目录；扩展名不区分大小写。
- 支持 `.txt`、`.docx`、`.pdf`，其他文件忽略；以 `~$` 开头的 Office 临时锁文件也忽略。
- 文件按文件名排序后依次读取、导出。若没有任何支持的文件，会报错说明 `input` 中没有可处理的文件。
- 输出文件名取输入文件去掉最后一个扩展名后的部分。**不同输入的主文件名不能相同（忽略大小写）**，例如 `a.txt` 和 `a.pdf` 都会写 `a.txt` 或 `a.pdf` 等输出，系统会在读取阶段报错，请改名。
- `Main` 会先校验、读取全部输入，再让你选择格式；读取失败、输出重名或导出异常时不会为本次运行写出半批文件。之前已经存在的旧结果不会自动删除。
- 每次导出使用新的访问者实例，避免上一份文档的内容残留。写入格式均为二进制或 UTF-8 文本，重复运行会覆盖所选格式的同名输出。

## 六、五种输出格式与“自选格式”的实现

| 编号 | 控制台名称 | 访问者 | 输出特征 |
| --- | --- | --- | --- |
| 1 | 纯文本 (`.txt`) | `TxtExportVisitor` | UTF-8；段落之间空行；表格为竖线格式，单元格转义反斜杠、竖线、换行；可再次作为 TXT 输入 |
| 2 | Word 文档 (`.docx`) | `DocxExportVisitor` | 真实可打开的 Word；正文 11pt；表头 10pt 加粗、浅蓝底 `DCE6F1`，表格有实线边框；单元格换行是 Word 换行 |
| 3 | PDF 文档 (`.pdf`) | `PdfExportVisitor` | A4 排版；嵌入中文字体子集；正文自动换行，表格自动分页并在新页重复表头；无可用字形的符号降级为 `?` |
| 4 | HTML 网页 (`.html`) | `HtmlExportVisitor` | 带样式和表格边框的完整 HTML，文本做 HTML 实体转义 |
| 5 | Markdown (`.md`) | `MarkdownExportVisitor` | 段落直接输出；表格竖线转义、反斜杠转义、换行转为 `<br>` |

### 控制台怎样把选择变成访问者

```text
ConsoleExportMenu.choose(...)  →  得到 List<ExportFormat>（单选 1 项，全部导出 5 项）
Main 遍历每篇文档、每个选中的 ExportFormat
  →  ExportFormat.newVisitor() 得到全新的具体访问者
  →  document.accept(visitor) 让每个元素调用对应的 visit 方法
  →  visitor.getResult() 得到最终字节
  →  全部成功后写入 Result/
```

每次选择都新建访问者，所以选“全部导出”时五种格式互不污染。`ExportFormat` 用方法引用（如 `TxtExportVisitor::new`）作为工厂，把“显示名、扩展名、访问者”放在同一个枚举项里。

### TXT、DOCX、PDF 的细节和边界

- **TXT 输出**：表格中的 `|` 写成 `\|`，`\` 写成 `\\`，单元格内换行写成字面 `\n`；普通段落里的竖线不需要转义。生成的 TXT 可以再次放入 `input/` 读取。
- **DOCX 输出**：使用 Apache POI 创建真实的 `XWPFDocument`，不是改后缀。段落和表格顺序与模型一致。样式有意保持简单，不模拟原 Word 输入里的字体、图片、页眉页脚等富文本。
- **PDF 输出**：使用 Apache PDFBox 的 `PDDocument` 和 `PDPageContentStream` 直接排版，不需要浏览器或 Office。支持 A4 页面、中英文文本换行、表格网格、表头和跨页表头。它是教学用的基础排版，不是完整排版引擎；不支持图片、超链接、复杂富文本。
- **PDF 中文字体**：默认在 `%WINDIR%\Fonts`（找不到该环境变量时用 `C:\Windows\Fonts`）按顺序查找 `simhei.ttf`、`simfang.ttf`、`simkai.ttf`、`Deng.ttf`，找到第一个可用的并子集嵌入。若系统没有这些字体，可给 JVM 增加启动参数指定一个中文 TrueType `.ttf` 字体：

```text
-Ddocument.export.pdf.font=C:\Windows\Fonts\simhei.ttf
```

  在 IDEA 中是 **Run → Edit Configurations → Modify options → Add VM options**，填入这一行。若仍找不到字体或字体无法解析，生成 PDF 会给出中文错误，且本次运行不会写出半批输出。emoji 等字体不支持的字符不会让导出失败，会以 `?` 输出。
- **PDF 分页**：段落放不下时换页；表格一行放不下时该行拆到下一页；新页会先重复表头再继续数据。每个文档独立排版。
- **HTML / Markdown**：仍然只生成文本内容。HTML 可直接用浏览器打开；Markdown 可在支持 Markdown 的编辑器中预览。

## 七、控制台输出与错误提示

使用自带的 `input/Test.docx` 并选择“全部导出”时，IDEA Run 控制台在菜单之后会打印类似内容（路径随项目位置变化）：

```text
已读取文档：<项目根目录>\input\Test.docx
  纯文本 文件已保存：<项目根目录>\Result\Test.txt
  Word 文档 文件已保存：<项目根目录>\Result\Test.docx
  PDF 文档 文件已保存：<项目根目录>\Result\Test.pdf
  HTML 网页 文件已保存：<项目根目录>\Result\Test.html
  Markdown 文件已保存：<项目根目录>\Result\Test.md
导出完成：共处理 1 个文档，导出 5 个文件。
```

读取失败时，IDEA 控制台会显示异常和原因，例如：

- `读取 DOCX 失败：请确认文件是有效的 Word .docx 文档（<文件名>）`
- `读取 PDF 失败：请确认文件未加密且是有效的 PDF（<文件名>）`
- `未能从 PDF 中提取出文字，可能是扫描件或纯图片 PDF，本系统暂不支持 OCR（<文件名>）`
- TXT 解析错误会给出具体行号；输入文件移除扩展名后重名也会指明是哪两个文件。
- PDF 输出缺少中文字体时会说明需要 Windows 自带字体或 `-Ddocument.export.pdf.font` 参数。

## 八、验证与自动测试

`src/test/java` 使用 JUnit 5，在临时目录生成独立样例并测试，不依赖 `input/` 或 `Result/` 当前文件内容。共 **16 个测试**：

- `DocumentReaderTest`（5 个）：TXT 大写扩展名/BOM/CRLF/转义；真实 DOCX 的顺序读取；动态生成 PDF 的文字提取；空白 PDF 的 OCR 报错；不支持扩展名与缺失文件。
- `ConsoleExportMenuTest`（4 个）：数字 `1`～`5` 各选中唯一格式；`6` 按顺序选中全部五种；非法输入提示并重试；输入结束给出明确异常。
- `ExportVisitorTest`（4 个）：TXT 转义及重新读回；DOCX 的实际段落/表格/表头样式并重新读回；PDF 可提取中文且 emoji 降级不失败；长文自动分页和表格跨页重复表头。
- `MainTest`（3 个）：分别只选五种格式中的任意一种时，结果目录只有对应格式；编号 `3` 端到端生成含中文的 PDF；编号 `6` 为每个文档生成五种格式。

最近一次在项目根目录的验证结果：`mvn clean test` 得到 `Tests run: 16, Failures: 0, Errors: 0, Skipped: 0`、`BUILD SUCCESS`；另外用真实 `Main` 的独立副本分别输入 `1`～`6`，每次退出码为 0 且输出文件集合符合预期，输入 `abc`、`0` 后再输入 `3` 会重试并只生成 PDF。

Swing 桌面版也做了实际运行验证：在隔离测试目录中（2 个输入文档）用真实 `javaw` 启动窗口，初始扫描显示 2 个文档；默认全选 5 种格式时按钮显示“开始导出（10 个文件）”；触发导出后 `target/gui-test/Result/` 实际生成每个文档的 `.txt`、`.docx`、`.pdf`、`.html`、`.md` 共 10 个文件，界面显示绿色完成状态且 `stderr` 为空，截图见 [docs/gui-completed.png](docs/gui-completed.png)。目前 16 个 JUnit 测试覆盖的是共享导出服务、访问者、读取器和控制台入口，尚未添加 Swing 组件的自动化测试；桌面交互（添加/移除、改输出目录、失败弹窗等）属于手工验证范围。

## 九、怎么扩展，以及本例的边界

- **新增导出格式（例如 JSON）**：新建一个实现 `DocumentVisitor` 的类，在 `ExportFormat` 中增加枚举项，然后菜单会自动出现一个新编号。元素类、`Document`、三种输入读取器都不用改。若编号总数变化，菜单中的“全部导出”会自动把新格式包含进去。
- **新增文档元素（例如标题、图片）**：这是访问者模式的代价。需要给 `DocumentVisitor` 增加新重载，并修改所有已有具体访问者；若元素种类频繁变化，这个模式不一定合适。若新元素还要从 Word、PDF 读取，也需让相应读取器生成它。
- 读取器把不同来源统一成 `Document`，是输入侧的适配；访问者不知道输入来自 TXT、Word 还是 PDF。它们共同服务于“同一文档模型，多种导出算法”这个小例子。
- 这是配合课堂示例的基础演示：桌面端是轻量 Swing，没有 Web 前端、数据库、模板引擎或完整排版引擎。PDF 生成依赖 Windows 字体目录中的中文 TrueType 字体，或通过 `-Ddocument.export.pdf.font=...` 指定字体；不能生成扫描件或读取时做 OCR。
- 不支持输入 `.doc`（旧格式）、图片、加密 PDF；DOCX/PDF 输入只读取文字内容并转换为段落/表格，不保留原排版；输出 DOCX/PDF 也只生成本系统的基础样式。

## 十、参考资料

- 用户提供的 PPT《Java设计模式 - 13 - 1.ppt》，第 1～14 页：访问者模式定义、五种角色及学生录用示例；设计时保留了其中的五角色结构和 `accept` / `visit` 写法。
- [CSDN：Java 设计模式心法之第24篇 - 访问者 (Visitor) - 在不修改结构的前提下增加新操作](https://blog.csdn.net/QIU176161650/article/details/147387078)：用文档中的段落、图片、表格说明访问者模式、角色和双重分派，并给出文档处理的思考题；本系统将其简化为段落和表格两种元素、五种具体导出访问者。
- [CSDN 检索结果：当你的对象结构拒绝修改时，访问者模式是如何破局的？](https://blog.csdn.net/qq_35249342/article/details/146940066)、[CSDN 检索结果：设计模式 - 行为型 - 访问者模式（Visitor Pattern）](https://blog.csdn.net/csdn_tom_168/article/details/148412889)：检索摘要同样提到 `ExportVisitor`、`TextElement` 和 HTML/Markdown 导出，用来确认文档导出是访问者模式的典型应用场景；完整页面未能抓取。
