package com.example.moodtreehole;

public class UserPersonaBean {
    private int id;
    private String name;
    private String avatarPath;
    private String description;
    private boolean isSelected; // 是否当前生效

    // 数据库读取构造
    public UserPersonaBean(int id, String name, String avatarPath, String description, boolean isSelected) {
        this.id = id;
        this.name = name;
        this.avatarPath = avatarPath;
        this.description = description;
        this.isSelected = isSelected;
    }

    // 新建构造
    public UserPersonaBean(String name, String avatarPath, String description) {
        this.name = name;
        this.avatarPath = avatarPath;
        this.description = description;
        this.isSelected = false;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getAvatarPath() { return avatarPath; }
    public void setAvatarPath(String avatarPath) { this.avatarPath = avatarPath; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public boolean isSelected() { return isSelected; }
    public void setSelected(boolean selected) { isSelected = selected; }
}