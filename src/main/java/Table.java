/**
 * 具体元素：表格。第一行由 headers 保存，其余行由 rows 保存。
 */
public class Table extends DocumentElement {
    private final String[] headers;
    private final String[][] rows;

    public Table(String[] headers, String[][] rows) {
        if (headers == null || headers.length == 0) {
            throw new IllegalArgumentException("表格至少需要一列表头");
        }
        if (rows == null) {
            throw new IllegalArgumentException("表格数据不能为空");
        }

        this.headers = headers.clone();
        this.rows = new String[rows.length][];
        for (int i = 0; i < rows.length; i++) {
            if (rows[i] == null || rows[i].length != headers.length) {
                throw new IllegalArgumentException("第 " + (i + 1) + " 行的列数与表头不一致");
            }
            this.rows[i] = rows[i].clone();
        }
    }

    public String[] getHeaders() {
        return headers.clone();
    }

    public String[][] getRows() {
        String[][] copy = new String[rows.length][];
        for (int i = 0; i < rows.length; i++) {
            copy[i] = rows[i].clone();
        }
        return copy;
    }

    @Override
    public void accept(DocumentVisitor visitor) {
        visitor.visit(this);
    }
}
