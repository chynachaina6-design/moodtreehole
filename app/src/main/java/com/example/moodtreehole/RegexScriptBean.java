package com.example.moodtreehole;

import java.io.Serializable;

/**
 * 正则脚本实体类
 * <p>
 * 核心逻辑映射：
 * 1. 作用目标 (Target): 是针对用户发的消息，还是 AI 发的消息？ (runOnUser / runOnAI)
 * 2. 作用场景 (Scene): 是在聊天界面显示时生效，还是在发送 Prompt 时生效？ (runOnDisplay / runOnPrompt)
 * 3. 作用深度 (Depth): 脚本只在历史记录的特定深度范围内生效 (minDepth / maxDepth)
 */
public class RegexScriptBean implements Serializable {

    private int id;
    private String name;        // 脚本名称 (方便用户识别)
    private String pattern;     // 正则表达式 (支持 DOTALL)
    private String replacement; // 替换内容 (空字符串代表删除)
    private int characterId;    // -1 表示全局脚本，其他值为特定角色ID

    // --- 作用目标 (Who) ---
    private boolean runOnUser; // 是否作用于用户发出的消息
    private boolean runOnAI;   // 是否作用于 AI 回复的消息 (包括 System 消息)

    // --- 作用场景 (Where) ---
    // SCENE_DISPLAY: 聊天气泡显示时 (ChatAdapter)
    // SCENE_PROMPT:  构建上下文发送给 AI 时 (PromptBuilder)
    private boolean runOnDisplay;
    private boolean runOnPrompt;

    // --- 排序与开关 ---
    private int orderIndex;    // 执行顺序 (权重)，数值越小越先执行
    private boolean isEnabled; // 总开关

    // --- 深度控制 (渐进式) ---
    // 0 = 最新一条消息
    // 1 = 上一条消息
    // ...
    private int minDepth;      // 起始深度 (包含)
    private int maxDepth;      // 截止深度 (包含)，-1 表示无限制 (无限深)

    // 无参构造
    public RegexScriptBean() {}

    /**
     * 全参构造函数 (用于 DatabaseHelper 读取)
     */
    public RegexScriptBean(int id, String name, String pattern, String replacement,
                           int characterId, boolean runOnUser, boolean runOnAI,
                           boolean runOnDisplay, boolean runOnPrompt,
                           int orderIndex, boolean isEnabled, int minDepth, int maxDepth) {
        this.id = id;
        this.name = name;
        this.pattern = pattern;
        this.replacement = replacement;
        this.characterId = characterId;
        this.runOnUser = runOnUser;
        this.runOnAI = runOnAI;
        this.runOnDisplay = runOnDisplay;
        this.runOnPrompt = runOnPrompt;
        this.orderIndex = orderIndex;
        this.isEnabled = isEnabled;
        this.minDepth = minDepth;
        this.maxDepth = maxDepth;
    }

    /**
     * 新建脚本时的构造函数
     */
    public RegexScriptBean(String name, String pattern, String replacement, int characterId,
                           boolean runOnUser, boolean runOnAI,
                           boolean runOnDisplay, boolean runOnPrompt,
                           int orderIndex, int minDepth, int maxDepth) {
        this.name = name;
        this.pattern = pattern;
        this.replacement = replacement;
        this.characterId = characterId;
        this.runOnUser = runOnUser;
        this.runOnAI = runOnAI;
        this.runOnDisplay = runOnDisplay;
        this.runOnPrompt = runOnPrompt;
        this.orderIndex = orderIndex;
        this.minDepth = minDepth;
        this.maxDepth = maxDepth;
        this.isEnabled = true; // 新建默认开启
    }

    // --- Getters and Setters ---

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getPattern() { return pattern; }
    public void setPattern(String pattern) { this.pattern = pattern; }

    public String getReplacement() { return replacement; }
    public void setReplacement(String replacement) { this.replacement = replacement; }

    public int getCharacterId() { return characterId; }
    public void setCharacterId(int characterId) { this.characterId = characterId; }

    public boolean isRunOnUser() { return runOnUser; }
    public void setRunOnUser(boolean runOnUser) { this.runOnUser = runOnUser; }

    public boolean isRunOnAI() { return runOnAI; }
    public void setRunOnAI(boolean runOnAI) { this.runOnAI = runOnAI; }

    public boolean isRunOnDisplay() { return runOnDisplay; }
    public void setRunOnDisplay(boolean runOnDisplay) { this.runOnDisplay = runOnDisplay; }

    public boolean isRunOnPrompt() { return runOnPrompt; }
    public void setRunOnPrompt(boolean runOnPrompt) { this.runOnPrompt = runOnPrompt; }

    public int getOrderIndex() { return orderIndex; }
    public void setOrderIndex(int orderIndex) { this.orderIndex = orderIndex; }

    public boolean isEnabled() { return isEnabled; }
    public void setEnabled(boolean enabled) { isEnabled = enabled; }

    public int getMinDepth() { return minDepth; }
    public void setMinDepth(int minDepth) { this.minDepth = minDepth; }

    public int getMaxDepth() { return maxDepth; }
    public void setMaxDepth(int maxDepth) { this.maxDepth = maxDepth; }

    // --- UI 辅助方法 ---

    /**
     * 辅助判断：是否为“仅显示”修正脚本
     * (例如：将 *text* 渲染为斜体，但不影响发送给 AI 的内容)
     */
    public boolean isDisplayOnly() {
        return runOnDisplay && !runOnPrompt;
    }

    /**
     * 辅助判断：是否为“仅 Prompt”清洗脚本
     * (例如：删除 (thinking...) 思维链，不想让用户看到，也不想让它污染下一次上下文)
     * 注意：通常思维链是不想发给 AI，但想让用户看到？或者都不想？
     * 场景：用户想隐藏思维链 -> runOnDisplay=false.
     * 场景：不想让 AI 复读思维链 -> runOnPrompt=true (替换为空).
     */
    public boolean isPromptOnly() {
        return !runOnDisplay && runOnPrompt;
    }
}