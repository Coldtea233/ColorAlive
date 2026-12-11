package org.coloralive;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.io.File;

final class WallpaperStore extends SQLiteOpenHelper {
    static final class Entry {
        final long id;
        final String name;
        final JSONObject config;
        Entry(long id, String name, JSONObject config) {
            this.id = id;
            this.name = name;
            this.config = config;
        }
    }

    static final class Active {
        final long id, revision;
        final float globalSailOffset,globalSailX;
        final JSONObject config;
        final SceneOptions options;
        private final JSONObject framePositions;
        Active(long id, long revision, JSONObject config, float globalSailOffset,float globalSailX,
                JSONObject framePositions) {
            this.id = id;
            this.revision = revision;
            this.globalSailOffset = globalSailOffset;
            this.globalSailX = globalSailX;
            this.config = config;
            this.framePositions = framePositions;
            options = optionsFor(config);
        }

        float positionX(int style) {
            if (style == 0) return globalSailX;
            JSONObject position = framePositions.optJSONObject(Integer.toString(style));
            return position == null ? 0f : AodPosition.clampX((float) position.optDouble("x", 0));
        }

        float positionY(int style) {
            if (style == 0) return globalSailOffset;
            JSONObject position = framePositions.optJSONObject(Integer.toString(style));
            return position == null ? 0f : AodPosition.clampOffsetY(style, (float) position.optDouble("y", 0));
        }

        SceneOptions optionsFor(JSONObject config) {
            int style = config.optInt("aod", 0);
            return new SceneOptions(config, globalSailOffset, globalSailX,
                    style == 0 ? 0f : positionX(style), style == 0 ? 0f : positionY(style));
        }
    }

    private static WallpaperStore instance;
    static final android.net.Uri RENDER_STATUS = SceneProvider.CONFIGURATION.buildUpon().appendPath("render").build();
    private final Context context;
    private volatile long failedRevision = -1;

    static synchronized WallpaperStore get(Context context) {
        if (instance == null) instance = new WallpaperStore(context.getApplicationContext());
        return instance;
    }

    private WallpaperStore(Context context) {
        super(context, "wallpapers.db", null, 5);
        this.context = context;
    }

