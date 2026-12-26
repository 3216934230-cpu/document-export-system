import java.io.IOException;

/**
 * 抽象访问者：为每一种具体元素声明一个 visit 方法。
 * 所有导出格式都返回可写入文件的字节；文本格式在访问者内部按 UTF-8 编码。
 */
public interface DocumentVisitor {
    void visit(Paragraph paragraph);

    void visit(Table table);

    byte[] getResult() throws IOException;
}
