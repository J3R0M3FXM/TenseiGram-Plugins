package org.telegram.messenger;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Bounded plain-text revisions. No media, attachments or Android dependencies. */
public final class TenseiEditHistoryData {
    public static final int MAX_REVISIONS = 8;
    public static final int MAX_TEXT = 2048;
    public static final class Revision {
        public final String text, digest;
        public final int date;
        public final boolean original, truncated;
        private Revision(String text, String digest, int date, boolean original, boolean truncated) {
            this.text=text; this.digest=digest; this.date=date; this.original=original; this.truncated=truncated;
        }
    }
    public static Revision revision(String text, int date, boolean original) {
        if (text == null) text="";
        try {
            byte[] bytes=MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder digest=new StringBuilder();
            for(byte b:bytes) digest.append(String.format(Locale.ROOT,"%02x",b & 255));
            int end=Math.min(text.length(),MAX_TEXT);
            if(end<text.length() && end>0 && Character.isHighSurrogate(text.charAt(end-1))) end--;
            return new Revision(text.substring(0,end),digest.toString(),date,original,end<text.length());
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    public static void append(List<Revision> revisions, Revision next) {
        if(!revisions.isEmpty() && revisions.get(revisions.size()-1).digest.equals(next.digest)) return;
        revisions.add(next);
        // Keep the earliest known text and the most recent changes.
        while(revisions.size()>MAX_REVISIONS) revisions.remove(1);
    }
    public static String encode(List<Revision> revisions) throws IOException {
        if(revisions.size()>MAX_REVISIONS) throw new IOException("Too many revisions");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        out.writeInt(1);out.writeInt(revisions.size());
        for(Revision r:revisions) {
            out.writeUTF(r.text);out.writeUTF(r.digest);out.writeInt(r.date);
            out.writeBoolean(r.original);out.writeBoolean(r.truncated);
        }
        out.close();return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }
    public static ArrayList<Revision> decode(String encoded) throws IOException {
        ArrayList<Revision> result=new ArrayList<>();
        if(encoded==null || encoded.isEmpty()) return result;
        if(encoded.length()>100000) throw new IOException("Oversized history");
        try {
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(encoded)));
            if(in.readInt()!=1) throw new IOException("Unsupported history version");
            int count=in.readInt();if(count<0 || count>MAX_REVISIONS) throw new IOException("Invalid revision count");
            for(int i=0;i<count;i++) {
                String text=in.readUTF(),digest=in.readUTF();int date=in.readInt();
                boolean original=in.readBoolean(),truncated=in.readBoolean();
                if(text.length()>MAX_TEXT || !digest.matches("[0-9a-f]{64}")) throw new IOException("Invalid revision");
                result.add(new Revision(text,digest,date,original,truncated));
            }
            if(in.available()!=0) throw new IOException("Unexpected history data");
            return result;
        } catch(IllegalArgumentException e) { throw new IOException("Invalid history encoding",e); }
    }
    private TenseiEditHistoryData() {}
}