    @Override public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE wallpaper (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, config TEXT NOT NULL)");
        db.execSQL("CREATE TABLE selection (slot INTEGER PRIMARY KEY CHECK(slot=1), id INTEGER REFERENCES wallpaper(id), revision INTEGER NOT NULL, global_sail_offset REAL NOT NULL DEFAULT 0, global_sail_x REAL NOT NULL DEFAULT 0, frame_positions TEXT NOT NULL DEFAULT '{}')");
        db.execSQL("INSERT INTO selection(slot, id, revision) VALUES(1, NULL, 0)");
        JSONObject legacy = new JSONObject(context.getSharedPreferences("scene", 0).getAll());
        if (legacy.length() != 0 && !isBuiltIn(legacy)
                && new File(context.getFilesDir(), new SceneOptions(legacy).photo).isFile()) {
            long id = db.insertOrThrow("wallpaper", null, values("\u5df2\u5bfc\u5165\u58c1\u7eb8", legacy));
            select(db, id);
        }
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 1 || newVersion > 5)
            throw new IllegalStateException("Unhandled wallpaper database version " + oldVersion);
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE selection ADD COLUMN global_sail_offset REAL NOT NULL DEFAULT 0");
            removeBuiltInWallpapers(db);
        }
        if (oldVersion < 3) db.execSQL("ALTER TABLE selection ADD COLUMN global_sail_x REAL NOT NULL DEFAULT 0");
        if (oldVersion < 4) db.execSQL("ALTER TABLE selection ADD COLUMN frame_positions TEXT NOT NULL DEFAULT '{}'");
    }

    private static void removeBuiltInWallpapers(SQLiteDatabase db) {
        List<Long> removed = new ArrayList<>();
        long replacement = 0;
        try (Cursor cursor = db.rawQuery("SELECT id, config FROM wallpaper ORDER BY id DESC", null)) {
            while (cursor.moveToNext()) {
                long id = cursor.getLong(0);
                JSONObject config = parse(cursor.getString(1));
                if (isBuiltIn(config)) removed.add(id);
                else if (replacement == 0) replacement = id;
            }
        }
        if (removed.contains(selectedId(db))) {
            db.execSQL("UPDATE selection SET id=?, revision=revision+1 WHERE slot=1",
                    new Object[]{replacement == 0 ? null : replacement});
        }
        for (long id : removed) db.delete("wallpaper", "id=?", args(id));
    }

    static boolean isBuiltIn(JSONObject config) {
        return config.optInt("cosmic", 0) != 0 || !config.optString("vivo").isEmpty()
                || config.optString("thumbnail").startsWith("asset:");
    }

    void setGlobalSailPosition(float x,float y) {
        float valueX = SceneOptions.sailX(x);
        float valueY = SceneOptions.globalSailY(y);
        ContentValues values = new ContentValues();
        values.put("global_sail_x", valueX);
        values.put("global_sail_offset", valueY);
        SQLiteDatabase db = getWritableDatabase();
        boolean changed;
        db.beginTransaction();
        try {
            changed = db.update("selection", values,
                    "slot=1 AND (global_sail_offset<>? OR global_sail_x<>?)",
                    new String[]{Float.toString(valueY),Float.toString(valueX)}) != 0;
            if (changed) db.execSQL("UPDATE selection SET revision=revision+1 WHERE slot=1");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        if (changed) SceneProvider.changed(context);
    }

    void setGlobalSailOffset(float offset) { setGlobalSailPosition(active().globalSailX,offset); }

    void setAodPosition(int style, float x, float y) throws org.json.JSONException {
        if (style == 0) {
            setGlobalSailPosition(x, y);
            return;
        }
        if (!PhotoStyle.supported(style)) throw new IllegalArgumentException("Unsupported AOD style " + style);
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Active active = active();
            float nextX = AodPosition.clampX(x);
            float nextY = AodPosition.clampOffsetY(style, y);
            if (nextX == active.positionX(style) && nextY == active.positionY(style)) return;
            JSONObject positions = active.framePositions;
            positions.put(Integer.toString(style), new JSONObject().put("x", nextX).put("y", nextY));
            db.execSQL("UPDATE selection SET frame_positions=?, revision=revision+1 WHERE slot=1",
                    new Object[]{positions.toString()});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        SceneProvider.changed(context);
    }

    private static ContentValues values(String name, JSONObject config) {
        ContentValues values = new ContentValues();
        values.put("name", name.trim());
        values.put("config", config.toString());
        return values;
    }

    private static JSONObject parse(String config) {
        try { return new JSONObject(config); }
        catch (org.json.JSONException error) { throw new IllegalStateException("Invalid wallpaper configuration", error); }
    }

    List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery("SELECT id, name, config FROM wallpaper ORDER BY id DESC", null)) {
            while (cursor.moveToNext()) entries.add(new Entry(cursor.getLong(0), cursor.getString(1), parse(cursor.getString(2))));
        }
        return entries;
    }
    Entry pickerEntry() {
        long id = context.getSharedPreferences("wallpaper_picker", 0).getLong("entry", 0);
        if (id == 0) return null;
        try (Cursor cursor = getReadableDatabase().rawQuery("SELECT name, config FROM wallpaper WHERE id=?", args(id))) {
            return cursor.moveToFirst() ? new Entry(id, cursor.getString(0), parse(cursor.getString(1))) : null;
        }
    }
    void stagePicker(long id) {
        context.getSharedPreferences("wallpaper_picker", 0).edit().putLong("entry", id).apply();
    }

    Active active() {
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT selection.id, revision, config, global_sail_offset, global_sail_x, frame_positions FROM selection LEFT JOIN wallpaper USING(id) WHERE slot=1", null)) {
            if (!cursor.moveToFirst()) throw new IllegalStateException("Missing wallpaper selection");
            JSONObject config = cursor.isNull(2) ? new JSONObject(java.util.Collections.singletonMap("aod", -1)) : parse(cursor.getString(2));
            return new Active(cursor.getLong(0), cursor.getLong(1), config, cursor.getFloat(3), cursor.getFloat(4),
                    parse(cursor.getString(5)));
        }
    }

    synchronized long save(long id, String name, JSONObject config) {
        if (name.trim().isEmpty()) throw new IllegalArgumentException("Empty wallpaper name");
        if (isBuiltIn(config)) throw new IllegalArgumentException("A local photo is required");
        SQLiteDatabase db = getWritableDatabase();
        boolean selected = false;
        Set<String> retired = new HashSet<>();
        db.beginTransaction();
        try {
            if (id == 0) {
                id = db.insertOrThrow("wallpaper", null, values(name, config));
            } else {
                retired.addAll(filesFor(db, id));
                retired.removeAll(filesFor(config));
                if (db.update("wallpaper", values(name, config), "id=?", args(id)) != 1)
                    throw new IllegalArgumentException("Wallpaper no longer exists");
                db.execSQL("UPDATE selection SET revision=revision+1 WHERE id=?", new Object[]{id});
                selected = selectedId(db) == id;
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        if (selected) SceneProvider.changed(context);
        removeUnreferenced(db, retired);
        return id;
    }

    void apply(long id) {
        select(getWritableDatabase(), id);
        SceneProvider.changed(context);
    }

    void renderFailed(long revision) {
        failedRevision = revision;
        context.getContentResolver().notifyChange(RENDER_STATUS, null);
    }

    boolean failed(long revision) {
        return failedRevision == revision;
    }

    private static void select(SQLiteDatabase db, long id) {
        db.execSQL("UPDATE selection SET id=?, revision=revision+1 WHERE slot=1", new Object[]{id});
    }

    synchronized void delete(long id) {
        SQLiteDatabase db = getWritableDatabase();
        Set<String> retired;
        db.beginTransaction();
        try {
            if (selectedId(db) == id) throw new IllegalStateException("Select another wallpaper first");
            retired = filesFor(db, id);
            db.delete("wallpaper", "id=?", args(id));
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        removeUnreferenced(db, retired);
    }

    synchronized void deleteSelected(Set<Long> ids, List<Long> order, boolean bound) {
        if (ids.isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        Set<String> retired = new HashSet<>();
        boolean changesSelection;
        db.beginTransaction();
        try {
            changesSelection = ids.contains(selectedId(db));
            if (changesSelection) {
                Long replacement = null;
                for (Long candidate : order) {
                    if (!ids.contains(candidate)) {
                        replacement = candidate;
                        break;
                    }
                }
                if (replacement == null && bound) {
                    throw new IllegalStateException("Keep one wallpaper while ColorAlive is the system wallpaper");
                }
                db.execSQL("UPDATE selection SET id=?, revision=revision+1 WHERE slot=1",
                        new Object[]{replacement});
            }
            for (long id : ids) {
                retired.addAll(filesFor(db, id));
                db.delete("wallpaper", "id=?", args(id));
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        if (changesSelection) SceneProvider.changed(context);
        removeUnreferenced(db, retired);
    }

    private static Set<String> filesFor(SQLiteDatabase db, long id) {
        try (Cursor cursor = db.rawQuery("SELECT config FROM wallpaper WHERE id=?", args(id))) {
            return cursor.moveToFirst() ? filesFor(parse(cursor.getString(0))) : new HashSet<>();
        }
    }

    private static Set<String> filesFor(JSONObject config) {
        Set<String> files = new HashSet<>();
        for (String key : new String[]{"photo", "photo_source", "home_photo", "home_photo_source",
                "frame_photo", "frame_photo_source", "frame_shared", "frame_shared_source",
                "sail_sample", "sail_sample_source", "thumbnail"}) {
            String value = config.optString(key);
            if (value.matches("library-(source|crop|thumb)-[A-Za-z0-9._-]+")) files.add(value);
        }
        return files;
    }

    private void removeUnreferenced(SQLiteDatabase db, Set<String> retired) {
        if (retired.isEmpty()) return;
        try (Cursor cursor = db.rawQuery("SELECT config FROM wallpaper", null)) {
            while (cursor.moveToNext()) retired.removeAll(filesFor(parse(cursor.getString(0))));
        }
        for (String file : retired) {
            File target = new File(context.getFilesDir(), file);
            if (!target.delete() && target.exists()) android.util.Log.w("OpenAlive", "Cannot remove " + file);
        }
    }

    private static long selectedId(SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("SELECT id FROM selection WHERE slot=1", null)) {
            return cursor.moveToFirst() ? cursor.getLong(0) : 0;
        }
    }

    private static String[] args(long id) {
        return new String[]{Long.toString(id)};
    }
}
