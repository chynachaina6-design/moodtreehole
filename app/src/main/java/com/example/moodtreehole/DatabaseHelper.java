package com.example.moodtreehole;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * 数据库管理类 (核心数据层)
 * 最终完整版 - Version 11
 * <p>
 * 职责：
 * 1. 管理 SQLite 数据库的创建和自动版本升级 (自动补全字段)。
 * 2. 提供所有实体类 (Bean) 的 CRUD (增删改查) 接口。
 * 3. 完美适配 PromptBuilder (D0/Suffix)、ChatAdapter (幽灵消息)、RegexManager (场景/深度) 的所有需求。
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "MoodTreeHole_V5_Final.db";
    // 升级版本号到 11，确保 onUpgrade 能够执行，自动补全所有新列
    private static final int DB_VERSION = 11;

    // --- 表名定义 ---
    private static final String TABLE_CHARACTER = "character";
    private static final String TABLE_SESSION = "session";
    private static final String TABLE_MESSAGE = "message";
    private static final String TABLE_WORLD_BOOK = "world_book";
    private static final String TABLE_WORLD_ENTRY = "world_entry";
    private static final String TABLE_API_CONFIG = "api_config";
    private static final String TABLE_USER_PERSONA = "user_persona";
    private static final String TABLE_REGEX_SCRIPT = "regex_script";

    // --- 列定义: Character (角色) ---
    private static final String COL_CHAR_ID = "id";
    private static final String COL_CHAR_NAME = "name";
    private static final String COL_CHAR_AVATAR = "avatar";
    private static final String COL_CHAR_DESC = "description";
    private static final String COL_CHAR_BOOK_ID = "bound_book_id";
    private static final String COL_CHAR_GREETINGS = "opening_greetings"; // JSON String (存放多条开局语)

    // --- 列定义: Session (会话) ---
    private static final String COL_SESSION_ID = "id";
    private static final String COL_SESSION_CHAR_ID = "character_id";
    private static final String COL_SESSION_TITLE = "title";
    private static final String COL_SESSION_TIME = "timestamp";

    // --- 列定义: Message (消息) ---
    private static final String COL_MSG_ID = "id";
    private static final String COL_MSG_SESSION_ID = "session_id";
    private static final String COL_MSG_ROLE = "role";
    private static final String COL_MSG_CONTENT = "content";
    private static final String COL_MSG_HIDDEN = "is_hidden"; // 0:正常, 1:隐藏(幽灵消息)

    // --- 列定义: World Book (世界书) ---
    private static final String COL_BOOK_ID = "id";
    private static final String COL_BOOK_NAME = "name";
    private static final String COL_BOOK_IS_GLOBAL = "is_global"; // 0:普通, 1:全局

    // --- 列定义: World Entry (词条) ---
    private static final String COL_ENTRY_ID = "id";
    private static final String COL_ENTRY_BOOK_ID = "book_id";
    private static final String COL_ENTRY_KEYS = "keys";
    private static final String COL_ENTRY_CONTENT = "content";
    private static final String COL_ENTRY_POS = "position"; // 0-5 (含 Suffix)
    private static final String COL_ENTRY_DEPTH = "depth"; // 插入深度 (配合 D0)
    private static final String COL_ENTRY_ORDER = "order_index";
    private static final String COL_ENTRY_ENABLE = "is_enabled";

    // --- 列定义: API Config ---
    private static final String COL_API_ID = "id";
    private static final String COL_API_NAME = "name";
    private static final String COL_API_TYPE = "type";
    private static final String COL_API_URL = "url";
    private static final String COL_API_KEY = "api_key";
    private static final String COL_API_MODEL = "model_name";
    private static final String COL_API_SELECTED = "is_selected";

    // --- 列定义: User Persona (用户人设) ---
    private static final String COL_USER_ID = "id";
    private static final String COL_USER_NAME = "name";
    private static final String COL_USER_AVATAR = "avatar";
    private static final String COL_USER_DESC = "description";
    private static final String COL_USER_SELECTED = "is_selected";

    // --- 列定义: Regex Script (正则脚本) ---
    private static final String COL_REGEX_ID = "id";
    private static final String COL_REGEX_NAME = "name";
    private static final String COL_REGEX_PATTERN = "pattern";
    private static final String COL_REGEX_REPLACE = "replacement";
    private static final String COL_REGEX_CHAR_ID = "character_id"; // -1: Global
    private static final String COL_REGEX_RUN_USER = "run_on_user";
    private static final String COL_REGEX_RUN_AI = "run_on_ai";
    private static final String COL_REGEX_RUN_DISPLAY = "run_on_display"; // 场景: 显示
    private static final String COL_REGEX_RUN_PROMPT = "run_on_prompt";   // 场景: 发送
    private static final String COL_REGEX_ENABLE = "is_enabled";
    private static final String COL_REGEX_ORDER = "order_index";
    private static final String COL_REGEX_MIN_DEPTH = "min_depth"; // 最小深度
    private static final String COL_REGEX_MAX_DEPTH = "max_depth"; // 最大深度

    public DatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        createTables(db);
        initDefaultData(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // 自动修补所有可能缺失的列，确保从任何旧版本升级都不会崩溃

        // 1. 补全正则表 (支持场景/深度)
        if (oldVersion < 9) {
            db.execSQL("DROP TABLE IF EXISTS " + TABLE_REGEX_SCRIPT);
            createRegexTable(db);
        } else {
            safeAddColumn(db, TABLE_REGEX_SCRIPT, COL_REGEX_RUN_DISPLAY, "INTEGER DEFAULT 0");
            safeAddColumn(db, TABLE_REGEX_SCRIPT, COL_REGEX_RUN_PROMPT, "INTEGER DEFAULT 0");
            safeAddColumn(db, TABLE_REGEX_SCRIPT, COL_REGEX_MIN_DEPTH, "INTEGER DEFAULT 0");
            safeAddColumn(db, TABLE_REGEX_SCRIPT, COL_REGEX_MAX_DEPTH, "INTEGER DEFAULT -1");
        }

        // 2. 补全角色表 (多条开局语)
        safeAddColumn(db, TABLE_CHARACTER, COL_CHAR_GREETINGS, "TEXT");

        // 3. 补全消息表 (幽灵消息)
        safeAddColumn(db, TABLE_MESSAGE, COL_MSG_HIDDEN, "INTEGER DEFAULT 0");

        // 4. 补全世界书表 (全局开关)
        safeAddColumn(db, TABLE_WORLD_BOOK, COL_BOOK_IS_GLOBAL, "INTEGER DEFAULT 0");

        // 5. 补全词条表 (深度控制)
        safeAddColumn(db, TABLE_WORLD_ENTRY, COL_ENTRY_DEPTH, "INTEGER DEFAULT 0");
    }

    /**
     * 安全添加列的辅助方法，防止因列已存在而报错
     */
    private void safeAddColumn(SQLiteDatabase db, String table, String col, String type) {
        try {
            db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + col + " " + type);
        } catch (Exception e) {
            // 列可能已存在，忽略错误
        }
    }

    private void createTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_CHARACTER + " (" +
                COL_CHAR_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COL_CHAR_NAME + " TEXT, " +
                COL_CHAR_AVATAR + " TEXT, " +
                COL_CHAR_DESC + " TEXT, " +
                COL_CHAR_BOOK_ID + " INTEGER DEFAULT -1, " +
                COL_CHAR_GREETINGS + " TEXT)");

        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_SESSION + " (" +
                COL_SESSION_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COL_SESSION_CHAR_ID + " INTEGER, " +
                COL_SESSION_TITLE + " TEXT, " +
                COL_SESSION_TIME + " LONG)");

        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_MESSAGE + " (" +
                COL_MSG_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COL_MSG_SESSION_ID + " INTEGER, " +
                COL_MSG_ROLE + " INTEGER, " +
                COL_MSG_CONTENT + " TEXT, " +
                COL_MSG_HIDDEN + " INTEGER DEFAULT 0)");

        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_WORLD_BOOK + " (" +
                COL_BOOK_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COL_BOOK_NAME + " TEXT, " +
                COL_BOOK_IS_GLOBAL + " INTEGER DEFAULT 0)");

        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_WORLD_ENTRY + " (" +
                COL_ENTRY_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COL_ENTRY_BOOK_ID + " INTEGER, " +
                COL_ENTRY_KEYS + " TEXT, " +
                COL_ENTRY_CONTENT + " TEXT, " +
                COL_ENTRY_POS + " INTEGER, " +
                COL_ENTRY_DEPTH + " INTEGER, " +
                COL_ENTRY_ORDER + " INTEGER, " +
                COL_ENTRY_ENABLE + " INTEGER)");

        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_API_CONFIG + " (" +
                COL_API_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COL_API_NAME + " TEXT, " +
                COL_API_TYPE + " INTEGER DEFAULT 0, " +
                COL_API_URL + " TEXT, " +
                COL_API_KEY + " TEXT, " +
                COL_API_MODEL + " TEXT, " +
                COL_API_SELECTED + " INTEGER DEFAULT 0)");

        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_USER_PERSONA + " (" +
                COL_USER_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COL_USER_NAME + " TEXT, " +
                COL_USER_AVATAR + " TEXT, " +
                COL_USER_DESC + " TEXT, " +
                COL_USER_SELECTED + " INTEGER DEFAULT 0)");

        createRegexTable(db);
    }

    private void createRegexTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_REGEX_SCRIPT + " (" +
                COL_REGEX_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COL_REGEX_NAME + " TEXT, " +
                COL_REGEX_PATTERN + " TEXT, " +
                COL_REGEX_REPLACE + " TEXT, " +
                COL_REGEX_CHAR_ID + " INTEGER DEFAULT -1, " +
                COL_REGEX_RUN_USER + " INTEGER DEFAULT 0, " +
                COL_REGEX_RUN_AI + " INTEGER DEFAULT 0, " +
                COL_REGEX_RUN_DISPLAY + " INTEGER DEFAULT 0, " +
                COL_REGEX_RUN_PROMPT + " INTEGER DEFAULT 0, " +
                COL_REGEX_ENABLE + " INTEGER DEFAULT 1, " +
                COL_REGEX_ORDER + " INTEGER DEFAULT 0, " +
                COL_REGEX_MIN_DEPTH + " INTEGER DEFAULT 0, " +
                COL_REGEX_MAX_DEPTH + " INTEGER DEFAULT -1)");
    }

    private void initDefaultData(SQLiteDatabase db) {
        Cursor cursorApi = db.query(TABLE_API_CONFIG, null, null, null, null, null, null);
        if (cursorApi.getCount() == 0) {
            ContentValues api = new ContentValues();
            api.put(COL_API_NAME, "DeepSeek 官方");
            api.put(COL_API_TYPE, ApiConfigBean.TYPE_OPENAI_COMPATIBLE);
            api.put(COL_API_URL, "https://api.deepseek.com");
            api.put(COL_API_KEY, "");
            api.put(COL_API_MODEL, "deepseek-chat");
            api.put(COL_API_SELECTED, 1);
            db.insert(TABLE_API_CONFIG, null, api);
        }
        cursorApi.close();

        Cursor cursorUser = db.query(TABLE_USER_PERSONA, null, null, null, null, null, null);
        if (cursorUser.getCount() == 0) {
            ContentValues user = new ContentValues();
            user.put(COL_USER_NAME, "User");
            user.put(COL_USER_DESC, "");
            user.put(COL_USER_SELECTED, 1);
            db.insert(TABLE_USER_PERSONA, null, user);
        }
        cursorUser.close();
    }

    // ================= CRUD: Api Config =================
    public List<ApiConfigBean> getAllApiConfigs() {
        List<ApiConfigBean> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_API_CONFIG, null, null, null, null, null, COL_API_ID + " ASC");
        while (cursor.moveToNext()) {
            list.add(new ApiConfigBean(
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_API_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_API_NAME)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_API_TYPE)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_API_URL)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_API_KEY)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_API_MODEL)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_API_SELECTED)) == 1
            ));
        }
        cursor.close();
        return list;
    }

    public ApiConfigBean getSelectedApiConfig() {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_API_CONFIG, null, COL_API_SELECTED + "=1", null, null, null, null);
        ApiConfigBean config = null;
        if (cursor.moveToFirst()) {
            config = new ApiConfigBean(
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_API_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_API_NAME)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_API_TYPE)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_API_URL)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_API_KEY)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_API_MODEL)),
                    true
            );
        }
        cursor.close();
        return config;
    }

    public void addApiConfig(ApiConfigBean config) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_API_NAME, config.getName());
        values.put(COL_API_TYPE, config.getType());
        values.put(COL_API_URL, config.getApiUrl());
        values.put(COL_API_KEY, config.getApiKey());
        values.put(COL_API_MODEL, config.getModelName());
        values.put(COL_API_SELECTED, 0);
        db.insert(TABLE_API_CONFIG, null, values);
    }

    public void updateApiConfig(ApiConfigBean config) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_API_NAME, config.getName());
        values.put(COL_API_TYPE, config.getType());
        values.put(COL_API_URL, config.getApiUrl());
        values.put(COL_API_KEY, config.getApiKey());
        values.put(COL_API_MODEL, config.getModelName());
        db.update(TABLE_API_CONFIG, values, COL_API_ID + "=?", new String[]{String.valueOf(config.getId())});
    }

    public void deleteApiConfig(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_API_CONFIG, COL_API_ID + "=?", new String[]{String.valueOf(id)});
    }

    public void setSelectedApi(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv0 = new ContentValues();
            cv0.put(COL_API_SELECTED, 0);
            db.update(TABLE_API_CONFIG, cv0, null, null);
            ContentValues cv1 = new ContentValues();
            cv1.put(COL_API_SELECTED, 1);
            db.update(TABLE_API_CONFIG, cv1, COL_API_ID + "=?", new String[]{String.valueOf(id)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // ================= CRUD: World Entry =================
    public List<WorldEntryBean> getEntriesByBook(int bookId) {
        List<WorldEntryBean> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_WORLD_ENTRY, null, COL_ENTRY_BOOK_ID + "=?", new String[]{String.valueOf(bookId)}, null, null, COL_ENTRY_ORDER + " ASC");
        while (cursor.moveToNext()) {
            list.add(new WorldEntryBean(
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_ENTRY_ID)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_ENTRY_BOOK_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_ENTRY_KEYS)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_ENTRY_CONTENT)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_ENTRY_POS)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_ENTRY_DEPTH)), // 读取深度
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_ENTRY_ORDER)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_ENTRY_ENABLE)) == 1
            ));
        }
        cursor.close();
        return list;
    }

    public void addWorldEntry(WorldEntryBean entry) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_ENTRY_BOOK_ID, entry.getBookId());
        values.put(COL_ENTRY_KEYS, entry.getKeys());
        values.put(COL_ENTRY_CONTENT, entry.getContent());
        values.put(COL_ENTRY_POS, entry.getPosition());
        values.put(COL_ENTRY_DEPTH, entry.getDepth()); // 写入深度
        values.put(COL_ENTRY_ORDER, entry.getOrderIndex());
        values.put(COL_ENTRY_ENABLE, entry.isEnabled() ? 1 : 0);
        db.insert(TABLE_WORLD_ENTRY, null, values);
    }

    public void updateWorldEntry(WorldEntryBean entry) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_ENTRY_KEYS, entry.getKeys());
        values.put(COL_ENTRY_CONTENT, entry.getContent());
        values.put(COL_ENTRY_POS, entry.getPosition());
        values.put(COL_ENTRY_DEPTH, entry.getDepth());
        values.put(COL_ENTRY_ORDER, entry.getOrderIndex());
        values.put(COL_ENTRY_ENABLE, entry.isEnabled() ? 1 : 0);
        db.update(TABLE_WORLD_ENTRY, values, COL_ENTRY_ID + "=?", new String[]{String.valueOf(entry.getId())});
    }

    public void deleteWorldEntry(int entryId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_WORLD_ENTRY, COL_ENTRY_ID + "=?", new String[]{String.valueOf(entryId)});
    }

    // ================= CRUD: World Book =================
    public List<WorldBookBean> getAllWorldBooks() {
        List<WorldBookBean> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_WORLD_BOOK, null, null, null, null, null, null);
        while (cursor.moveToNext()) {
            list.add(new WorldBookBean(
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_BOOK_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_BOOK_NAME)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_BOOK_IS_GLOBAL)) == 1
            ));
        }
        cursor.close();
        return list;
    }

    public List<WorldBookBean> getGlobalWorldBooks() {
        List<WorldBookBean> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_WORLD_BOOK, null, COL_BOOK_IS_GLOBAL + "=1", null, null, null, null);
        while (cursor.moveToNext()) {
            list.add(new WorldBookBean(
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_BOOK_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_BOOK_NAME)),
                    true
            ));
        }
        cursor.close();
        return list;
    }

    public List<WorldBookBean> searchWorldBooks(String keyword) {
        if (keyword == null || keyword.isEmpty()) return getAllWorldBooks();
        List<WorldBookBean> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_WORLD_BOOK, null, COL_BOOK_NAME + " LIKE ?", new String[]{"%" + keyword + "%"}, null, null, null);
        while (cursor.moveToNext()) {
            list.add(new WorldBookBean(
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_BOOK_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_BOOK_NAME)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_BOOK_IS_GLOBAL)) == 1
            ));
        }
        cursor.close();
        return list;
    }

    public int createWorldBook(String name) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_BOOK_NAME, name);
        values.put(COL_BOOK_IS_GLOBAL, 0);
        return (int) db.insert(TABLE_WORLD_BOOK, null, values);
    }

    public void updateWorldBook(WorldBookBean book) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_BOOK_NAME, book.getName());
        values.put(COL_BOOK_IS_GLOBAL, book.isGlobal() ? 1 : 0);
        db.update(TABLE_WORLD_BOOK, values, COL_BOOK_ID + "=?", new String[]{String.valueOf(book.getId())});
    }

    public void deleteWorldBook(int bookId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_WORLD_ENTRY, COL_ENTRY_BOOK_ID + "=?", new String[]{String.valueOf(bookId)});
            db.delete(TABLE_WORLD_BOOK, COL_BOOK_ID + "=?", new String[]{String.valueOf(bookId)});
            ContentValues cv = new ContentValues();
            cv.put(COL_CHAR_BOOK_ID, -1);
            db.update(TABLE_CHARACTER, cv, COL_CHAR_BOOK_ID + "=?", new String[]{String.valueOf(bookId)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void copyWorldBook(int sourceBookId, String newName) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues bookCv = new ContentValues();
            bookCv.put(COL_BOOK_NAME, newName);
            bookCv.put(COL_BOOK_IS_GLOBAL, 0);
            long newBookId = db.insert(TABLE_WORLD_BOOK, null, bookCv);

            Cursor cursor = db.query(TABLE_WORLD_ENTRY, null, COL_ENTRY_BOOK_ID + "=?", new String[]{String.valueOf(sourceBookId)}, null, null, null);
            while (cursor.moveToNext()) {
                ContentValues entryCv = new ContentValues();
                entryCv.put(COL_ENTRY_BOOK_ID, newBookId);
                entryCv.put(COL_ENTRY_KEYS, cursor.getString(cursor.getColumnIndexOrThrow(COL_ENTRY_KEYS)));
                entryCv.put(COL_ENTRY_CONTENT, cursor.getString(cursor.getColumnIndexOrThrow(COL_ENTRY_CONTENT)));
                entryCv.put(COL_ENTRY_POS, cursor.getInt(cursor.getColumnIndexOrThrow(COL_ENTRY_POS)));
                entryCv.put(COL_ENTRY_DEPTH, cursor.getInt(cursor.getColumnIndexOrThrow(COL_ENTRY_DEPTH)));
                entryCv.put(COL_ENTRY_ORDER, cursor.getInt(cursor.getColumnIndexOrThrow(COL_ENTRY_ORDER)));
                entryCv.put(COL_ENTRY_ENABLE, cursor.getInt(cursor.getColumnIndexOrThrow(COL_ENTRY_ENABLE)));
                db.insert(TABLE_WORLD_ENTRY, null, entryCv);
            }
            cursor.close();
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // ================= CRUD: User Persona =================
    public List<UserPersonaBean> getAllUserPersonas() {
        List<UserPersonaBean> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_USER_PERSONA, null, null, null, null, null, COL_USER_ID + " ASC");
        while (cursor.moveToNext()) {
            list.add(new UserPersonaBean(
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_USER_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_USER_NAME)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_USER_AVATAR)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_USER_DESC)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_USER_SELECTED)) == 1
            ));
        }
        cursor.close();
        return list;
    }

    public UserPersonaBean getSelectedUserPersona() {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_USER_PERSONA, null, COL_USER_SELECTED + "=1", null, null, null, null);
        UserPersonaBean user = null;
        if (cursor.moveToFirst()) {
            user = new UserPersonaBean(
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_USER_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_USER_NAME)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_USER_AVATAR)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_USER_DESC)),
                    true
            );
        }
        cursor.close();
        return user;
    }

    public void addUserPersona(UserPersonaBean user) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_USER_NAME, user.getName());
        values.put(COL_USER_AVATAR, user.getAvatarPath());
        values.put(COL_USER_DESC, user.getDescription());
        values.put(COL_USER_SELECTED, 0);
        db.insert(TABLE_USER_PERSONA, null, values);
    }

    public void updateUserPersona(UserPersonaBean user) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_USER_NAME, user.getName());
        values.put(COL_USER_AVATAR, user.getAvatarPath());
        values.put(COL_USER_DESC, user.getDescription());
        db.update(TABLE_USER_PERSONA, values, COL_USER_ID + "=?", new String[]{String.valueOf(user.getId())});
    }

    public void deleteUserPersona(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_USER_PERSONA, COL_USER_ID + "=?", new String[]{String.valueOf(id)});
    }

    public void setSelectedUserPersona(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv0 = new ContentValues();
            cv0.put(COL_USER_SELECTED, 0);
            db.update(TABLE_USER_PERSONA, cv0, null, null);
            ContentValues cv1 = new ContentValues();
            cv1.put(COL_USER_SELECTED, 1);
            db.update(TABLE_USER_PERSONA, cv1, COL_USER_ID + "=?", new String[]{String.valueOf(id)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // ================= CRUD: Character / Session / Message =================

    public List<CharacterBean> searchCharacters(String keyword) {
        List<CharacterBean> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        String sel = (keyword == null || keyword.isEmpty()) ? null : COL_CHAR_NAME + " LIKE ?";
        String[] args = (keyword == null || keyword.isEmpty()) ? null : new String[]{"%" + keyword + "%"};
        Cursor cursor = db.query(TABLE_CHARACTER, null, sel, args, null, null, COL_CHAR_ID + " DESC");
        while (cursor.moveToNext()) {
            list.add(new CharacterBean(
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_CHAR_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_CHAR_NAME)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_CHAR_AVATAR)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_CHAR_DESC)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_CHAR_BOOK_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_CHAR_GREETINGS)) // 读取 JSON
            ));
        }
        cursor.close();
        return list;
    }

    public long addCharacter(CharacterBean character) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_CHAR_NAME, character.getName());
        values.put(COL_CHAR_AVATAR, character.getAvatarPath());
        values.put(COL_CHAR_DESC, character.getDescription());
        values.put(COL_CHAR_BOOK_ID, character.getBoundWorldBookId());
        values.put(COL_CHAR_GREETINGS, character.getOpeningGreetingsJson()); // 存 JSON
        return db.insert(TABLE_CHARACTER, null, values);
    }

    public void updateCharacter(CharacterBean character) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_CHAR_NAME, character.getName());
        values.put(COL_CHAR_AVATAR, character.getAvatarPath());
        values.put(COL_CHAR_DESC, character.getDescription());
        values.put(COL_CHAR_BOOK_ID, character.getBoundWorldBookId());
        values.put(COL_CHAR_GREETINGS, character.getOpeningGreetingsJson()); // 存 JSON
        db.update(TABLE_CHARACTER, values, COL_CHAR_ID + "=?", new String[]{String.valueOf(character.getId())});
    }

    public void deleteCharacter(int charId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            Cursor c = db.query(TABLE_SESSION, new String[]{COL_SESSION_ID}, COL_SESSION_CHAR_ID + "=?", new String[]{String.valueOf(charId)}, null, null, null);
            while (c.moveToNext()) {
                db.delete(TABLE_MESSAGE, COL_MSG_SESSION_ID + "=?", new String[]{String.valueOf(c.getInt(0))});
            }
            c.close();
            db.delete(TABLE_SESSION, COL_SESSION_CHAR_ID + "=?", new String[]{String.valueOf(charId)});
            db.delete(TABLE_CHARACTER, COL_CHAR_ID + "=?", new String[]{String.valueOf(charId)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public List<SessionBean> getSessionsByCharacter(int charId) {
        List<SessionBean> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_SESSION, null, COL_SESSION_CHAR_ID + "=?", new String[]{String.valueOf(charId)}, null, null, COL_SESSION_ID + " DESC");
        while (cursor.moveToNext()) {
            list.add(new SessionBean(
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_SESSION_ID)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_SESSION_CHAR_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_SESSION_TITLE)),
                    cursor.getLong(cursor.getColumnIndexOrThrow(COL_SESSION_TIME))
            ));
        }
        cursor.close();
        return list;
    }

    public int createSession(int charId, String title) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_SESSION_CHAR_ID, charId);
        values.put(COL_SESSION_TITLE, title);
        values.put(COL_SESSION_TIME, System.currentTimeMillis());
        return (int) db.insert(TABLE_SESSION, null, values);
    }

    public void deleteSession(int sessionId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_MESSAGE, COL_MSG_SESSION_ID + "=?", new String[]{String.valueOf(sessionId)});
            db.delete(TABLE_SESSION, COL_SESSION_ID + "=?", new String[]{String.valueOf(sessionId)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public List<MessageBean> getMessagesBySession(int sessionId) {
        List<MessageBean> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_MESSAGE, null, COL_MSG_SESSION_ID + "=?", new String[]{String.valueOf(sessionId)}, null, null, COL_MSG_ID + " ASC");
        while (cursor.moveToNext()) {
            String content = cursor.getString(cursor.getColumnIndexOrThrow(COL_MSG_CONTENT));
            if (content == null) content = "";

            list.add(new MessageBean(
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_MSG_ID)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_MSG_SESSION_ID)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_MSG_ROLE)),
                    content,
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_MSG_HIDDEN)) == 1 // 读取隐藏状态
            ));
        }
        cursor.close();
        return list;
    }

    public long addMessage(MessageBean msg) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_MSG_SESSION_ID, msg.getSessionId());
        values.put(COL_MSG_ROLE, msg.getRole());
        values.put(COL_MSG_CONTENT, msg.getContent());
        values.put(COL_MSG_HIDDEN, msg.isHidden() ? 1 : 0);
        return db.insert(TABLE_MESSAGE, null, values);
    }

    public void updateMessage(int msgId, String newContent) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_MSG_CONTENT, newContent);
        db.update(TABLE_MESSAGE, values, COL_MSG_ID + "=?", new String[]{String.valueOf(msgId)});
    }

    public void updateMessageHiddenState(int msgId, boolean isHidden) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_MSG_HIDDEN, isHidden ? 1 : 0);
        db.update(TABLE_MESSAGE, values, COL_MSG_ID + "=?", new String[]{String.valueOf(msgId)});
    }

    public void deleteMessage(int msgId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_MESSAGE, COL_MSG_ID + "=?", new String[]{String.valueOf(msgId)});
    }

    public void deleteMessageBySession(int sessionId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_MESSAGE, COL_MSG_SESSION_ID + "=?", new String[]{String.valueOf(sessionId)});
    }

    // ================= CRUD: Regex Script =================

    public List<RegexScriptBean> getRegexScripts(int targetCharId) {
        List<RegexScriptBean> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();

        String selection = COL_REGEX_CHAR_ID + " = -1";
        String[] selectionArgs = null;
        if (targetCharId != -1) {
            selection += " OR " + COL_REGEX_CHAR_ID + " = ?";
            selectionArgs = new String[]{String.valueOf(targetCharId)};
        }

        Cursor cursor = db.query(TABLE_REGEX_SCRIPT, null, selection, selectionArgs, null, null, COL_REGEX_ORDER + " ASC, " + COL_REGEX_ID + " ASC");
        while (cursor.moveToNext()) {
            list.add(new RegexScriptBean(
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_REGEX_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_REGEX_NAME)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_REGEX_PATTERN)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COL_REGEX_REPLACE)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_REGEX_CHAR_ID)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_REGEX_RUN_USER)) == 1,
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_REGEX_RUN_AI)) == 1,
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_REGEX_RUN_DISPLAY)) == 1,
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_REGEX_RUN_PROMPT)) == 1,
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_REGEX_ORDER)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_REGEX_ENABLE)) == 1,
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_REGEX_MIN_DEPTH)),
                    cursor.getInt(cursor.getColumnIndexOrThrow(COL_REGEX_MAX_DEPTH))
            ));
        }
        cursor.close();
        return list;
    }

    public void addRegexScript(RegexScriptBean script) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_REGEX_NAME, script.getName());
        values.put(COL_REGEX_PATTERN, script.getPattern());
        values.put(COL_REGEX_REPLACE, script.getReplacement());
        values.put(COL_REGEX_CHAR_ID, script.getCharacterId());
        values.put(COL_REGEX_RUN_USER, script.isRunOnUser() ? 1 : 0);
        values.put(COL_REGEX_RUN_AI, script.isRunOnAI() ? 1 : 0);
        values.put(COL_REGEX_RUN_DISPLAY, script.isRunOnDisplay() ? 1 : 0);
        values.put(COL_REGEX_RUN_PROMPT, script.isRunOnPrompt() ? 1 : 0);
        values.put(COL_REGEX_ENABLE, script.isEnabled() ? 1 : 0);
        values.put(COL_REGEX_ORDER, script.getOrderIndex());
        values.put(COL_REGEX_MIN_DEPTH, script.getMinDepth());
        values.put(COL_REGEX_MAX_DEPTH, script.getMaxDepth());
        db.insert(TABLE_REGEX_SCRIPT, null, values);
    }

    public void updateRegexScript(RegexScriptBean script) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_REGEX_NAME, script.getName());
        values.put(COL_REGEX_PATTERN, script.getPattern());
        values.put(COL_REGEX_REPLACE, script.getReplacement());
        values.put(COL_REGEX_CHAR_ID, script.getCharacterId());
        values.put(COL_REGEX_RUN_USER, script.isRunOnUser() ? 1 : 0);
        values.put(COL_REGEX_RUN_AI, script.isRunOnAI() ? 1 : 0);
        values.put(COL_REGEX_RUN_DISPLAY, script.isRunOnDisplay() ? 1 : 0);
        values.put(COL_REGEX_RUN_PROMPT, script.isRunOnPrompt() ? 1 : 0);
        values.put(COL_REGEX_ENABLE, script.isEnabled() ? 1 : 0);
        values.put(COL_REGEX_ORDER, script.getOrderIndex());
        values.put(COL_REGEX_MIN_DEPTH, script.getMinDepth());
        values.put(COL_REGEX_MAX_DEPTH, script.getMaxDepth());
        db.update(TABLE_REGEX_SCRIPT, values, COL_REGEX_ID + "=?", new String[]{String.valueOf(script.getId())});
    }

    public void deleteRegexScript(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_REGEX_SCRIPT, COL_REGEX_ID + "=?", new String[]{String.valueOf(id)});
    }
}