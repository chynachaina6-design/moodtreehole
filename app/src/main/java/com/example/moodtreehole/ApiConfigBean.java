package com.example.moodtreehole;

import java.io.Serializable;

/**
 * API 配置实体类
 * <p>
 * 核心功能：
 * 1. 定义接口类型常量 (OpenAI / Gemini)。
 * 2. 存储 API 连接所需的关键信息 (URL, Key, Model)。
 * 3. 标记当前选中的接口。
 */
public class ApiConfigBean implements Serializable {

    // 接口类型常量
    // 0: OpenAI 兼容模式 (DeepSeek, ChatGPT, 以及各种 LLM 的反代/中转服务)
    public static final int TYPE_OPENAI_COMPATIBLE = 0;

    // 1: Google Gemini 原生接口 (直接通过 googleapis.com 调用)
    public static final int TYPE_GEMINI_NATIVE = 1;

    private int id;
    private String name;        // 配置名称 (如: "我的DeepSeek", "Gemini反代")
    private int type;           // 接口类型 (TYPE_OPENAI_COMPATIBLE / TYPE_GEMINI_NATIVE)
    private String apiUrl;      // Base URL (仅 OpenAI 模式需要)
    private String apiKey;      // API Key
    private String modelName;   // 模型名称 (deepseek-chat, gemini-1.5-flash, etc.)
    private boolean isSelected; // 是否当前正在使用

    /**
     * 数据库读取构造函数
     */
    public ApiConfigBean(int id, String name, int type, String apiUrl, String apiKey, String modelName, boolean isSelected) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.apiUrl = apiUrl;
        this.apiKey = apiKey;
        this.modelName = modelName;
        this.isSelected = isSelected;
    }

    /**
     * 新建配置时的构造函数
     */
    public ApiConfigBean(String name, int type, String apiUrl, String apiKey, String modelName) {
        this.name = name;
        this.type = type;
        this.apiUrl = apiUrl;
        this.apiKey = apiKey;
        this.modelName = modelName;
        this.isSelected = false;
    }

    // --- Getters and Setters ---

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public int getType() { return type; }
    public void setType(int type) { this.type = type; }

    public String getApiUrl() { return apiUrl; }
    public void setApiUrl(String apiUrl) { this.apiUrl = apiUrl; }

    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }

    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }

    public boolean isSelected() { return isSelected; }
    public void setSelected(boolean selected) { isSelected = selected; }
}