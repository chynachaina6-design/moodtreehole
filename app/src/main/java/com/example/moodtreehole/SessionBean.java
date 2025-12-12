package com.example.moodtreehole;

/**
 * 会话实体类
 */
public class SessionBean {
    private int id;
    private int characterId; // 关联的角色ID
    private String title;
    private long timestamp;

    // 数据库读取时
    public SessionBean(int id, int characterId, String title, long timestamp) {
        this.id = id;
        this.characterId = characterId;
        this.title = title;
        this.timestamp = timestamp;
    }

    // 新建时
    public SessionBean(int characterId, String title, long timestamp) {
        this.characterId = characterId;
        this.title = title;
        this.timestamp = timestamp;
    }

    public int getId() { return id; }
    public int getCharacterId() { return characterId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public long getTimestamp() { return timestamp; }
}