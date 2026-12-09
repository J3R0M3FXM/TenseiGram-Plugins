package org.telegram.messenger;

import java.io.*;
import java.util.*;

/** Bounded metadata only: no captions, media, gallery paths or authentication data. */
public final class TenseiStoryHistory {
    public static final int MAX_RECORDS = 300;
    public static final int MAX_BYTES = 256 * 1024;
    private static final int MAGIC = 0x50534831;
    public static final class Record {
        public long key, owner, target, scheduled, started, posted, confirmed, updated;
        public int storyId;
        public String status = "", detail = "";
    }
    public static synchronized ArrayList<Record> read(File file) throws IOException {
        ArrayList<Record> result = new ArrayList<>();
        if (!file.exists()) return result;
        if (file.length() > MAX_BYTES) throw new IOException("History Size Limit");
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            if (in.readInt() != MAGIC) throw new IOException("Invalid Story History");
            int count = in.readInt();
            if (count < 0 || count > MAX_RECORDS) throw new IOException("Invalid History Count");
            for (int i = 0; i < count; i++) {
                Record r = new Record();
                r.key=in.readLong(); r.owner=in.readLong(); r.target=in.readLong();
                r.scheduled=in.readLong(); r.started=in.readLong(); r.posted=in.readLong();
                r.confirmed=in.readLong(); r.updated=in.readLong(); r.storyId=in.readInt();
                r.status=in.readUTF(); r.detail=in.readUTF(); result.add(r);
            }
            if (in.read() != -1) throw new IOException("Invalid History Tail");
        }
        return result;
    }
    public static synchronized void upsert(File file, Record record) throws IOException {
        if (record.owner <= 0 || record.key == 0) throw new IOException("Invalid History Owner");
        ArrayList<Record> records = read(file);
        records.removeIf(r -> r.owner == record.owner && r.key == record.key);
        records.add(record);
        records.sort((a,b) -> Long.compare(b.updated,a.updated));
        while (records.size() > MAX_RECORDS) records.remove(records.size()-1);
        write(file, records);
    }
    public static synchronized void clear(File file, long owner) throws IOException {
        ArrayList<Record> records = read(file);
        records.removeIf(r -> r.owner == owner);
        write(file,records);
    }
    private static String limited(String text) {
        if (text == null) return "";
        return text.length() > 100 ? text.substring(0,100) : text;
    }
    private static void write(File file, ArrayList<Record> records) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(MAGIC); out.writeInt(records.size());
            for (Record r : records) {
                out.writeLong(r.key); out.writeLong(r.owner); out.writeLong(r.target);
                out.writeLong(r.scheduled); out.writeLong(r.started); out.writeLong(r.posted);
                out.writeLong(r.confirmed); out.writeLong(r.updated); out.writeInt(r.storyId);
                out.writeUTF(limited(r.status)); out.writeUTF(limited(r.detail));
            }
        }
        if (bytes.size() > MAX_BYTES) throw new IOException("History Size Limit");
        File parent=file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot Create History Directory");
        File temp=new File(parent,file.getName()+".new");
        try {
            try (FileOutputStream out=new FileOutputStream(temp)) { bytes.writeTo(out); out.getFD().sync(); }
            if (!temp.renameTo(file)) throw new IOException("Cannot Save Story History");
        } finally { if (temp.exists()) temp.delete(); }
    }
    public static long differenceSeconds(Record record) {
        if (record.posted <= 0) throw new IllegalStateException("Posting Time Unavailable");
        return (record.posted-record.scheduled)/1000;
    }
    private TenseiStoryHistory() {}
}
