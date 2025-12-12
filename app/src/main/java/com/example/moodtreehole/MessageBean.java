package com.example.moodtreehole;

import java.io.Serializable;

/**
 * 消息实体类 (最终标准版)
 * <p>
 * 配合 DatabaseHelper V11 使用。
 * 核心特性：
 * 1. [兼容性] 角色常量保持 1(User)/2(AI)/3(System)。
 * 2. [功能性] 包含 isHidden 字段，支持幽灵消息模式 (Ghost Message)。
 * 3. [稳定性] getContent() 增加空值保护，防止 UI 渲染崩溃。
 */
public class MessageBean implements Serializable {

    // === 角色常量定义 (严格对应数据库值) ===
    public static final int ROLE_USER = 1;
    public static final int ROLE_AI = 2;
    public static final int ROLE_SYSTEM = 3; // 用于世界书插入或系统提示

    private int id;
    private int sessionId;
    private int role;        // 1=User, 2=AI, 3=System
    private String content;  // 消息内容
    private boolean isHidden; // true: 幽灵消息 (存在于界面但不会被发送给AI)

    // --- 构造函数区域 ---

    /**
     * 无参构造 (保留给序列化工具使用)
     */
    public MessageBean() {
    }

    /**
     * 新建消息时的构造函数 (默认不隐藏)
     * ID 由数据库自动生成
     *
     * @param sessionId 会话ID
     * @param role      角色
     * @param content   内容
     */
    public MessageBean(int sessionId, int role, String content) {
        this(sessionId, role, content, false);
    }

    /**
     * 新建消息时的构造函数 (指定隐藏状态)
     *
     * @param sessionId 会话ID
     * @param role      角色
     * @param content   内容
     * @param isHidden  是否隐藏
     */
    public MessageBean(int sessionId, int role, String content, boolean isHidden) {
        this.sessionId = sessionId;
        this.role = role;
        this.content = content;
        this.isHidden = isHidden;
    }

    /**
     * 数据库读取时的完整构造函数
     * (DatabaseHelper 必须调用此构造函数)
     *
     * @param id        消息ID
     * @param sessionId 会话ID
     * @param role      角色
     * @param content   内容
     * @param isHidden  是否隐藏
     */
    public MessageBean(int id, int sessionId, int role, String content, boolean isHidden) {
        this.id = id;
        this.sessionId = sessionId;
        this.role = role;
        this.content = content;
        this.isHidden = isHidden;
    }

    /**
     * [兼容性] 旧代码构造函数 (防止旧代码报错)
     * 自动映射到 isHidden=false
     */
    public MessageBean(int id, int sessionId, int role, String content) {
        this(id, sessionId, role, content, false);
    }

    // --- Getters and Setters ---

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getSessionId() {
        return sessionId;
    }

    public void setSessionId(int sessionId) {
        this.sessionId = sessionId;
    }

    public int getRole() {
        return role;
    }

    public void setRole(int role) {
        this.role = role;
    }

    /**
     * 获取消息内容 (安全版)
     * 修复：增加非空判断，防止返回 null 导致 Adapter 崩溃
     */
    public String getContent() {
        return content == null ? "" : content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public boolean isHidden() {
        return isHidden;
    }

    public void setHidden(boolean hidden) {
        isHidden = hidden;
    }

    // --- 辅助方法 (方便 Adapter 调用) ---

    public boolean isUser() {
        return role == ROLE_USER;
    }

    public boolean isAI() {
        return role == ROLE_AI;
    }

    public boolean isSystem() {
        return role == ROLE_SYSTEM;
    }
}