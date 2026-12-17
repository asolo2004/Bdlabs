import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.*;
import java.util.*;

public class FileHashDB {
    public static final int NUM_BUCKETS = 65536;
    private static final int BUCKET_SIZE = 8;
    private static final long INDEX_FILE_SIZE = (long) NUM_BUCKETS * BUCKET_SIZE;

    private Path dataPath;
    private Path indexPath;
    private RandomAccessFile dataFile;
    private RandomAccessFile indexFile;
    private boolean open = false;

    private interface RecordConsumer {
        void accept(OrderRecord r) throws IOException;
    }

    public boolean isOpen() { return open; }
    public Path getDataPath() { return dataPath; }

    private static Path indexPathFor(Path dataPath) {
        return Paths.get(dataPath.toString() + ".idx");
    }

    public void create(Path dataPath) throws IOException {
        close();
        this.dataPath = dataPath;
        this.indexPath = indexPathFor(dataPath);

        Files.deleteIfExists(dataPath);
        Files.deleteIfExists(indexPath);

        dataFile = new RandomAccessFile(dataPath.toFile(), "rw");
        indexFile = new RandomAccessFile(indexPath.toFile(), "rw");

        byte[] chunk = new byte[4096];
        Arrays.fill(chunk, (byte) 0xFF);
        long remaining = INDEX_FILE_SIZE;
        while (remaining > 0) {
            int toWrite = (int) Math.min(chunk.length, remaining);
            indexFile.write(chunk, 0, toWrite);
            remaining -= toWrite;
        }
        open = true;
    }

    public void open(Path dataPath) throws IOException {
        close();
        this.dataPath = dataPath;
        this.indexPath = indexPathFor(dataPath);

        if (!Files.exists(dataPath) || !Files.exists(indexPath)) {
            throw new IOException("Файлы БД не найдены: " + dataPath);
        }
        dataFile = new RandomAccessFile(dataPath.toFile(), "rw");
        indexFile = new RandomAccessFile(indexPath.toFile(), "rw");
        open = true;
    }

    public void close() throws IOException {
        if (dataFile != null) { dataFile.close(); dataFile = null; }
        if (indexFile != null) { indexFile.close(); indexFile = null; }
        open = false;
    }

    public void delete() throws IOException {
        Path dp = dataPath;
        Path ip = indexPath;
        close();
        if (dp != null) Files.deleteIfExists(dp);
        if (ip != null) Files.deleteIfExists(ip);
    }

    public void clear() throws IOException {
        requireOpen();
        dataFile.setLength(0);
        indexFile.seek(0);
        byte[] chunk = new byte[4096];
        Arrays.fill(chunk, (byte) 0xFF);
        long remaining = INDEX_FILE_SIZE;
        while (remaining > 0) {
            int toWrite = (int) Math.min(chunk.length, remaining);
            indexFile.write(chunk, 0, toWrite);
            remaining -= toWrite;
        }
        if (indexFile.length() > INDEX_FILE_SIZE) {
            indexFile.setLength(INDEX_FILE_SIZE);
        }
    }

    public void save() throws IOException {
        requireOpen();
        dataFile.getFD().sync();
        indexFile.getFD().sync();
    }

    private void requireOpen() {
        if (!open) throw new IllegalStateException("БД не открыта");
    }

    private int bucketFor(int id) {
        int h = id * 0x9E3779B9;
        return (h ^ (h >>> 16)) & (NUM_BUCKETS - 1);
    }

    private long readBucket(int b) throws IOException {
        indexFile.seek((long) b * BUCKET_SIZE);
        return indexFile.readLong();
    }

    private void writeBucket(int b, long offset) throws IOException {
        indexFile.seek((long) b * BUCKET_SIZE);
        indexFile.writeLong(offset);
    }

    private OrderRecord readRecord(long offset) throws IOException {
        byte[] buf = new byte[OrderRecord.RECORD_SIZE];
        dataFile.seek(offset);
        dataFile.readFully(buf);
        ByteBuffer bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
        return OrderRecord.readFrom(bb);
    }

    private void writeRecord(long offset, OrderRecord rec) throws IOException {
        ByteBuffer bb = ByteBuffer.allocate(OrderRecord.RECORD_SIZE).order(ByteOrder.LITTLE_ENDIAN);
        rec.writeTo(bb);
        dataFile.seek(offset);
        dataFile.write(bb.array());
    }

    private long appendRecord(OrderRecord rec) throws IOException {
        long length = dataFile.length();
        long offset = (length / OrderRecord.RECORD_SIZE) * OrderRecord.RECORD_SIZE;
        writeRecord(offset, rec);
        return offset;
    }

    public boolean insert(OrderRecord rec) throws IOException {
        requireOpen();
        int b = bucketFor(rec.orderId);
        long head = readBucket(b);

        long cur = head;
        while (cur != -1) {
            OrderRecord existing = readRecord(cur);
            if (existing.orderId == rec.orderId) return false;
            cur = existing.next;
        }

        rec.next = head;
        long offset = appendRecord(rec);
        writeBucket(b, offset);
        return true;
    }

    public OrderRecord findByKey(int id) throws IOException {
        requireOpen();
        int b = bucketFor(id);
        long cur = readBucket(b);
        while (cur != -1) {
            OrderRecord rec = readRecord(cur);
            if (rec.orderId == id) return rec;
            cur = rec.next;
        }
        return null;
    }

