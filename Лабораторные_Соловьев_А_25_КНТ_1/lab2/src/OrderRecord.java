import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public class OrderRecord {
    public static final int RECORD_SIZE = 64;
    public static final int STATUS_MAX_BYTES = 32;

    public int orderId;
    public int orderDate;
    public String status;
    public double amount;
    public boolean isPaid;
    public long next;

    public OrderRecord() {
        this.status = "";
        this.next = -1;
    }

    public OrderRecord(int orderId, int orderDate, String status, double amount, boolean isPaid) {
        this.orderId = orderId;
        this.orderDate = orderDate;
        this.status = status;
        this.amount = amount;
        this.isPaid = isPaid;
        this.next = -1;
    }

    public void writeTo(ByteBuffer buf) {
        buf.putInt(0, orderId);
        buf.putInt(4, orderDate);
        for (int i = 0; i < STATUS_MAX_BYTES; i++) buf.put(8 + i, (byte) 0);
        byte[] sb = (status == null ? "" : status).getBytes(StandardCharsets.UTF_8);
        int len = Math.min(sb.length, STATUS_MAX_BYTES);
        for (int i = 0; i < len; i++) buf.put(8 + i, sb[i]);
        buf.putDouble(40, amount);
        buf.put(48, (byte) (isPaid ? 1 : 0));
        // 49..55 padding
        buf.putLong(56, next);
    }

    public static OrderRecord readFrom(ByteBuffer buf) {
        OrderRecord r = new OrderRecord();
        r.orderId = buf.getInt(0);
        r.orderDate = buf.getInt(4);
        byte[] sb = new byte[STATUS_MAX_BYTES];
        for (int i = 0; i < STATUS_MAX_BYTES; i++) sb[i] = buf.get(8 + i);
        int len = 0;
        while (len < STATUS_MAX_BYTES && sb[len] != 0) len++;
        r.status = new String(sb, 0, len, StandardCharsets.UTF_8);
        r.amount = buf.getDouble(40);
        r.isPaid = buf.get(48) != 0;
        r.next = buf.getLong(56);
        return r;
    }

    @Override
    public String toString() {
        return String.format("Order[id=%d, date=%d, status=%s, amount=%.2f, paid=%s]",
                orderId, orderDate, status, amount, isPaid);
    }
}