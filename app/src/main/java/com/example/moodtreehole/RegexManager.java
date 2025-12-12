package com.example.moodtreehole;

import android.content.Context;
import android.text.TextUtils;
import android.util.Log;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 正则管理器 (核心修复版)
 * <p>
 * 职责：
 * 1. 统一管理和执行正则脚本。
 * 2. [核心修复] Fail-Safe 机制：当脚本列表为空或执行出错时，强制返回原始内容，防止历史记录被意外清空。
 * 3. 支持场景 (Display/Prompt)、角色 (User/AI)、深度 (Depth) 的多维过滤。
 * 4. 兼容 JS 风格的正则语法 (/pattern/flags)。
 */
public class RegexManager {

    private static final String TAG = "RegexManager";

    // --- 场景定义 ---
    // SCENE_DISPLAY: 用于 ChatAdapter，清洗显示在气泡里的内容 (例如：隐藏 <think> 标签)
    public static final int SCENE_DISPLAY = 1;
    // SCENE_PROMPT: 用于 PromptBuilder，清洗发送给 API 的上下文 (例如：删除思维链)
    public static final int SCENE_PROMPT = 2;

    private static volatile RegexManager instance;
    private DatabaseHelper dbHelper;

    private RegexManager(Context context) {
        // 使用 ApplicationContext 防止内存泄漏
        dbHelper = new DatabaseHelper(context.getApplicationContext());
    }

    public static RegexManager getInstance(Context context) {
        if (instance == null) {
            synchronized (RegexManager.class) {
                if (instance == null) {
                    instance = new RegexManager(context);
                }
            }
        }
        return instance;
    }

    /**
     * 核心处理方法 (PromptBuilder 和 ChatAdapter 调用的入口)
     *
     * @param rawContent 原始文本
     * @param scene      当前场景 (SCENE_DISPLAY / SCENE_PROMPT)
     * @param msgRole    消息角色 (MessageBean.ROLE_USER / ROLE_AI)
     * @param charId     当前对话的角色ID (-1 表示不加载角色专属脚本)
     * @param depth      消息深度 (0=最新一条，1=上一条...)
     * @return 处理后的文本。如果发生错误，保证返回 rawContent。
     */
    public String processText(String rawContent, int scene, int msgRole, int charId, int depth) {
        // 1. 基础判空：如果原内容为空，直接返回空
        if (TextUtils.isEmpty(rawContent)) {
            return "";
        }

        // 2. Fail-Safe 保护：默认结果为原始内容
        String result = rawContent;

        try {
            // 获取脚本 (包含 全局脚本 + 当前角色专属脚本)
            // 逻辑：SELECT * FROM regex WHERE char_id = -1 OR char_id = {charId}
            List<RegexScriptBean> scripts = dbHelper.getRegexScripts(charId);

            // 如果没有脚本，直接返回原内容 (修复历史丢失的关键点)
            if (scripts == null || scripts.isEmpty()) {
                return result;
            }

            // 3. 排序 (按 orderIndex 从小到大执行，权重小的先执行)
            Collections.sort(scripts, new Comparator<RegexScriptBean>() {
                @Override
                public int compare(RegexScriptBean o1, RegexScriptBean o2) {
                    int orderCompare = Integer.compare(o1.getOrderIndex(), o2.getOrderIndex());
                    if (orderCompare != 0) return orderCompare;
                    // 如果权重相同，ID 小的先执行 (创建得早的)
                    return Integer.compare(o1.getId(), o2.getId());
                }
            });

            // 4. 遍历执行
            for (RegexScriptBean script : scripts) {
                if (!script.isEnabled()) continue;

                // --- 过滤器逻辑 (Filter Logic) ---

                // A. 角色过滤 (User/AI)
                boolean isUserMsg = (msgRole == MessageBean.ROLE_USER);
                boolean isAiMsg = !isUserMsg; // 系统消息通常视为 AI 输出类

                if (isUserMsg && !script.isRunOnUser()) continue;
                if (isAiMsg && !script.isRunOnAI()) continue;

                // B. 场景过滤 (Display/Prompt)
                if (scene == SCENE_DISPLAY && !script.isRunOnDisplay()) continue;
                if (scene == SCENE_PROMPT && !script.isRunOnPrompt()) continue;

                // C. 深度过滤 (Depth)
                // minDepth <= depth <= maxDepth (maxDepth 为 -1 时表示无限深)
                if (depth < script.getMinDepth()) continue;
                if (script.getMaxDepth() != -1 && depth > script.getMaxDepth()) continue;

                // --- 执行正则替换 ---
                try {
                    // 使用智能编译器解析正则
                    Pattern p = parseAndCompile(script.getPattern());
                    Matcher m = p.matcher(result);

                    String replacement = script.getReplacement() == null ? "" : script.getReplacement();

                    // 执行替换
                    result = m.replaceAll(replacement);

                } catch (Exception e) {
                    Log.e(TAG, "Regex Script Error [" + script.getName() + "]: " + e.getMessage());
                    // 遇到单个脚本错误，跳过该脚本，保留当前结果，继续下一个脚本
                }
            }

        } catch (Exception e) {
            Log.e(TAG, "RegexManager Fatal Error: " + e.getMessage());
            e.printStackTrace();
            // 遇到严重错误，回退到原始内容，确保不丢失历史
            return rawContent;
        }

        return result;
    }

    /**
     * 通用正则语法解析器
     * 将用户输入的 /pattern/flags 字符串转换为 Java Pattern 对象。
     * 默认开启 DOTALL 模式。
     */
    private Pattern parseAndCompile(String rawPattern) {
        if (rawPattern == null) return Pattern.compile("");

        String patternStr = rawPattern.trim();
        int flags = 0;
        boolean isUniversalFormat = false;

        // 检测 /.../flags 格式
        if (patternStr.startsWith("/") && patternStr.length() > 2) {
            int lastSlashIndex = patternStr.lastIndexOf('/');
            if (lastSlashIndex > 0) {
                isUniversalFormat = true;
                String body = patternStr.substring(1, lastSlashIndex);
                String flagsStr = patternStr.substring(lastSlashIndex + 1);

                if (flagsStr.contains("i")) flags |= Pattern.CASE_INSENSITIVE;
                if (flagsStr.contains("s")) flags |= Pattern.DOTALL;
                if (flagsStr.contains("m")) flags |= Pattern.MULTILINE;
                if (flagsStr.contains("x")) flags |= Pattern.COMMENTS;
                if (flagsStr.contains("u")) flags |= Pattern.UNICODE_CASE;
                if (flagsStr.contains("d")) flags |= Pattern.UNIX_LINES;

                patternStr = body;
            }
        }

        // 默认行为：如果不是通用格式，强制开启 DOTALL 以适应 AI 换行匹配
        if (!isUniversalFormat) {
            flags |= Pattern.DOTALL;
        }

        return Pattern.compile(patternStr, flags);
    }
}