    public boolean deleteByKey(int id) throws IOException {
        requireOpen();
        int b = bucketFor(id);
        long cur = readBucket(b);
        long prev = -1;
        while (cur != -1) {
            OrderRecord rec = readRecord(cur);
            if (rec.orderId == id) {
                if (prev == -1) {
                    writeBucket(b, rec.next);
                } else {
                    OrderRecord prevRec = readRecord(prev);
                    prevRec.next = rec.next;
                    writeRecord(prev, prevRec);
                }
                rec.orderId = -1;
                rec.next = -1;
                writeRecord(cur, rec);
                return true;
            }
            prev = cur;
            cur = rec.next;
        }
        return false;
    }

    private void forEachRecord(RecordConsumer consumer) throws IOException {
        final int CHUNK = 4096;
        byte[] chunk = new byte[CHUNK];
        int bucketsPerChunk = CHUNK / BUCKET_SIZE;
        indexFile.seek(0);

        for (int chunkStart = 0; chunkStart < NUM_BUCKETS; chunkStart += bucketsPerChunk) {
            int bucketsInThisChunk = Math.min(bucketsPerChunk, NUM_BUCKETS - chunkStart);
            int bytesToRead = bucketsInThisChunk * BUCKET_SIZE;
            indexFile.readFully(chunk, 0, bytesToRead);

            // BIG_ENDIAN по умолчанию — как пишет RandomAccessFile.writeLong
            ByteBuffer bb = ByteBuffer.wrap(chunk, 0, bytesToRead);
            for (int i = 0; i < bucketsInThisChunk; i++) {
                long cur = bb.getLong(i * BUCKET_SIZE);
                while (cur != -1) {
                    OrderRecord rec = readRecord(cur);
                    consumer.accept(rec);
                    cur = rec.next;
                }
            }
        }
    }

    public List<OrderRecord> getAll() throws IOException {
        requireOpen();
        List<OrderRecord> results = new ArrayList<>();
        forEachRecord(rec -> {
            if (rec.orderId > 0) results.add(rec);
        });
        return results;
    }

    public List<OrderRecord> findByField(String field, String value) throws IOException {
        requireOpen();
        if (field.equals("order_id")) {
            try {
                OrderRecord r = findByKey(Integer.parseInt(value));
                List<OrderRecord> res = new ArrayList<>();
                if (r != null) res.add(r);
                return res;
            } catch (NumberFormatException e) {
                return Collections.emptyList();
            }
        }
        List<OrderRecord> results = new ArrayList<>();
        forEachRecord(rec -> {
            if (rec.orderId > 0 && matchesField(rec, field, value)) results.add(rec);
        });
        return results;
    }

    public int deleteByField(String field, String value) throws IOException {
        requireOpen();
        if (field.equals("order_id")) {
            try {
                return deleteByKey(Integer.parseInt(value)) ? 1 : 0;
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        List<Integer> ids = new ArrayList<>();
        forEachRecord(rec -> {
            if (rec.orderId > 0 && matchesField(rec, field, value)) ids.add(rec.orderId);
        });
        int count = 0;
        for (int id : ids) {
            if (deleteByKey(id)) count++;
        }
        return count;
    }

    public boolean update(OrderRecord rec) throws IOException {
        requireOpen();
        int b = bucketFor(rec.orderId);
        long cur = readBucket(b);
        while (cur != -1) {
            OrderRecord existing = readRecord(cur);
            if (existing.orderId == rec.orderId) {
                rec.next = existing.next;
                writeRecord(cur, rec);
                return true;
            }
            cur = existing.next;
        }
        return false;
    }

    private boolean matchesField(OrderRecord rec, String field, String value) {
        switch (field) {
            case "order_id":    return String.valueOf(rec.orderId).equals(value);
            case "order_date":  return String.valueOf(rec.orderDate).equals(value);
            case "status":      return rec.status != null && rec.status.equals(value);
            case "amount":
                try { return Math.abs(rec.amount - Double.parseDouble(value)) < 1e-6; }
                catch (NumberFormatException e) { return false; }
            case "is_paid": {
                String v = value.trim().toLowerCase();
                boolean b = v.equals("true") || v.equals("1") || v.equals("да") || v.equals("yes");
                return rec.isPaid == b;
            }
            default: return false;
        }
    }

    public void backup() throws IOException {
        requireOpen();
        Path bakData = Paths.get(dataPath.toString() + ".bak");
        Path bakIdx = Paths.get(indexPath.toString() + ".bak");
        Files.copy(dataPath, bakData, StandardCopyOption.REPLACE_EXISTING);
        Files.copy(indexPath, bakIdx, StandardCopyOption.REPLACE_EXISTING);
    }

    public void restore() throws IOException {
        if (dataPath == null || indexPath == null)
            throw new IllegalStateException("Путь БД не задан");
        Path bakData = Paths.get(dataPath.toString() + ".bak");
        Path bakIdx = Paths.get(indexPath.toString() + ".bak");
        if (!Files.exists(bakData) || !Files.exists(bakIdx))
            throw new IOException("Backup-файлы не найдены");
        close();
        Files.copy(bakData, dataPath, StandardCopyOption.REPLACE_EXISTING);
        Files.copy(bakIdx, indexPath, StandardCopyOption.REPLACE_EXISTING);
        open(dataPath);
    }
}