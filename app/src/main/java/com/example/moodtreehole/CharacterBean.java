package com.example.moodtreehole;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 角色实体类 (最终完整版)
 * <p>
 * 核心升级：
 * 1. 完美支持多条开局语 (Opening Greetings)，用于预览模式切换。
 * 2. 内置 JSON 转换逻辑，确保数据库存取和 PNG 导出时不丢失数据。
 * 3. 实现了 Serializable 接口，支持 Intent 传递。
 */
public class CharacterBean implements Serializable {

    private static final long serialVersionUID = 1L; // 序列化版本号，防止冲突

    private int id;
    private String name;
    private String avatarPath; // 头像 URI 字符串 (本地路径或 SAF URI)
    private String description; // 核心人设/Prompt
    private int boundWorldBookId; // 绑定的世界书ID，-1表示未绑定

    // 存储多条开局语 (内存中为 List，数据库中为 JSON String)
    private List<String> openingGreetings;

    /**
     * 数据库读取专用构造函数
     *
     * @param id               角色ID
     * @param name             角色名
     * @param avatarPath       头像路径
     * @param description      描述
     * @param boundWorldBookId 绑定的世界书ID
     * @param greetingsJson    数据库存储的 JSON 字符串
     */
    public CharacterBean(int id, String name, String avatarPath, String description, int boundWorldBookId, String greetingsJson) {
        this.id = id;
        this.name = name;
        this.avatarPath = avatarPath;
        this.description = description;
        this.boundWorldBookId = boundWorldBookId;
        this.openingGreetings = parseGreetings(greetingsJson);
    }

    /**
     * 新建角色专用构造函数 (默认)
     */
    public CharacterBean(String name, String avatarPath, String description) {
        this.name = name;
        this.avatarPath = avatarPath;
        this.description = description;
        this.boundWorldBookId = -1; // 默认不绑定
        this.openingGreetings = new ArrayList<>();
        // 默认添加一条空的，方便 UI 编辑
        this.openingGreetings.add("");
    }

    // --- 核心逻辑：JSON 与 List 互转 ---

    /**
     * 解析数据库/PNG中的 JSON 字符串为 List
     * JSONArray 会自动处理转义字符，修复换行断裂问题
     */
    private List<String> parseGreetings(String json) {
        List<String> list = new ArrayList<>();
        if (TextUtils.isEmpty(json)) {
            return list;
        }
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                String item = array.optString(i, "");
                // 允许存入空字符串，因为用户可能想留空行
                if (item != null) {
                    list.add(item);
                }
            }
        } catch (JSONException e) {
            e.printStackTrace();
            // 兼容性处理：如果解析失败（可能是旧数据的纯文本），直接作为单条存入
            if (!json.trim().equals("[]") && !json.trim().isEmpty()) {
                list.add(json);
            }
        }
        return list;
    }

    /**
     * 将 List 转换为 JSON 字符串存入数据库/PNG
     * 自动转义换行符，确保多排文字不中断
     */
    public String getOpeningGreetingsJson() {
        if (openingGreetings == null) {
            openingGreetings = new ArrayList<>();
        }
        // 过滤：只有当列表里全是空字符串时，才存为空数组，否则保留用户输入的结构
        // 但为了清洁，我们在 export 时通常会做一次清洗，这里保持原始数据
        return new JSONArray(openingGreetings).toString();
    }

    // --- Getters and Setters ---

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAvatarPath() {
        return avatarPath;
    }

    public void setAvatarPath(String avatarPath) {
        this.avatarPath = avatarPath;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public int getBoundWorldBookId() {
        return boundWorldBookId;
    }

    public void setBoundWorldBookId(int boundWorldBookId) {
        this.boundWorldBookId = boundWorldBookId;
    }

    /**
     * 获取开局语列表 (永远不返回 null)
     */
    public List<String> getOpeningGreetings() {
        if (openingGreetings == null) {
            openingGreetings = new ArrayList<>();
        }
        return openingGreetings;
    }

    public void setOpeningGreetings(List<String> openingGreetings) {
        this.openingGreetings = openingGreetings;
    }

    /**
     * 快捷方法：添加一条开局语
     */
    public void addOpeningGreeting(String greeting) {
        if (greeting != null) {
            getOpeningGreetings().add(greeting);
        }
    }

    /**
     * 快捷方法：获取第一条开局语 (用于列表预览)
     */
    public String getFirstGreeting() {
        List<String> list = getOpeningGreetings();
        if (!list.isEmpty()) {
            return list.get(0);
        }
        return "";
    }
}