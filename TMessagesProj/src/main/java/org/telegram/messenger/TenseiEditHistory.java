package org.telegram.messenger;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.SQLite.SQLiteDatabase;
import org.telegram.tgnet.TLRPC;
import java.util.ArrayList;

/** Called only on the account's storage queue, before message replacement. */
public final class TenseiEditHistory {
    private static final int MAX_MESSAGES=256;
    private static final int MAX_BYTES=2*1024*1024;
    private static void ensure(SQLiteDatabase db) throws Exception {
        db.executeFast("CREATE TABLE IF NOT EXISTS tensei_edit_history (uid INTEGER, mid INTEGER, data TEXT, saved_at INTEGER, PRIMARY KEY(uid, mid))").stepThis().dispose();
    }
    public static ArrayList<TenseiEditHistoryData.Revision> get(SQLiteDatabase db,long dialog,int mid) {
        SQLiteCursor cursor=null;
        try {
            ensure(db);
            cursor=db.queryFinalized("SELECT data FROM tensei_edit_history WHERE uid = ? AND mid = ?",dialog,mid);
            return cursor.next()?TenseiEditHistoryData.decode(cursor.stringValue(0)):new ArrayList<>();
        } catch(Exception e) { FileLog.e(e);return new ArrayList<>(); }
        finally { if(cursor!=null) cursor.dispose(); }
    }
    public static void record(SQLiteDatabase db,long dialog,TLRPC.Message old,TLRPC.Message updated) {
        if(old==null || updated==null || updated.edit_date<=0 || old.edit_date>updated.edit_date) return;
        String before=old.message==null?"":old.message,after=updated.message==null?"":updated.message;
        if(before.equals(after)) return; // Reactions, views and duplicate deliveries are not text edits.
        try {
            ArrayList<TenseiEditHistoryData.Revision> revisions=get(db,dialog,updated.id);
            TenseiEditHistoryData.append(revisions,TenseiEditHistoryData.revision(before,old.edit_date>0?old.edit_date:old.date,old.edit_date==0));
            TenseiEditHistoryData.append(revisions,TenseiEditHistoryData.revision(after,updated.edit_date,false));
            org.telegram.SQLite.SQLitePreparedStatement statement=db.executeFast("REPLACE INTO tensei_edit_history VALUES(?, ?, ?, ?)");
            try {
                statement.bindLong(1,dialog);statement.bindInteger(2,updated.id);
                statement.bindString(3,TenseiEditHistoryData.encode(revisions));statement.bindLong(4,System.currentTimeMillis());statement.step();
            } finally { statement.dispose(); }
            db.executeFast("DELETE FROM tensei_edit_history WHERE rowid IN (SELECT rowid FROM tensei_edit_history ORDER BY saved_at DESC, rowid DESC LIMIT -1 OFFSET "+MAX_MESSAGES+")").stepThis().dispose();
            pruneBytes(db);
        } catch(Exception e) { FileLog.e(e); }
    }
    public static void clearForMessages(SQLiteDatabase db,long dialog,ArrayList<Integer> mids) {
        if(mids==null || mids.isEmpty()) return;
        try {
            ensure(db);
            db.executeFast("DELETE FROM tensei_edit_history WHERE uid = "+dialog+" AND mid IN("+android.text.TextUtils.join(",",mids)+")").stepThis().dispose();
        } catch(Exception e) { FileLog.e(e); }
    }
    private static void pruneBytes(SQLiteDatabase db) throws Exception {
        SQLiteCursor cursor=db.queryFinalized("SELECT COALESCE(SUM(length(data)), 0) FROM tensei_edit_history");
        long bytes;
        try { bytes=cursor.next()?cursor.longValue(0):0; } finally { cursor.dispose(); }
        if(bytes<=MAX_BYTES) return;
        ArrayList<Long> remove=new ArrayList<>();
        cursor=db.queryFinalized("SELECT rowid, length(data) FROM tensei_edit_history ORDER BY saved_at, rowid");
        try {
            while(bytes>MAX_BYTES && cursor.next()) { remove.add(cursor.longValue(0));bytes-=cursor.intValue(1); }
        } finally { cursor.dispose(); }
        for(long id:remove) db.executeFast("DELETE FROM tensei_edit_history WHERE rowid = "+id).stepThis().dispose();
    }
    private TenseiEditHistory() {}
}
