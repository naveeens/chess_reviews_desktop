package android.database;

import java.io.Closeable;
import java.util.List;

/** A query's rows, read whole when it runs. Java, so getString is a platform type as it is on Android. */
public class Cursor implements Closeable {
    private final List<String> columns;
    private final List<Object[]> rows;
    private int pos = -1;

    public Cursor(List<String> columns, List<Object[]> rows) { this.columns = columns; this.rows = rows; }

    public int getCount() { return rows.size(); }
    public String[] getColumnNames() { return columns.toArray(new String[0]); }
    public boolean moveToNext() { if (pos < rows.size()) pos++; return pos < rows.size(); }
    public boolean moveToFirst() { pos = 0; return !rows.isEmpty(); }
    public boolean moveToPosition(int p) { pos = p; return p >= 0 && p < rows.size(); }
    public int getColumnIndex(String name) {
        for (int i = 0; i < columns.size(); i++) if (columns.get(i).equalsIgnoreCase(name)) return i;
        return -1;
    }
    public int getColumnIndexOrThrow(String name) {
        int i = getColumnIndex(name);
        if (i < 0) throw new IllegalArgumentException("no column " + name);
        return i;
    }
    private Object v(int i) { return rows.get(pos)[i]; }
    public boolean isNull(int i) { return v(i) == null; }
    public String getString(int i) { Object x = v(i); return x == null ? null : (x instanceof byte[] ? new String((byte[]) x) : x.toString()); }
    public long getLong(int i) {
        Object x = v(i);
        if (x == null) return 0;
        if (x instanceof Number) return ((Number) x).longValue();
        try { return (long) Double.parseDouble(x.toString()); } catch (NumberFormatException e) { return 0; }
    }
    public int getInt(int i) { return (int) getLong(i); }
    public short getShort(int i) { return (short) getLong(i); }
    public double getDouble(int i) {
        Object x = v(i);
        if (x == null) return 0;
        if (x instanceof Number) return ((Number) x).doubleValue();
        try { return Double.parseDouble(x.toString()); } catch (NumberFormatException e) { return 0; }
    }
    public float getFloat(int i) { return (float) getDouble(i); }
    public byte[] getBlob(int i) { Object x = v(i); return x instanceof byte[] ? (byte[]) x : null; }
    @Override public void close() {}
}
