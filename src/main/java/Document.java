import java.util.ArrayList;
import java.util.List;

/**
 * 对象结构：保存文档元素，并把访问者依次交给每个元素。
 */
public class Document {
    private final List<DocumentElement> elements = new ArrayList<>();

    public void addElement(DocumentElement element) {
        elements.add(element);
    }

    public void accept(DocumentVisitor visitor) {
        for (DocumentElement element : elements) {
            element.accept(visitor);
        }
    }
}
