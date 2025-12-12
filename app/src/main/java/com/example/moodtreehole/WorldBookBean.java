package com.example.moodtreehole;

import java.io.Serializable;

/**
 * 世界书实体类
 * <p>
 * 属性：
 * 1. isGlobal: 标记该书是否为“全局世界书”。
 *    全局书中的词条会对所有角色的所有对话生效 (常驻或触发)。
 *    非全局书 (绑定书) 仅对绑定了该书的角色生效。
 */
public class WorldBookBean implements Serializable {
    private int id;
    private String name;
    private boolean isGlobal;

    /**
     * 数据库读取时的完整构造函数
     */
    public WorldBookBean(int id, String name, boolean isGlobal) {
        this.id = id;
        this.name = name;
        this.isGlobal = isGlobal;
    }

    /**
     * 新建时的构造函数 (默认非全局)
     */
    public WorldBookBean(String name) {
        this.name = name;
        this.isGlobal = false;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public boolean isGlobal() { return isGlobal; }
    public void setGlobal(boolean global) { isGlobal = global; }
}