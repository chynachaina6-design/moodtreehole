package com.example.moodtreehole;

import android.content.Context;
import android.text.TextUtils;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Prompt 构建核心工具类 (最终完整修复版 - 包含所有变量定义)
 */
public class PromptBuilder {

    private static final String TAG = "PromptBuilder";

    // 全局静态变量，用于 ChatActivity 在“查看 Prompt”时调用，确保所见即所得
    public static String lastConstructedPrompt = "";

    /**
     * 核心构建方法
     *
     * @param context         上下文
     * @param character       当前对话的角色
     * @param historyMessages 数据库中的历史消息记录 (完整列表)
     * @param userNewInput    用户刚刚输入的新消息 (如果为 null，则尝试从历史最后一条提取)
     * @return 符合 OpenAI 接口标准的 Messages JSONArray
     */
    public static JSONArray buildContext(Context context, CharacterBean character, List<MessageBean> historyMessages, String userNewInput) {
        JSONArray jsonMessages = new JSONArray();
        DatabaseHelper dbHelper = new DatabaseHelper(context);
        RegexManager regexManager = RegexManager.getInstance(context);

        try {
            // =================================================================================
            // Phase 0: 数据准备与预处理 (Data Prep & Splitting)
            // =================================================================================

            // 0.1 提取有效历史 (Visible History)，过滤掉幽灵消息
            List<MessageBean> visibleHistory = new ArrayList<>();
            if (historyMessages != null) {
                for (MessageBean msg : historyMessages) {
                    if (msg != null && !msg.isHidden()) {
                        visibleHistory.add(msg);
                    }
                }
            }
            int totalSize = visibleHistory.size();

            // 0.2 核心逻辑：确定切分点 (Split Point)
            MessageBean latestUserMsg = null; // 用于 Phase 4 (最新输入)
            int splitIndex = totalSize;       // 历史循环的截止下标 (默认全为历史)

            if (totalSize > 0) {
                MessageBean lastMsg = visibleHistory.get(totalSize - 1);
                boolean isUser = (lastMsg.getRole() == MessageBean.ROLE_USER);

                // 判断逻辑：
                // 1. 如果 userNewInput 为 null (查看模式)，且最后一条是 User -> 把最后一条当做 Latest Input
                // 2. 如果 userNewInput 不为 null (发送模式)，且跟最后一条内容一样 -> 说明已入库，把最后一条当做 Latest Input
                boolean isContentMatch = false;
                if (userNewInput != null && isUser) {
                    String dbContent = lastMsg.getContent() == null ? "" : lastMsg.getContent().trim();
                    String inputContent = userNewInput.trim();
                    if (dbContent.equals(inputContent)) {
                        isContentMatch = true;
                    }
                }

                if (isUser && (isContentMatch || userNewInput == null)) {
                    latestUserMsg = lastMsg;
                    splitIndex = totalSize - 1; // 历史循环只到倒数第二条
                }
            }

            // 【关键变量定义】用于计算深度 (Depth)
            // 历史记录的倒序深度：最后一条历史是 Depth 1，倒数第二条是 Depth 2 ...
            // 最新输入 (Latest Input) 是 Depth 0
            int virtualHistorySize = splitIndex;

            // 0.3 准备扫描文本 (用于触发词匹配)
            StringBuilder scanTextBuilder = new StringBuilder();
            // 只扫描最近 20 条历史 + 最新输入，节省性能
            int scanStart = Math.max(0, splitIndex - 20);
            for (int i = scanStart; i < splitIndex; i++) {
                scanTextBuilder.append(visibleHistory.get(i).getContent()).append(" ");
            }
            // 加上最新输入内容
            if (latestUserMsg != null) {
                scanTextBuilder.append(latestUserMsg.getContent());
            } else if (userNewInput != null) {
                scanTextBuilder.append(userNewInput);
            }
            String scanText = scanTextBuilder.toString();

            // 0.4 激活世界书条目 (Global + Bound)
            List<WorldEntryBean> activeEntries = new ArrayList<>();
            Set<Integer> addedEntryIds = new HashSet<>();

            // A. 全局世界书
            List<WorldBookBean> globalBooks = dbHelper.getGlobalWorldBooks();
            for (WorldBookBean book : globalBooks) {
                List<WorldEntryBean> entries = dbHelper.getEntriesByBook(book.getId());
                filterAndAddEntries(entries, scanText, activeEntries, addedEntryIds);
            }

            // B. 角色绑定世界书
            if (character != null && character.getBoundWorldBookId() != -1) {
                List<WorldEntryBean> entries = dbHelper.getEntriesByBook(character.getBoundWorldBookId());
                filterAndAddEntries(entries, scanText, activeEntries, addedEntryIds);
            }

            // C. 排序 (按 orderIndex)
            Collections.sort(activeEntries, new Comparator<WorldEntryBean>() {
                @Override
                public int compare(WorldEntryBean o1, WorldEntryBean o2) {
                    return Integer.compare(o1.getOrderIndex(), o2.getOrderIndex());
                }
            });

            // =================================================================================
            // Phase 1: System Layer (Top & Mid)
            // =================================================================================
            StringBuilder systemPrompt = new StringBuilder();

            // 1.1 [Pos 0] Top: Head
            appendEntriesByPos(systemPrompt, activeEntries, WorldEntryBean.POS_BEFORE_CHAR_DEF);

            // 1.2 Character Definition (角色定义)
            if (character != null && !TextUtils.isEmpty(character.getDescription())) {
                systemPrompt.append(character.getDescription()).append("\n\n");
            }

            // 1.3 [Pos 1] Top: Trait
            appendEntriesByPos(systemPrompt, activeEntries, WorldEntryBean.POS_AFTER_CHAR_DEF);

            // 1.4 User Persona (用户人设)
            UserPersonaBean userPersona = dbHelper.getSelectedUserPersona();
            if (userPersona != null) {
                String userName = TextUtils.isEmpty(userPersona.getName()) ? "User" : userPersona.getName();
                systemPrompt.append("User Identity: ").append(userName).append("\n");
                if (!TextUtils.isEmpty(userPersona.getDescription())) {
                    systemPrompt.append(userPersona.getDescription()).append("\n");
                }
                systemPrompt.append("\n");
            }

            // 1.5 [Pos 2] Mid: Info
            appendEntriesByPos(systemPrompt, activeEntries, WorldEntryBean.POS_BEFORE_EXAMPLE);

            // 1.6 [Pos 3] Mid: Rule
            appendEntriesByPos(systemPrompt, activeEntries, WorldEntryBean.POS_AFTER_EXAMPLE);

            // ---> 添加 System Message 到 JSON
            if (systemPrompt.length() > 0) {
                JSONObject sysMsg = new JSONObject();
                sysMsg.put("role", "system");
                sysMsg.put("content", systemPrompt.toString().trim());
                jsonMessages.put(sysMsg);
            }

            // =================================================================================
            // Phase 2: History Layer (Pre-D0)
            // =================================================================================

            int charId = (character != null) ? character.getId() : -1;

            // 遍历被判定为“历史”的部分 (0 到 splitIndex - 1)
            for (int i = 0; i < splitIndex; i++) {
                MessageBean msg = visibleHistory.get(i);

                // 计算当前深度 (Depth)
                int currentDepth = virtualHistorySize - i;

                // --- 2.1 检查并插入 @Depth (Pos 4) ---
                for (WorldEntryBean entry : activeEntries) {
                    if (entry.getPosition() == WorldEntryBean.POS_AT_DEPTH && entry.getDepth() == currentDepth) {
                        JSONObject injectMsg = new JSONObject();
                        injectMsg.put("role", "system");
                        injectMsg.put("content", "[World Info]\n" + entry.getContent());
                        jsonMessages.put(injectMsg);
                    }
                }

                // --- 2.2 添加历史消息 (含正则清洗) ---
                String rawContent = msg.getContent();
                // 调用 RegexManager 清洗
                String cleanContent = regexManager.processText(
                        rawContent,
                        RegexManager.SCENE_PROMPT,
                        msg.getRole(),
                        charId,
                        currentDepth
                );

                if (TextUtils.isEmpty(cleanContent) && !TextUtils.isEmpty(rawContent)) {
                    cleanContent = rawContent; // 兜底
                }

                if (!TextUtils.isEmpty(cleanContent)) {
                    JSONObject histMsg = new JSONObject();
                    histMsg.put("role", getRoleString(msg.getRole()));
                    histMsg.put("content", cleanContent);
                    jsonMessages.put(histMsg);
                }
            }

            // =================================================================================
            // Phase 3: Depth 0 (D0) Injection
            // =================================================================================

            for (WorldEntryBean entry : activeEntries) {
                if (entry.getPosition() == WorldEntryBean.POS_AT_DEPTH && entry.getDepth() == 0) {
                    JSONObject injectMsg = new JSONObject();
                    injectMsg.put("role", "system");
                    injectMsg.put("content", "[World Info]\n" + entry.getContent());
                    jsonMessages.put(injectMsg);
                }
            }

            // =================================================================================
            // Phase 4: New User Input (Latest, Post-D0)
            // =================================================================================

            String rawInputContent = "";

            // A. 优先使用从 DB 中识别出的 latestUserMsg (确保数据一致性)
            if (latestUserMsg != null) {
                rawInputContent = latestUserMsg.getContent();
            }
            // B. 如果 DB 里没找到，使用传入的参数
            else if (userNewInput != null && !userNewInput.isEmpty()) {
                rawInputContent = userNewInput;
            }

            if (!TextUtils.isEmpty(rawInputContent)) {
                // 正则清洗用户输入 (Depth 0)
                String cleanInput = regexManager.processText(
                        rawInputContent,
                        RegexManager.SCENE_PROMPT,
                        MessageBean.ROLE_USER,
                        charId,
                        0
                );

                if (TextUtils.isEmpty(cleanInput) && !TextUtils.isEmpty(rawInputContent)) {
                    cleanInput = rawInputContent;
                }

                if (!TextUtils.isEmpty(cleanInput)) {
                    JSONObject inputMsg = new JSONObject();
                    inputMsg.put("role", "user");
                    inputMsg.put("content", cleanInput);
                    jsonMessages.put(inputMsg);
                }
            }

            // =================================================================================
            // Phase 5: Suffix / Anchor Layer (Pos 5)
            // =================================================================================
            StringBuilder suffixPrompt = new StringBuilder();
            appendEntriesByPos(suffixPrompt, activeEntries, WorldEntryBean.POS_SUFFIX);

            if (suffixPrompt.length() > 0) {
                JSONObject suffixMsg = new JSONObject();
                suffixMsg.put("role", "system");
                suffixMsg.put("content", suffixPrompt.toString().trim());
                jsonMessages.put(suffixMsg);
            }

            // 赋值给静态变量，用于 ChatActivity 查看真实数据
            lastConstructedPrompt = jsonMessages.toString(2);

        } catch (Exception e) {
            e.printStackTrace();
            Log.e(TAG, "Build Error: " + e.getMessage());
            lastConstructedPrompt = "Error: " + e.getMessage();
        }

        return jsonMessages;
    }

