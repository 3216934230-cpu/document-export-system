/**
 * 抽象元素：声明接受访问者的方法。
 */
public abstract class DocumentElement {
    public abstract void accept(DocumentVisitor visitor);
}
