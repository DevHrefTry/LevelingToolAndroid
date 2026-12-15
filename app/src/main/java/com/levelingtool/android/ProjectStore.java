package com.levelingtool.android;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

/** A revision and its cursor are committed together. Locks are independent of undo/redo. */
final class ProjectStore extends SQLiteOpenHelper {
    private static final int HISTORY = 100;
    static final class Entry {
        final long id, opened;
        final String name;
        final int count;
        Entry(Cursor c) {
            id = c.getLong(0); name = c.getString(1); opened = c.getLong(2); count = c.getInt(3);
        }
    }

    ProjectStore(Context context) { super(context, "leveling.sqlite", null, 1); }
    @Override public void onConfigure(SQLiteDatabase db) { db.setForeignKeyConstraintsEnabled(true); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE projects(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, "
            + "opened INTEGER NOT NULL, n INTEGER NOT NULL, current_rev INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE revisions(project INTEGER NOT NULL REFERENCES projects(id) ON DELETE CASCADE,"
            + "rev INTEGER NOT NULL, body TEXT NOT NULL, PRIMARY KEY(project,rev))");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int from, int to) {
        throw new IllegalStateException("Unknown database version");
    }
    List<Entry> all() {
        List<Entry> rows = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,name,opened,n FROM projects ORDER BY opened DESC,id DESC", null)) {
            while (c.moveToNext()) rows.add(new Entry(c));
        }
        return rows;
    }
    private ContentValues meta(Survey s, int rev) {
        ContentValues v = new ContentValues();
        v.put("name", s.name);
        v.put("opened", System.currentTimeMillis());
        v.put("n", s.size());
        v.put("current_rev", rev);
        return v;
    }
    private static void write(SQLiteDatabase db, long id, int rev, Survey s) {
        db.execSQL("INSERT OR REPLACE INTO revisions(project,rev,body) VALUES(?,?,?)",
                new Object[]{id, rev, ProjectCsv.write(s)});
    }
    long create(Survey s) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            long id = db.insertOrThrow("projects", null, meta(s,0));
            write(db, id, 0, s);
            db.setTransactionSuccessful();
            return id;
        } finally { db.endTransaction(); }
    }
    void delete(long id) {
        getWritableDatabase().delete("projects", "id=?", new String[]{String.valueOf(id)});
    }
    Project open(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT current_rev FROM projects WHERE id=?",
                new String[]{String.valueOf(id)})) {
            if (!c.moveToFirst()) throw new IllegalArgumentException();
            return new Project(id, c.getInt(0));
        }
    }

    final class Project {
        final long id;
        private int rev;
        Survey current;
        private Survey previous, next;

        Project(long id, int rev) {
            this.id = id;
            this.rev = rev;
            current = load(rev);
            if (current == null) throw new IllegalStateException();
            getWritableDatabase().execSQL("UPDATE projects SET opened=? WHERE id=?",
                new Object[]{System.currentTimeMillis(), id});
            refresh();
        }
        private Survey load(int target) {
            try (Cursor c = getReadableDatabase().rawQuery("SELECT body FROM revisions WHERE project=? AND rev=?",
                    new String[]{String.valueOf(id), String.valueOf(target)})) {
                return c.moveToFirst() ? ProjectCsv.read(c.getString(0)) : null;
            }
        }
        private void refresh() {
            previous = load(rev - 1);
            next = load(rev + 1);
        }
        boolean exists(int dir) { return (dir < 0 ? previous : next) != null; }
        boolean allowed(int dir) { return exists(dir) && current.canRestore(dir < 0 ? previous : next); }
        boolean move(int dir) {
            if (!allowed(dir)) return false;
            Survey s = (dir < 0 ? previous : next).copy();
            s.locks.clear();
            s.locks.addAll(current.locks);
            s.frozen = false;
            commit(s, rev + dir, false);
            return true;
        }
        void save(Survey s) {
            if (!current.canRestore(s)) throw new IllegalStateException("Locked");
            commit(s, rev + 1, true);
        }
        void toggle(int id) {
            Survey s = current.copy();
            if (id < 0) s.frozen = !s.frozen;
            else if (!s.frozen && !s.locks.remove(id)) s.locks.add(id);
            commit(s, rev, false);
        }
        private void commit(Survey s, int target, boolean branch) {
            SQLiteDatabase db = getWritableDatabase();
            db.beginTransaction();
            try {
                if (branch) db.execSQL("DELETE FROM revisions WHERE project=? AND (rev>=? OR rev<?)",
                    new Object[]{id, target, target - HISTORY});
                write(db, id, target, s);
                int rows = db.update("projects", meta(s, target), "id=?", new String[]{String.valueOf(id)});
                if (rows != 1) throw new IllegalStateException();
                db.setTransactionSuccessful();
            } finally { db.endTransaction(); }
            current = s;
            rev = target;
            refresh();
        }
    }
}