    // ================= 辅助方法 =================

    private static String getRoleString(int role) {
        if (role == MessageBean.ROLE_USER) return "user";
        if (role == MessageBean.ROLE_SYSTEM) return "system";
        return "assistant";
    }

    private static void filterAndAddEntries(List<WorldEntryBean> sourceList, String scanText, List<WorldEntryBean> targetList, Set<Integer> addedIds) {
        if (sourceList == null) return;
        String lowerScanText = scanText.toLowerCase();

        for (WorldEntryBean entry : sourceList) {
            if (!entry.isEnabled()) continue;
            if (addedIds.contains(entry.getId())) continue;

            boolean isMatch = false;
            String keys = entry.getKeys();

            if (TextUtils.isEmpty(keys)) {
                isMatch = true; // 无关键词 = 常驻生效
            } else {
                String[] keyArray = keys.split("[,，]");
                for (String k : keyArray) {
                    String trimKey = k.trim();
                    if (!trimKey.isEmpty() && lowerScanText.contains(trimKey.toLowerCase())) {
                        isMatch = true;
                        break;
                    }
                }
            }

            if (isMatch) {
                targetList.add(entry);
                addedIds.add(entry.getId());
            }
        }
    }

    private static void appendEntriesByPos(StringBuilder sb, List<WorldEntryBean> entries, int targetPos) {
        boolean added = false;
        for (WorldEntryBean entry : entries) {
            if (entry.getPosition() == targetPos) {
                if (!TextUtils.isEmpty(entry.getContent())) {
                    sb.append(entry.getContent()).append("\n");
                    added = true;
                }
            }
        }
        if (added) sb.append("\n");
    }
}