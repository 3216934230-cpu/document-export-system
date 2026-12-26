/**
 * 具体元素：段落。
 */
public class Paragraph extends DocumentElement {
    private final String text;

    public Paragraph(String text) {
        this.text = text;
    }

    public String getText() {
        return text;
    }

    @Override
    public void accept(DocumentVisitor visitor) {
        // 第二次分派：把自己交给访问者，由访问者选择处理段落的方法。
        visitor.visit(this);
    }
}
