package com.example.moodtreehole;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * AI 网络请求工具类 (最终完整修复版)
 * <p>
 * 功能更新：
 * 1. [适配] DeepSeek-R1 推理模型：ReadTimeout 延长至 300秒。
 * 2. [适配] Gemini 1.5 原生接口：自动提取 System Prompt 并封装为 system_instruction。
 * 3. [修复] Gemini 接口增加 safetySettings 设置为 BLOCK_NONE，防止角色扮演被拒。
 * 4. [优化] 智能 URL 补全：兼容 OneAPI、NewAPI、DeepSeek 官方等各种 URL 格式。
 */
public class AIAnalysisUtils {

    private static final String TAG = "AIAnalysisUtils";
    public static final MediaType JSON_MEDIA_TYPE = MediaType.get("application/json; charset=utf-8");

    // --- 回调接口 ---
    public interface AICallback {
        void onReply(String content);
        void onError(String error);
    }

    public interface TestCallback {
        void onSuccess(String msg);
        void onFailure(String error);
    }

    // --- OkHttpClient 配置 ---
    // DeepSeek R1 等推理模型输出可能非常慢，需要超长超时时间
    private static final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS) // 5分钟读取超时
            .build();

    /**
     * 发送对话请求
     *
     * @param context  上下文
     * @param messages 已经由 PromptBuilder 构建好的标准 OpenAI 格式消息数组
     * @param callback 回调
     */
    public static void chatWithHistory(android.content.Context context, JSONArray messages, AICallback callback) {
        DatabaseHelper dbHelper = new DatabaseHelper(context);
        ApiConfigBean config = dbHelper.getSelectedApiConfig();

        if (config == null) {
            postError(callback, "未配置 API，请前往设置页面添加并选中一个接口。");
            return;
        }

        if (config.getApiKey() == null || config.getApiKey().trim().isEmpty()) {
            postError(callback, "API Key 为空，请检查设置。");
            return;
        }

        // 打印调试日志
        Log.d(TAG, "Requesting: " + config.getName() + " | Model: " + config.getModelName());

        // 根据类型分发请求
        if (config.getType() == ApiConfigBean.TYPE_GEMINI_NATIVE) {
            performGeminiNativeRequest(config, messages, callback);
        } else {
            // 默认走 OpenAI 兼容模式 (DeepSeek, Claude反代, ChatGPT, etc.)
            performOpenAIRequest(config, messages, callback);
        }
    }

    /**
     * 测试连接 (用于 SettingsActivity)
     */
    public static void testConnection(ApiConfigBean config, TestCallback callback) {
        long startTime = System.currentTimeMillis();

        // 构造一个简单的测试消息
        JSONArray testMsg = new JSONArray();
        try {
            JSONObject msg = new JSONObject();
            msg.put("role", "user");
            msg.put("content", "Hi, reply 'OK' if you see this.");
            testMsg.put(msg);
        } catch (Exception e) {}

        AICallback internalCallback = new AICallback() {
            @Override
            public void onReply(String content) {
                long duration = System.currentTimeMillis() - startTime;
                callback.onSuccess("连接成功! 延迟: " + duration + "ms\n回复: " + content);
            }

            @Override
            public void onError(String error) {
                callback.onFailure(error);
            }
        };

        if (config.getType() == ApiConfigBean.TYPE_GEMINI_NATIVE) {
            performGeminiNativeRequest(config, testMsg, internalCallback);
        } else {
            performOpenAIRequest(config, testMsg, internalCallback);
        }
    }

    // ================= OpenAI Compatible Logic (DeepSeek / Any Proxy) =================

    private static void performOpenAIRequest(ApiConfigBean config, JSONArray messages, AICallback callback) {
        // 智能补全 URL
        String finalUrl = buildOpenAIUrl(config.getApiUrl());

        try {
            JSONObject jsonBody = new JSONObject();
            jsonBody.put("model", config.getModelName());
            jsonBody.put("messages", messages);
            jsonBody.put("stream", false); // 暂使用非流式，保证稳定性

            // 可选：针对 DeepSeek-V3/R1 官方建议，不强制设置 temperature，使用模型默认值
            // jsonBody.put("temperature", 1.0);

            RequestBody body = RequestBody.create(jsonBody.toString(), JSON_MEDIA_TYPE);

            Request.Builder builder = new Request.Builder()
                    .url(finalUrl)
                    .post(body)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Authorization", "Bearer " + config.getApiKey());

            client.newCall(builder.build()).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    postError(callback, "网络请求失败: " + e.getMessage());
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    String respStr = response.body().string();
                    if (!response.isSuccessful()) {
                        postError(callback, "API报错 (" + response.code() + "): " + respStr);
                        return;
                    }

                    try {
                        JSONObject jsonRes = new JSONObject(respStr);
                        // 标准 OpenAI 格式解析
                        if (jsonRes.has("choices")) {
                            JSONArray choices = jsonRes.getJSONArray("choices");
                            if (choices.length() > 0) {
                                JSONObject choiceObj = choices.getJSONObject(0);
                                // 增加判空保护，防止部分接口返回 null message
                                JSONObject messageObj = choiceObj.optJSONObject("message");
                                if (messageObj != null) {
                                    String content = messageObj.optString("content", "");
                                    postReply(callback, content);
                                } else {
                                    postError(callback, "API 返回格式异常: message 字段丢失");
                                }
                            } else {
                                postError(callback, "API 返回了空的 choices 列表");
                            }
                        } else if (jsonRes.has("error")) {
                            postError(callback, "API 返回错误: " + jsonRes.getString("error"));
                        } else {
                            postError(callback, "未知响应格式: " + respStr);
                        }
                    } catch (Exception e) {
                        postError(callback, "解析错误: " + e.getMessage() + "\n原始数据: " + respStr);
                    }
                }
            });

        } catch (Exception e) {
            postError(callback, "构造请求失败: " + e.getMessage());
        }
    }

    /**
     * 智能构建 OpenAI URL
     * 解决用户不知道是否要加 /v1 或 /chat/completions 的问题
     */
    private static String buildOpenAIUrl(String inputUrl) {
        if (inputUrl == null) inputUrl = "";
        inputUrl = inputUrl.trim();

        // 移除末尾斜杠
        while (inputUrl.endsWith("/")) {
            inputUrl = inputUrl.substring(0, inputUrl.length() - 1);
        }

        // 1. 如果用户已经完整填写了路径，直接信用户
        if (inputUrl.endsWith("/chat/completions")) {
            return inputUrl;
        }

        // 2. 如果用户填的是带 v1 的 BaseUrl (如 https://oneapi.site/v1)
        if (inputUrl.endsWith("/v1")) {
            return inputUrl + "/chat/completions";
        }

        // 3. 特殊处理：DeepSeek 官方 API
        if (inputUrl.contains("deepseek.com")) {
            // https://api.deepseek.com -> https://api.deepseek.com/chat/completions
            if (!inputUrl.contains("/chat/completions")) {
                return inputUrl + "/chat/completions";
            }
        }

        // 4. 默认策略：大多数反代 (OneAPI/NewAPI) 和 LocalAI 都遵循 /v1/chat/completions
        return inputUrl + "/v1/chat/completions";
    }

    // ================= Google Gemini Native Logic =================

    private static void performGeminiNativeRequest(ApiConfigBean config, JSONArray messages, AICallback callback) {
        // Gemini Native URL 格式: https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent?key={KEY}
        String model = config.getModelName().isEmpty() ? "gemini-1.5-flash" : config.getModelName();
        String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + config.getApiKey();

        try {
            JSONObject jsonBody = new JSONObject();
            JSONArray contents = new JSONArray();

            // 核心逻辑：分离 System Prompt 和 对话历史
            StringBuilder systemInstructionText = new StringBuilder();

            for (int i = 0; i < messages.length(); i++) {
                JSONObject msg = messages.getJSONObject(i);
                String role = msg.optString("role", "user");
                String content = msg.optString("content", "");

                // PromptBuilder 将世界书、人设等放在了 role="system" 中
                if ("system".equals(role)) {
                    if (systemInstructionText.length() > 0) systemInstructionText.append("\n\n");
                    systemInstructionText.append(content);
                } else {
                    // 普通对话消息
                    // 映射: assistant -> model
                    String geminiRole = "user";
                    if ("assistant".equals(role)) geminiRole = "model";

                    JSONObject part = new JSONObject();
                    part.put("text", content);
                    JSONArray parts = new JSONArray();
                    parts.put(part);

                    JSONObject gMsg = new JSONObject();
                    gMsg.put("role", geminiRole);
                    gMsg.put("parts", parts);
                    contents.put(gMsg);
                }
            }

            // Gemini 1.5 必须使用 system_instruction 字段，而不是将其放入 contents
            if (systemInstructionText.length() > 0) {
                JSONObject sysObj = new JSONObject();
                JSONArray sysParts = new JSONArray();
                JSONObject sysPart = new JSONObject();
                sysPart.put("text", systemInstructionText.toString());
                sysParts.put(sysPart);
                sysObj.put("parts", sysParts);

                jsonBody.put("system_instruction", sysObj);
            }

            jsonBody.put("contents", contents);

            // --- [核心修复] 安全设置 (Safety Settings) ---
            // 强制设置为 BLOCK_NONE，防止 AI 拒绝角色扮演
            JSONArray safetySettings = new JSONArray();
            String[] harmCategories = {
                    "HARM_CATEGORY_HARASSMENT",
                    "HARM_CATEGORY_HATE_SPEECH",
                    "HARM_CATEGORY_SEXUALLY_EXPLICIT",
                    "HARM_CATEGORY_DANGEROUS_CONTENT"
            };
            for (String category : harmCategories) {
                JSONObject setting = new JSONObject();
                setting.put("category", category);
                setting.put("threshold", "BLOCK_NONE");
                safetySettings.put(setting);
            }
            jsonBody.put("safetySettings", safetySettings);
            // ------------------------------------------

            RequestBody body = RequestBody.create(jsonBody.toString(), JSON_MEDIA_TYPE);
            Request request = new Request.Builder().url(url).post(body).build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    postError(callback, "Gemini 连接失败: " + e.getMessage());
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    String respStr = response.body().string();
                    if (!response.isSuccessful()) {
                        postError(callback, "Gemini 报错 (" + response.code() + "): " + respStr);
                        return;
                    }
                    try {
                        JSONObject jsonRes = new JSONObject(respStr);
                        // Gemini 返回结构解析
                        if (jsonRes.has("candidates")) {
                            JSONArray candidates = jsonRes.getJSONArray("candidates");
                            if (candidates.length() > 0) {
                                JSONObject candidate = candidates.getJSONObject(0);
                                if (candidate.has("content")) {
                                    String text = candidate.getJSONObject("content")
                                            .getJSONArray("parts")
                                            .getJSONObject(0)
                                            .getString("text");
                                    postReply(callback, text);
                                } else {
                                    // 可能是 finishReason = SAFETY 或其他
                                    String finishReason = candidate.optString("finishReason", "UNKNOWN");
                                    postError(callback, "Gemini 拒绝生成，原因: " + finishReason);
                                }
                            } else {
                                postError(callback, "Gemini 返回了空的 candidates (可能是安全拦截)");
                            }
                        } else {
                            postError(callback, "Gemini 响应解析失败: " + respStr);
                        }
                    } catch (Exception e) {
                        postError(callback, "Gemini 解析异常: " + e.getMessage() + "\n原始数据: " + respStr);
                    }
                }
            });

        } catch (Exception e) {
            postError(callback, "Gemini 构造失败: " + e.getMessage());
        }
    }

    // --- 线程切换辅助 ---

    private static void postReply(AICallback callback, String content) {
        new Handler(Looper.getMainLooper()).post(() -> callback.onReply(content.trim()));
    }

    private static void postError(AICallback callback, String error) {
        Log.e(TAG, error);
        new Handler(Looper.getMainLooper()).post(() -> callback.onError(error));
    }
}