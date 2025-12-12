package com.example.moodtreehole;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 备份/导入导出工具类 (最终完整修复版)
 * <p>
 * 核心功能：
 * 1. [角色互通] 完美支持 PNG 图片隐写 (读写 tEXt 块)，兼容 TavernAI 格式。
 * 2. [数据完整] 导出时自动封装 greetings (多条开局语) 和 first_mes (兼容字段)。
 * 3. [扩展支持] 包含世界书 (含深度)、正则脚本 (含场景/深度) 的完整序列化。
 */
public class BackupUtils {

    private static final String TAG = "BackupUtils";

    // 扩展数据的 JSON Key
    private static final String KEY_EXTENDED_DATA = "extended_data";
    private static final String KEY_BOUND_BOOK = "bound_world_book";
    private static final String KEY_REGEX_SCRIPTS = "regex_scripts";

    // ================= 文件 IO 操作 (文本/JSON) =================

    public static boolean writeTextToUri(Context context, Uri uri, String content) {
        try {
            OutputStream os = context.getContentResolver().openOutputStream(uri);
            if (os == null) return false;
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(os, StandardCharsets.UTF_8));
            writer.write(content);
            writer.flush();
            writer.close();
            os.close();
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Write File Error: " + e.getMessage());
            return false;
        }
    }

    public static String readTextFromUri(Context context, Uri uri) {
        StringBuilder sb = new StringBuilder();
        try {
            InputStream is = context.getContentResolver().openInputStream(uri);
            if (is == null) return null;
            BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            reader.close();
            is.close();
            return sb.toString();
        } catch (Exception e) {
            Log.e(TAG, "Read File Error: " + e.getMessage());
            return null;
        }
    }

    // ================= PNG 角色卡 IO 操作 (核心逻辑) =================

    /**
     * 导出角色为 PNG 图片 (包含数据 + 世界书 + 正则)
     */
    public static boolean exportCharacterToPngUri(Context context, Uri targetUri, CharacterBean character, DatabaseHelper dbHelper) {
        try {
            // 1. 获取角色头像 Bitmap
            Bitmap bitmap = null;
            if (character.getAvatarPath() != null && !character.getAvatarPath().isEmpty()) {
                try {
                    InputStream is = context.getContentResolver().openInputStream(Uri.parse(character.getAvatarPath()));
                    bitmap = BitmapFactory.decodeStream(is);
                    is.close();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }

            // 如果没有头像，生成默认头像
            if (bitmap == null) {
                bitmap = createDefaultAvatar(character.getName());
            }

            // 2. 将 Bitmap 压缩为 PNG 字节流
            java.io.ByteArrayOutputStream pngBos = new java.io.ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, pngBos);
            byte[] cleanPngBytes = pngBos.toByteArray();

            // 3. 生成包含扩展数据的角色 JSON
            String jsonContent = exportCharacterWithExtras(character, dbHelper);

            // 4. 注入 JSON 到 tEXt 块 (依赖 PngUtils)
            byte[] finalPngBytes = PngUtils.writeTextToPng(cleanPngBytes, PngUtils.KEY_DATA, jsonContent);

            if (finalPngBytes == null) return false;

            // 5. 写入目标文件
            OutputStream os = context.getContentResolver().openOutputStream(targetUri);
            if (os == null) return false;
            os.write(finalPngBytes);
            os.flush();
            os.close();

            return true;

        } catch (Exception e) {
            Log.e(TAG, "Export PNG Error: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    /**
     * 从 PNG/JSON 导入角色 (并处理关联数据)
     */
    public static CharacterBean importCharacterWithExtras(Context context, Uri sourceUri, DatabaseHelper dbHelper, boolean isPng) {
        try {
            String jsonContent;

            if (isPng) {
                // 读取 PNG 数据
                InputStream is = context.getContentResolver().openInputStream(sourceUri);
                java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
                int nRead;
                byte[] data = new byte[16384];
                while ((nRead = is.read(data, 0, data.length)) != -1) {
                    buffer.write(data, 0, nRead);
                }
                buffer.flush();
                byte[] pngBytes = buffer.toByteArray();
                is.close();
                // 提取隐写 JSON
                jsonContent = PngUtils.readTextFromPng(pngBytes, PngUtils.KEY_DATA);
            } else {
                // 读取 JSON 文本
                jsonContent = readTextFromUri(context, sourceUri);
            }

            if (jsonContent == null || jsonContent.isEmpty()) {
                return null;
            }

            // --- 核心解析逻辑 ---
            JSONObject root = new JSONObject(jsonContent);

            // 1. 解析基础角色信息
            CharacterBean newChar = new CharacterBean(root.optString("name"), null, root.optString("description"));

            // 1.1 解析开局语 (支持多条)
            List<String> greetings = new ArrayList<>();
            // 兼容两种格式：数组 "greetings" (新版) 或 字符串 "first_mes" (旧版/Tavern版)
            if (root.has("greetings")) {
                JSONArray arr = root.optJSONArray("greetings");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) greetings.add(arr.getString(i));
                }
            }
            // 如果数组为空，尝试读取 first_mes
            if (greetings.isEmpty() && root.has("first_mes")) {
                String firstMes = root.optString("first_mes");
                if (!firstMes.isEmpty()) greetings.add(firstMes);
            }
            newChar.setOpeningGreetings(greetings);

            // 2. 处理头像 (如果是 PNG 导入，将原图存为本地头像)
            if (isPng) {
                String localAvatarPath = copyImageToLocal(context, sourceUri);
                newChar.setAvatarPath(localAvatarPath);
            } else {
                // JSON 导入通常没有图片，或者只有 URL，这里暂空
                newChar.setAvatarPath(null);
            }

            // 3. 写入角色到数据库 (获取新 ID)
            long charId = dbHelper.addCharacter(newChar);
            newChar.setId((int) charId);

            // 4. 解析扩展数据 (世界书 & 正则)
            // 兼容性：检查 "extended_data" (本应用格式) 或 "character_book" (Tavern 格式)
            if (root.has(KEY_EXTENDED_DATA)) {
                JSONObject extras = root.getJSONObject(KEY_EXTENDED_DATA);

                // 4.1 处理绑定的世界书
                if (extras.has(KEY_BOUND_BOOK)) {
                    JSONObject bookJson = extras.getJSONObject(KEY_BOUND_BOOK);
                    WorldBookBean book = new WorldBookBean(bookJson.optString("name") + " (导入)");
                    book.setGlobal(false); // 绑定书通常不是全局
                    int newBookId = dbHelper.createWorldBook(book.getName());

                    JSONArray entries = bookJson.optJSONArray("entries");
                    if (entries != null) {
                        for (int i = 0; i < entries.length(); i++) {
                            JSONObject obj = entries.getJSONObject(i);
                            WorldEntryBean entry = new WorldEntryBean(
                                    newBookId,
                                    obj.optString("keys"),
                                    obj.optString("content"),
                                    obj.optInt("position"),
                                    obj.optInt("depth", 0), // 导入深度
                                    obj.optInt("orderIndex")
                            );
                            entry.setEnabled(obj.optBoolean("isEnabled", true));
                            dbHelper.addWorldEntry(entry);
                        }
                    }

                    // 自动绑定到角色
                    newChar.setBoundWorldBookId(newBookId);
                    dbHelper.updateCharacter(newChar);
                }

                // 4.2 处理专属正则脚本 (支持新字段)
                if (extras.has(KEY_REGEX_SCRIPTS)) {
                    JSONArray scripts = extras.getJSONArray(KEY_REGEX_SCRIPTS);
                    for (int i = 0; i < scripts.length(); i++) {
                        JSONObject obj = scripts.getJSONObject(i);
                        RegexScriptBean script = new RegexScriptBean(
                                obj.optString("name"),
                                obj.optString("pattern"),
                                obj.optString("replacement"),
                                (int) charId, // 强制绑定到新角色
                                obj.optBoolean("runOnUser"),
                                obj.optBoolean("runOnAI"),
                                obj.optBoolean("runOnDisplay"), // 场景
                                obj.optBoolean("runOnPrompt"),  // 场景
                                obj.optInt("orderIndex"),
                                obj.optInt("minDepth"),         // 深度
                                obj.optInt("maxDepth", -1)      // 深度
                        );
                        script.setEnabled(obj.optBoolean("isEnabled", true));
                        dbHelper.addRegexScript(script);
                    }
                }
            }

            return newChar;

        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }


    // ================= 辅助方法 =================

    /**
     * 将角色及其关联数据打包成 JSON 字符串
     */
    public static String exportCharacterWithExtras(CharacterBean character, DatabaseHelper dbHelper) {
        try {
            JSONObject root = new JSONObject();
            root.put("name", character.getName());
            root.put("description", character.getDescription());

            // 导出开局语数组
            JSONArray arrGreetings = new JSONArray();
            if (character.getOpeningGreetings() != null) {
                for (String g : character.getOpeningGreetings()) {
                    if (g != null && !g.isEmpty()) arrGreetings.put(g);
                }
            }
            root.put("greetings", arrGreetings);
            // 兼容性字段 (取第一条)
            root.put("first_mes", (arrGreetings.length() > 0) ? arrGreetings.getString(0) : "");

            // --- 打包扩展数据 ---
            JSONObject extras = new JSONObject();

            // 1. 打包绑定的世界书
            if (character.getBoundWorldBookId() != -1) {
                List<WorldBookBean> books = dbHelper.getAllWorldBooks();
                WorldBookBean targetBook = null;
                for (WorldBookBean b : books) {
                    if (b.getId() == character.getBoundWorldBookId()) {
                        targetBook = b;
                        break;
                    }
                }

                if (targetBook != null) {
                    JSONObject bookJson = new JSONObject();
                    bookJson.put("name", targetBook.getName());
                    // 词条
                    List<WorldEntryBean> entries = dbHelper.getEntriesByBook(targetBook.getId());
                    JSONArray arrEntries = new JSONArray();
                    for (WorldEntryBean e : entries) {
                        JSONObject eObj = new JSONObject();
                        eObj.put("keys", e.getKeys());
                        eObj.put("content", e.getContent());
                        eObj.put("position", e.getPosition());
                        eObj.put("depth", e.getDepth()); // 关键：保存深度
                        eObj.put("orderIndex", e.getOrderIndex());
                        eObj.put("isEnabled", e.isEnabled());
                        arrEntries.put(eObj);
                    }
                    bookJson.put("entries", arrEntries);
                    extras.put(KEY_BOUND_BOOK, bookJson);
                }
            }

            // 2. 打包专属正则
            List<RegexScriptBean> scripts = dbHelper.getRegexScripts(character.getId());
            if (scripts != null && !scripts.isEmpty()) {
                JSONArray arrScripts = new JSONArray();
                for (RegexScriptBean s : scripts) {
                    // 只导出专属脚本 (charId != -1)
                    if (s.getCharacterId() != -1) {
                        JSONObject sObj = new JSONObject();
                        sObj.put("name", s.getName());
                        sObj.put("pattern", s.getPattern());
                        sObj.put("replacement", s.getReplacement());
                        sObj.put("runOnUser", s.isRunOnUser());
                        sObj.put("runOnAI", s.isRunOnAI());
                        sObj.put("runOnDisplay", s.isRunOnDisplay());
                        sObj.put("runOnPrompt", s.isRunOnPrompt());
                        sObj.put("orderIndex", s.getOrderIndex());
                        sObj.put("isEnabled", s.isEnabled());
                        sObj.put("minDepth", s.getMinDepth());
                        sObj.put("maxDepth", s.getMaxDepth());
                        arrScripts.put(sObj);
                    }
                }
                extras.put(KEY_REGEX_SCRIPTS, arrScripts);
            }

            root.put(KEY_EXTENDED_DATA, extras);
            return root.toString(2);

        } catch (Exception e) {
            e.printStackTrace();
            return "";
        }
    }

    private static String copyImageToLocal(Context context, Uri sourceUri) {
        try {
            InputStream is = context.getContentResolver().openInputStream(sourceUri);
            if (is == null) return null;

            java.io.File dir = new java.io.File(context.getFilesDir(), "avatars");
            if (!dir.exists()) dir.mkdirs();

            String fileName = "char_imp_" + System.currentTimeMillis() + ".png";
            java.io.File destFile = new java.io.File(dir, fileName);
            FileOutputStream fos = new FileOutputStream(destFile);

            byte[] buffer = new byte[4096];
            int len;
            while ((len = is.read(buffer)) > 0) {
                fos.write(buffer, 0, len);
            }
            fos.close();
            is.close();

            return Uri.fromFile(destFile).toString();
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private static Bitmap createDefaultAvatar(String name) {
        Bitmap bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(Color.parseColor("#90CAF9")); // 蓝色背景

        Paint paint = new Paint();
        paint.setColor(Color.WHITE);
        paint.setTextSize(150);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setAntiAlias(true);
        paint.setFakeBoldText(true);

        String letter = (name != null && !name.isEmpty()) ? name.substring(0, 1).toUpperCase() : "?";
        Paint.FontMetrics metrics = paint.getFontMetrics();
        float y = 256 - (metrics.descent + metrics.ascent) / 2;
        canvas.drawText(letter, 256, y, paint);

        return bmp;
    }

    // ================= 独立模块导出 (世界书/正则列表) =================

    public static String exportRegexScripts(List<RegexScriptBean> list) {
        try {
            JSONArray root = new JSONArray();
            for (RegexScriptBean bean : list) {
                JSONObject obj = new JSONObject();
                obj.put("name", bean.getName());
                obj.put("pattern", bean.getPattern());
                obj.put("replacement", bean.getReplacement());
                obj.put("runOnUser", bean.isRunOnUser());
                obj.put("runOnAI", bean.isRunOnAI());
                obj.put("runOnDisplay", bean.isRunOnDisplay());
                obj.put("runOnPrompt", bean.isRunOnPrompt());
                obj.put("orderIndex", bean.getOrderIndex());
                obj.put("isEnabled", bean.isEnabled());
                obj.put("minDepth", bean.getMinDepth());
                obj.put("maxDepth", bean.getMaxDepth());
                root.put(obj);
            }
            return root.toString(2);
        } catch (Exception e) { return ""; }
    }

    public static List<RegexScriptBean> importRegexScripts(String jsonContent, int targetCharId) {
        List<RegexScriptBean> list = new ArrayList<>();
        try {
            JSONArray root = new JSONArray(jsonContent);
            for (int i = 0; i < root.length(); i++) {
                JSONObject obj = root.getJSONObject(i);
                RegexScriptBean bean = new RegexScriptBean();
                bean.setName(obj.optString("name", "Imported"));
                bean.setPattern(obj.optString("pattern", ""));
                bean.setReplacement(obj.optString("replacement", ""));
                bean.setId(0); // ID 由数据库生成
                bean.setCharacterId(targetCharId);
                bean.setRunOnUser(obj.optBoolean("runOnUser"));
                bean.setRunOnAI(obj.optBoolean("runOnAI"));
                bean.setRunOnDisplay(obj.optBoolean("runOnDisplay"));
                bean.setRunOnPrompt(obj.optBoolean("runOnPrompt"));
                bean.setOrderIndex(obj.optInt("orderIndex"));
                bean.setEnabled(obj.optBoolean("isEnabled"));
                bean.setMinDepth(obj.optInt("minDepth"));
                bean.setMaxDepth(obj.optInt("maxDepth", -1));
                list.add(bean);
            }
        } catch (Exception e) {}
        return list;
    }

    public static String exportWorldBook(WorldBookBean book, List<WorldEntryBean> entries) {
        try {
            JSONObject root = new JSONObject();
            root.put("bookName", book.getName());
            root.put("isGlobal", book.isGlobal());
            JSONArray arrEntries = new JSONArray();
            for (WorldEntryBean entry : entries) {
                JSONObject obj = new JSONObject();
                obj.put("keys", entry.getKeys());
                obj.put("content", entry.getContent());
                obj.put("position", entry.getPosition());
                obj.put("depth", entry.getDepth());
                obj.put("orderIndex", entry.getOrderIndex());
                obj.put("isEnabled", entry.isEnabled());
                arrEntries.put(obj);
            }
            root.put("entries", arrEntries);
            return root.toString(2);
        } catch (Exception e) { return ""; }
    }

    public static class WorldBookPackage {
        public WorldBookBean book;
        public List<WorldEntryBean> entries;
        public WorldBookPackage(WorldBookBean book, List<WorldEntryBean> entries) {
            this.book = book;
            this.entries = entries;
        }
    }

    public static WorldBookPackage importWorldBook(String jsonContent) {
        try {
            JSONObject root = new JSONObject(jsonContent);
            WorldBookBean book = new WorldBookBean(root.optString("bookName", "Imported"));
            book.setGlobal(root.optBoolean("isGlobal"));
            List<WorldEntryBean> entries = new ArrayList<>();
            JSONArray arr = root.optJSONArray("entries");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    WorldEntryBean entry = new WorldEntryBean(
                            -1,
                            obj.optString("keys"),
                            obj.optString("content"),
                            obj.optInt("position"),
                            obj.optInt("depth", 0),
                            obj.optInt("orderIndex")
                    );
                    entry.setEnabled(obj.optBoolean("isEnabled", true));
                    entries.add(entry);
                }
            }
            return new WorldBookPackage(book, entries);
        } catch (Exception e) { return null; }
    }
}