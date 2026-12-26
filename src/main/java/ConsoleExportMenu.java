import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 控制台格式菜单：读取用户输入的编号，返回本次要使用的导出格式。
 * 输入输出对象由外部传入，便于在 IDEA 控制台使用，也便于单元测试。
 */
public final class ConsoleExportMenu {
    private ConsoleExportMenu() {
    }

    public static List<ExportFormat> choose(BufferedReader input, PrintStream output) throws IOException {
        ExportFormat[] formats = ExportFormat.values();
        int allOption = formats.length + 1;

        while (true) {
            output.println();
            output.println("请选择导出格式：");
            for (int i = 0; i < formats.length; i++) {
                ExportFormat format = formats[i];
                output.println("  " + (i + 1) + ". " + format.getLabel()
                        + " (." + format.getExtension() + ")");
            }
            output.println("  " + allOption + ". 全部导出（上述 " + formats.length + " 种格式）");
            output.print("请输入编号 1-" + allOption + "：");
            output.flush();

            String line = input.readLine();
            if (line == null) {
                throw new IOException("控制台输入已结束，未选择导出格式。");
            }
            String choice = line.strip();
            if (choice.equals(String.valueOf(allOption))) {
                return List.of(formats);
            }
            for (int i = 0; i < formats.length; i++) {
                if (choice.equals(String.valueOf(i + 1))) {
                    List<ExportFormat> selected = new ArrayList<>();
                    selected.add(formats[i]);
                    return selected;
                }
            }
            output.println("输入无效，请输入 1-" + allOption + " 的数字。");
        }
    }
}
