package com.example.moodtreehole;

import java.io.Serializable;

/**
 * 世界书词条实体类 (最终完整版)
 * <p>
 * 核心升级：
 * 1. 新增 {@link #POS_SUFFIX} (Pos 5) 层级，位于用户最新输入之后，作为最终的“回复锚点”。
 * <p>
 * 对应 PromptBuilder 结构：
 * - Pos 0: Top Layer (System Head)
 * - Pos 1: Top Layer (After Char)
 * - Pos 2: Mid Layer (Before Example / World Info)
 * - Pos 3: Mid Layer (After Example / Extra Rule)
 * - Pos 4: Inject Layer (Inside History @Depth)
 * - Pos 5: Bottom Layer (Suffix / Anchor) -> [NEW!] 紧贴 AI 生成之前
 */
public class WorldEntryBean implements Serializable {

    // === 插入位置常量 ===

    // 0: System 头部 / 角色定义之前 (最强前置铺垫)
    public static final int POS_BEFORE_CHAR_DEF = 0;

    // 1: 角色定义之后 (Trait / 补充设定 / 身体特征)
    public static final int POS_AFTER_CHAR_DEF = 1;

    // 2: 示例前 (World Info / 环境描写 / 当前状态)
    public static final int POS_BEFORE_EXAMPLE = 2;

    // 3: 示例后 (Extra Rule / 输出格式要求 / 越狱指令)
    public static final int POS_AFTER_EXAMPLE = 3;

    // 4: @D (深度插入)：插入到历史记录的特定楼层 (三明治夹心)
    public static final int POS_AT_DEPTH = 4;

    // 5: [新增] 回复锚点 / 后缀 (Suffix)：位于用户最新输入之后，紧贴 AI 生成
    // 作用：强行纠正回复格式，或作为最后时刻的指令
    public static final int POS_SUFFIX = 5;

    private int id;
    private int bookId;
    private String keys;       // 触发词 (支持逗号分隔，为空则常驻)
    private String content;    // 实际注入的内容
    private int position;      // 插入位置 (0-5)
    private int depth;         // 深度 (仅当 position == POS_AT_DEPTH 时生效)
    private int orderIndex;    // 排序权重 (越小越靠前)
    private boolean isEnabled; // 是否启用

    // --- 构造函数 ---

    /**
     * 无参构造
     */
    public WorldEntryBean() {
    }

    /**
     * 数据库读取构造函数 (包含 ID)
     */
    public WorldEntryBean(int id, int bookId, String keys, String content, int position, int depth, int orderIndex, boolean isEnabled) {
        this.id = id;
        this.bookId = bookId;
        this.keys = keys;
        this.content = content;
        this.position = position;
        this.depth = depth;
        this.orderIndex = orderIndex;
        this.isEnabled = isEnabled;
    }

    /**
     * 新建词条时的构造函数 (无 ID，默认启用)
     */
    public WorldEntryBean(int bookId, String keys, String content, int position, int depth, int orderIndex) {
        this.bookId = bookId;
        this.keys = keys;
        this.content = content;
        this.position = position;
        this.depth = depth;
        this.orderIndex = orderIndex;
        this.isEnabled = true; // 默认启用
    }

    // --- Getters and Setters ---

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getBookId() { return bookId; }
    public void setBookId(int bookId) { this.bookId = bookId; }

    public String getKeys() { return keys; }
    public void setKeys(String keys) { this.keys = keys; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public int getPosition() { return position; }
    public void setPosition(int position) { this.position = position; }

    public int getDepth() { return depth; }
    public void setDepth(int depth) { this.depth = depth; }

    public int getOrderIndex() { return orderIndex; }
    public void setOrderIndex(int orderIndex) { this.orderIndex = orderIndex; }

    public boolean isEnabled() { return isEnabled; }
    public void setEnabled(boolean enabled) { isEnabled = enabled; }

    // --- 辅助方法 ---

    /**
     * 获取位置的易读描述 (用于 UI 显示)
     */
    public String getPositionDescription() {
        switch (position) {
            case POS_BEFORE_CHAR_DEF: return "0: 前置 (System Head)";
            case POS_AFTER_CHAR_DEF:  return "1: 角色后 (Trait)";
            case POS_BEFORE_EXAMPLE:  return "2: 示例前 (World Info)";
            case POS_AFTER_EXAMPLE:   return "3: 示例后 (Extra Rule)";
            case POS_AT_DEPTH:        return "4: @D 深度插入 (Inject)";
            case POS_SUFFIX:          return "5: 回复锚点 (Suffix)";
            default:                  return "未知位置";
        }
    }
}