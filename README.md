
MoodTreeHole Pro (情绪树洞 Pro)

中文 | English

<a name="中文介绍"></a>

嘻嘻，其实是本人的大作业，参考酒馆写的

📱 情绪树洞 Pro (MoodTreeHole)

情绪树洞 Pro 是一款专为 深度角色扮演 (Roleplay) 和 沉浸式对话 打造的原生 Android AI 客户端。

本项目采用纯 Java 开发，旨在提供极致的 Prompt 控制力和模型兼容性。它不仅支持标准的 OpenAI 格式接口，还针对 Google Gemini 和 DeepSeek R1 等推理模型进行了深度适配和优化。

核心亮点

🧠 双引擎架构：

OpenAI 兼容模式：完美适配 DeepSeek (V3/R1)、ChatGPT、Claude (通过反代) 以及各类 OneAPI/NewAPI 中转服务。

Gemini 原生模式：内置 Google Gemini API 支持，自动处理 system_instruction 和 safetySettings（强制移除安全拦截，防止拒答）。

推理模型适配：针对 DeepSeek-R1 等推理模型，自动扩展读取超时至 300秒。

🥪 独创“三明治” Prompt 架构：

精准分层：将上下文精细划分为 6 层结构 (System Head, Character Trait, World Info, Rules, History, Suffix Anchor)。

D0/Suffix 注入：支持在用户最新输入前后 (Depth 0) 强制插入指令，确保 AI 遵循格式或剧情走向。

幽灵消息 (Ghost Message)：支持“假消息”插入（即在 UI 显示但在 Prompt 中隐藏，或在 Prompt 中发送但在 UI 隐藏），实现旁白引导或思维链隐藏。

🌍 强大的世界书系统 (World Book)：

支持 全局世界书 与 角色专属世界书 并行。

支持 深度插入 (@Depth)：可将设定插入到历史记录的特定位置（如倒数第 5 条消息前），强化长期记忆。

支持关键词触发与常驻生效。

⚡ 深度正则脚本 (Regex Script)：

全场景控制：区分 用户发送时、AI 回复时、UI 显示时、构建 Prompt 时 四种生效场景。

JS 风格语法：支持 /pattern/flags (如 /thinking/s) 语法。

应用场景：可用于清洗 DeepSeek R1 的 <think> 标签（UI 不显示但保留逻辑）、纠正 AI 口癖、强制转换人称等。

💾 完美的数据互通：

角色卡导入：支持 PNG 图片隐写读取 (兼容 TavernAI/SillyTavern 格式) 及 JSON 导入。

备份还原：支持导出包含正则、世界书、聊天记录的完整数据包。

技术栈

语言: Java (Android原生)

网络: OkHttp3

数据库: SQLite (DatabaseHelper V11)

UI: Material Design, RecyclerView

图像处理: PNG Chunk Steganography (用于角色卡隐写)

快速开始

配置 API:

进入设置页面，点击右上角添加。

选择 API 类型 (OpenAI 兼容 或 Gemini)。

输入 Key 和 URL (DeepSeek 官方无需输入 URL，Gemini 自动处理)。

点击“测试连接”确保通畅，并在列表长按或点击选中该接口。

添加角色:

支持新建空白角色。

支持导入 .png 角色卡或 .json 文件。

设置多条 开局语 (Greetings)，支持左右切换预览。

开始对话:

在主页点击进入聊天室。

长按消息可进行编辑、删除、重生成或切换“幽灵/隐藏”状态。

作者与联系方式

本项目由 GitHub 用户 chynachaina 开发。

如有 Bug 反馈或功能建议，请联系邮箱：chynachaina6@gmail.com

⚠️ 严禁任何形式的商业用途及未经授权的二次分发。

<a name="english-introduction"></a>

📱 MoodTreeHole Pro

MoodTreeHole Pro is a native Android AI client designed specifically for Deep Roleplay and Immersive Chatting.

Developed in pure Java, this project aims to provide ultimate control over Prompts and model compatibility. It supports not only standard OpenAI-format APIs but also features deep optimization for Google Gemini Native API and reasoning models like DeepSeek R1.

Key Features

🧠 Dual-Engine Architecture:

OpenAI Compatible: Fully compatible with DeepSeek (V3/R1), ChatGPT, Claude (via proxy), and various OneAPI/NewAPI services.

Gemini Native: Built-in Google Gemini API support, handling system_instruction and specifically configuring safetySettings to BLOCK_NONE to prevent roleplay refusals.

Reasoning Model Adaptability: Automatically extends read timeouts to 300s for models like DeepSeek-R1.

🥪 Unique "Sandwich" Prompt Architecture:

Layered Context: Context is divided into 6 precise layers (System Head, Character Trait, World Info, Rules, History, Suffix Anchor).

D0/Suffix Injection: Supports injecting instructions immediately before/after the user's latest input (Depth 0) to steer the narrative.

Ghost Messages: Supports messages that exist in the UI but not sent to AI (or vice versa), allowing for narration guidance or hiding chain-of-thought.

🌍 Powerful World Book (Lorebooks):

Supports both Global and Character-Bound world books.

Depth Insertion (@Depth): Inject lore entries at specific depths in the chat history (e.g., 5 messages back) to reinforce long-term memory.

Keyword triggering and constant activation support.

⚡ Advanced Regex Scripts:

Full Scenario Control: Scripts can run on User Input, AI Output, UI Display, or Prompt Construction.

JS-Style Syntax: Supports /pattern/flags (e.g., /thinking/s) syntax.

Use Cases: Perfect for cleaning DeepSeek R1's <think> tags (hide in UI but keep logic), fixing AI verbal tics, or enforcing formatting.

💾 Data Compatibility:

Character Import: Reads PNG steganography (compatible with TavernAI/SillyTavern formats) and JSON.

Backup: Full export capabilities including regex scripts, world books, and chat history.

Tech Stack

Language: Java (Native Android)

Networking: OkHttp3

Database: SQLite (DatabaseHelper V11)

UI: Material Design, RecyclerView

Image Processing: PNG Chunk Steganography (for Character Cards)

Quick Start

Configure API:

Go to Settings and add a new config.

Select API Type (OpenAI Compatible or Gemini).

Enter Key and URL.

Test connection and ensure the config is Selected.

Add Character:

Create from scratch.

Import .png character cards or .json files.

Set multiple Opening Greetings and toggle them in preview mode.

Chat:

Enter the chat room from the main dashboard.

Long-press messages to Edit, Delete, Regenerate, or toggle "Ghost/Hidden" state.

Author & Contact

Developed by GitHub user chynachaina.

For feedback or inquiries, please contact: chynachaina6@gmail.com

⚠️ Commercial use and unauthorized redistribution are strictly prohibited.