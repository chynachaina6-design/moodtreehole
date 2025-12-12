package com.example.moodtreehole;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;


/**
 * 聊天主页面 (ChatActivity) - 最终完整修复版
 * <p>
 * 核心逻辑确认：
 * 1. [重新生成]: 删除最新 User 消息之后的所有内容，并回滚该 User 消息为“最新输入”，
 *    从而触发 PromptBuilder 将其放入 D0 之后。
 * 2. [发送消息]: 先入库，再调用 triggerAIReply，确保 PromptBuilder 能匹配到数据库末尾。
 * 3. [功能完整]: 侧边栏、正则、世界书、批量导入、开局语预览、角色编辑全保留。
 */
public class ChatActivity extends AppCompatActivity {

    // --- 请求码常量 ---
    private static final int REQ_PICK_CHAR_AVATAR = 201;    // 选择角色头像
    private static final int REQ_EXPORT_CHAR_JSON = 202;    // 导出 JSON
    private static final int REQ_IMPORT_CHAR_JSON = 203;    // 导入 JSON
    private static final int REQ_EXPORT_CHAR_PNG = 204;     // 导出 PNG
    private static final int REQ_IMPORT_CHAR_PNG = 205;     // 导入 PNG
    private static final int REQ_BATCH_IMPORT = 206;        // 批量导入

    // --- UI 组件引用 ---
    private DrawerLayout drawerLayout;
    private RecyclerView recyclerChat, recyclerCharList;
    private EditText etInput, etSearchChar;
    private FloatingActionButton btnSend;

    // 顶部工具栏按钮
    private ImageButton btnTopList;   // 打开侧边栏
    private ImageButton btnTopWorld;  // 世界书/会话菜单 (含角色详情)
    private ImageButton btnTopUser;   // 用户人设跳转
    private ImageButton btnTopRegex;  // 正则脚本跳转

    // 底部开局语预览区域
    private LinearLayout layoutGreetings;
    private ImageButton btnGreetPrev, btnGreetNext;
    private TextView tvGreetIndex;

    // 空状态视图 (无角色时显示)
    private LinearLayout layoutEmptyState;

    // --- 数据适配器与帮助类 ---
    private DatabaseHelper dbHelper;
    private ChatAdapter chatAdapter;
    private CharacterAdapter characterAdapter;

    // --- 运行时状态变量 ---
    private CharacterBean currentCharacter = null;
    private int currentSessionId = -1;
    private boolean isSending = false; // 是否正在等待 AI 回复
    private ObjectAnimator rotateAnimator; // 发送按钮旋转动画
    private int currentGreetingIndex = 0; // 当前预览的开局语索引

    // 预览模式标记 (未正式开始对话前，显示开局语预览)
    private boolean isPreviewMode = false;
    private MessageBean currentPreviewMsg = null;

    // --- 临时变量 (用于 Intent 结果回调) ---
    private String tempExportContent = "";         // JSON 导出暂存内容
    private CharacterBean tempExportCharBean = null; // PNG 导出暂存对象
    private String tempAvatarUri = "";             // 编辑头像时的暂存 URI
    private ImageView tempAvatarPreview;           // 编辑弹窗中的头像预览 View

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);

        dbHelper = new DatabaseHelper(this);

        initViews();
        initEvents();

        // 初始加载：加载角色列表，更新界面状态
        loadCharacterList(null);
        updateEmptyState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 每次界面可见时，刷新当前角色状态 (防止在设置页修改了头像或名字后不更新)
        if (currentCharacter != null) {
            reloadCurrentCharacter();
        }
        // 强制刷新适配器，确保正则脚本和头像更新
        refreshAllForRegex();
    }

    /**
     * 强力刷新：同步 Adapter 的所有状态 (头像、名字、ID)
     */
    private void refreshAllForRegex() {
        if (chatAdapter != null) {
            if (currentCharacter != null) {
                chatAdapter.setCharacterId(currentCharacter.getId());
                chatAdapter.setCharacterName(currentCharacter.getName()); // 核心：同步名字
            }
            // 重新获取头像路径
            UserPersonaBean user = dbHelper.getSelectedUserPersona();
            String userAv = (user != null) ? user.getAvatarPath() : "";
            String charAv = (currentCharacter != null) ? currentCharacter.getAvatarPath() : "";
            chatAdapter.setAvatars(userAv, charAv);
            chatAdapter.notifyDataSetChanged();
        }
    }

    /**
     * 重新从数据库加载当前角色对象
     */
    private void reloadCurrentCharacter() {
        if (currentCharacter == null) return;
        try {
            // 通过 ID 查找最新数据
            List<CharacterBean> list = dbHelper.searchCharacters("");
            boolean found = false;
            for (CharacterBean bean : list) {
                if (bean.getId() == currentCharacter.getId()) {
                    this.currentCharacter = bean;
                    found = true;
                    if (chatAdapter != null) {
                        chatAdapter.setCharacterId(bean.getId());
                        chatAdapter.setCharacterName(bean.getName());
                    }
                    // 如果处于预览模式，刷新开局语内容
                    if (isPreviewMode) showGreetingPreview();
                    break;
                }
            }
            if (!found) {
                currentCharacter = null;
                updateEmptyState();
            }
        } catch (Exception e) {
            e.printStackTrace();
            currentCharacter = null;
            updateEmptyState();
        }
    }

    private void initViews() {
        drawerLayout = findViewById(R.id.drawer_layout);
        recyclerChat = findViewById(R.id.recycler_chat);
        recyclerCharList = findViewById(R.id.recycler_character_list);

        etInput = findViewById(R.id.et_input);
        etSearchChar = findViewById(R.id.et_search_char);
        btnSend = findViewById(R.id.btn_send);

        btnTopList = findViewById(R.id.btn_top_list);
        btnTopWorld = findViewById(R.id.btn_top_world);
        btnTopUser = findViewById(R.id.btn_top_user);
        btnTopRegex = findViewById(R.id.btn_top_regex);

        layoutGreetings = findViewById(R.id.layout_greetings);
        btnGreetPrev = findViewById(R.id.btn_greet_prev);
        btnGreetNext = findViewById(R.id.btn_greet_next);
        tvGreetIndex = findViewById(R.id.tv_greet_index);

        layoutEmptyState = findViewById(R.id.layout_empty_state);

        // 设置输入框属性
        etInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        etInput.setMaxLines(6);
        etInput.setMinLines(1);

        // 初始化聊天列表
        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true); // 从底部开始显示
        recyclerChat.setLayoutManager(layoutManager);

        // 初始化 ChatAdapter
        UserPersonaBean userPersona = dbHelper.getSelectedUserPersona();
        String userAvatarPath = (userPersona != null) ? userPersona.getAvatarPath() : "";

        // 这里的 Listener 是连接 Adapter 和 Activity 的桥梁
        chatAdapter = new ChatAdapter(this, userAvatarPath, "", new ChatAdapter.OnMessageActionListener() {
            @Override
            public void onDelete(MessageBean msg, int position) {
                if (isPreviewMode) return;
                dbHelper.deleteMessage(msg.getId());
                chatAdapter.removeMessage(position);
                // 如果删光了，回到预览模式
                if (chatAdapter.getItemCount() == 0) {
                    checkAndEnterPreviewMode();
                }
            }

            @Override
            public void onEdit(MessageBean msg, int position, String originalContent) {
                if (isPreviewMode) return;
                showEditMessageDialog(msg, position);
            }

            @Override
            public void onRegenerate(MessageBean msg, int position) {
                if (isPreviewMode) return;
                regenerateResponse(msg, position);
            }

            @Override
            public void onHide(MessageBean msg, int position, boolean newHiddenState) {
                if (isPreviewMode) return;
                dbHelper.updateMessageHiddenState(msg.getId(), newHiddenState);
                chatAdapter.updateMessageHiddenState(position, newHiddenState);
            }

            @Override
            public void onAvatarClick(String avatarUri) {
                // 点击头像全屏预览
                showImagePreview(avatarUri);
            }
        });
        recyclerChat.setAdapter(chatAdapter);

        // 初始化侧边栏角色列表
        recyclerCharList.setLayoutManager(new LinearLayoutManager(this));
        characterAdapter = new CharacterAdapter(this, new ArrayList<>(), this::switchCharacter);
        recyclerCharList.setAdapter(characterAdapter);
    }

    private void initEvents() {
        // 打开侧边栏
        btnTopList.setOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.END));

        // 长按列表按钮：快速开启新会话
        btnTopList.setOnLongClickListener(v -> {
            if (currentCharacter != null) {
                new AlertDialog.Builder(this)
                        .setTitle("新对话")
                        .setMessage("确定开启新会话？")
                        .setPositiveButton("确定", (d, w) -> createNewSession(currentCharacter.getId()))
                        .setNegativeButton("取消", null)
                        .show();
            } else {
                Toast.makeText(this, "请先选择角色", Toast.LENGTH_SHORT).show();
            }
            return true;
        });

        // 更多功能菜单
        btnTopWorld.setOnClickListener(v -> showWorldBookMenu());
        // 跳转用户人设
        btnTopUser.setOnClickListener(v -> startActivity(new Intent(this, UserPersonaActivity.class)));
        // 跳转正则脚本
        btnTopRegex.setOnClickListener(v -> {
            Intent intent = new Intent(this, RegexScriptActivity.class);
            if (currentCharacter != null) intent.putExtra(RegexScriptActivity.EXTRA_CHAR_ID, currentCharacter.getId());
            startActivity(intent);
        });
        // 长按正则按钮：查看当前 Prompt (调试用)
        btnTopRegex.setOnLongClickListener(v -> {
            showPromptDebugDialog();
            return true;
        });

        // 侧边栏底部的“添加角色”按钮
        View btnAddSidebar = findViewById(R.id.btn_add_char_sidebar);
        if (btnAddSidebar != null) {
            btnAddSidebar.setOnClickListener(v -> showAddCharacterMenu());
        }

        // 发送按钮
        btnSend.setOnClickListener(v -> {
            if (isSending) return;
            sendMessage();
        });

        // 角色搜索框
        etSearchChar.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                loadCharacterList(s.toString());
            }
        });

        // 开局语切换按钮
        btnGreetPrev.setOnClickListener(v -> switchGreeting(-1));
        btnGreetNext.setOnClickListener(v -> switchGreeting(1));

        // 输入框聚焦时滚动到底部
        etInput.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && chatAdapter.getItemCount() > 0) {
                recyclerChat.postDelayed(() -> recyclerChat.smoothScrollToPosition(chatAdapter.getItemCount() - 1), 200);
            }
        });
    }

    // ================= 核心修复：编辑消息弹窗逻辑 =================

    private void showEditMessageDialog(MessageBean msg, int position) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("编辑消息");

        // 创建容器
        View view = getLayoutInflater().inflate(R.layout.dialog_edit_message, null);
        EditText input = view.findViewById(R.id.et_edit_content); // 绑定 XML 中的 ID
        input.setText(msg.getContent());
        input.setSelection(input.getText().length()); // 光标移到末尾
        builder.setView(view);

        builder.setPositiveButton("确定修改", (dialog, which) -> {
            String newContent = input.getText().toString();
            dbHelper.updateMessage(msg.getId(), newContent);
            msg.setContent(newContent);
            chatAdapter.updateMessageContent(position, newContent);
            Toast.makeText(this, "修改已保存", Toast.LENGTH_SHORT).show();
        });

        builder.setNegativeButton("取消", (dialog, which) -> dialog.dismiss());
        AlertDialog dialog = builder.create();
        dialog.show();
    }

    // ================= 导入导出与批量处理逻辑 (核心增强) =================

    private void showAddCharacterMenu() {
        String[] options = {
                "👤 新建空白角色",
                "🖼️ 从 PNG 角色卡导入 (单张)",
                "📂 从 JSON 导入 (单个)",
                "📦 批量导入 (支持多选 PNG/JSON)"
        };
        new AlertDialog.Builder(this)
                .setTitle("添加角色")
                .setItems(options, (d, which) -> {
                    switch (which) {
                        case 0: showEditCharacterDialog(null); break;
                        case 1: performImportCharacter(true); break;
                        case 2: performImportCharacter(false); break;
                        case 3: performBatchImport(); break;
                    }
                })
                .show();
    }

    private void performImportCharacter(boolean isPng) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(isPng ? "image/png" : "application/json");
        startActivityForResult(intent, isPng ? REQ_IMPORT_CHAR_PNG : REQ_IMPORT_CHAR_JSON);
    }

    private void performBatchImport() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true); // 允许选择多个文件
        intent.setType("*/*");
        String[] mimeTypes = {"application/json", "image/png", "text/plain", "image/*"};
        intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
        startActivityForResult(intent, REQ_BATCH_IMPORT);
    }

    private void performExportCharacter(CharacterBean character, boolean isPng) {
        tempExportCharBean = character;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        String safeName = character.getName().replaceAll("[^a-zA-Z0-9\\u4e00-\\u9fa5]", "_");

        if (isPng) {
            intent.setType("image/png");
            intent.putExtra(Intent.EXTRA_TITLE, "Card_" + safeName + ".png");
            startActivityForResult(intent, REQ_EXPORT_CHAR_PNG);
        } else {
            tempExportContent = BackupUtils.exportCharacterWithExtras(character, dbHelper);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "Char_" + safeName + ".json");
            startActivityForResult(intent, REQ_EXPORT_CHAR_JSON);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (resultCode != Activity.RESULT_OK || data == null) return;
        Uri uri = data.getData();

        try {
            if (requestCode == REQ_BATCH_IMPORT) {
                int successCount = 0;
                if (data.getClipData() != null) {
                    int count = data.getClipData().getItemCount();
                    for (int i = 0; i < count; i++) {
                        Uri u = data.getClipData().getItemAt(i).getUri();
                        if (handleSingleImport(u)) successCount++;
                    }
                    Toast.makeText(this, "批量处理结束: 成功 " + successCount + " / " + count, Toast.LENGTH_LONG).show();
                } else if (data.getData() != null) {
                    if (handleSingleImport(data.getData())) {
                        Toast.makeText(this, "导入成功", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "导入失败", Toast.LENGTH_SHORT).show();
                    }
                }
                loadCharacterList(null);
            }
            else if (requestCode == REQ_PICK_CHAR_AVATAR && uri != null) {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                tempAvatarUri = uri.toString();
                if (tempAvatarPreview != null) tempAvatarPreview.setImageURI(uri);
            }
            else if (requestCode == REQ_EXPORT_CHAR_JSON && uri != null) {
                if (BackupUtils.writeTextToUri(this, uri, tempExportContent)) {
                    Toast.makeText(this, "JSON 导出成功", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "导出失败", Toast.LENGTH_SHORT).show();
                }
            }
            else if (requestCode == REQ_IMPORT_CHAR_JSON && uri != null) {
                CharacterBean bean = BackupUtils.importCharacterWithExtras(this, uri, dbHelper, false);
                handleImportSuccess(bean);
            }
            else if (requestCode == REQ_EXPORT_CHAR_PNG && uri != null) {
                if (tempExportCharBean != null) {
                    boolean success = BackupUtils.exportCharacterToPngUri(this, uri, tempExportCharBean, dbHelper);
                    if (success) Toast.makeText(this, "PNG 导出成功", Toast.LENGTH_SHORT).show();
                    else Toast.makeText(this, "导出失败", Toast.LENGTH_SHORT).show();
                }
            }
            else if (requestCode == REQ_IMPORT_CHAR_PNG && uri != null) {
                CharacterBean bean = BackupUtils.importCharacterWithExtras(this, uri, dbHelper, true);
                handleImportSuccess(bean);
            }
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "操作错误: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private boolean handleSingleImport(Uri uri) {
        String type = getContentResolver().getType(uri);
        String path = uri.toString().toLowerCase();
        boolean isPng = (type != null && type.contains("png")) || path.endsWith(".png");
        CharacterBean bean = BackupUtils.importCharacterWithExtras(this, uri, dbHelper, isPng);
        return bean != null;
    }

    private void handleImportSuccess(CharacterBean newChar) {
        if (newChar == null) {
            Toast.makeText(this, "导入失败: 解析错误", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, "导入成功: " + newChar.getName(), Toast.LENGTH_SHORT).show();
        loadCharacterList(null);
        switchCharacter(newChar);
    }

    // ================= 基础逻辑控制 =================

    private void updateEmptyState() {
        if (currentCharacter == null) {
            layoutEmptyState.setVisibility(View.VISIBLE);
            recyclerChat.setVisibility(View.GONE);
            layoutGreetings.setVisibility(View.GONE);
            btnTopRegex.setAlpha(0.5f);
            btnSend.setEnabled(false);
        } else {
            layoutEmptyState.setVisibility(View.GONE);
            recyclerChat.setVisibility(View.VISIBLE);
            btnTopRegex.setAlpha(1.0f);
            btnSend.setEnabled(true);
        }
    }

    private void loadCharacterList(String keyword) {
        List<CharacterBean> chars = dbHelper.searchCharacters(keyword);
        characterAdapter.updateList(chars);
    }

    private void switchCharacter(CharacterBean character) {
        this.currentCharacter = character;
        updateEmptyState();
        UserPersonaBean user = dbHelper.getSelectedUserPersona();

        chatAdapter.setAvatars((user != null) ? user.getAvatarPath() : "", character.getAvatarPath());
        chatAdapter.setCharacterId(character.getId());
        chatAdapter.setCharacterName(character.getName());

        loadLatestSessionForCharacter(character.getId());
        drawerLayout.closeDrawer(GravityCompat.END);
        refreshAllForRegex();
    }

    private void loadLatestSessionForCharacter(int charId) {
        List<SessionBean> sessions = dbHelper.getSessionsByCharacter(charId);
        if (!sessions.isEmpty()) {
            switchSession(sessions.get(0).getId());
        } else {
            createNewSession(charId);
        }
    }

    private void createNewSession(int charId) {
        String title = "对话 " + System.currentTimeMillis();
        int newId = dbHelper.createSession(charId, title);
        switchSession(newId);
    }

    private void switchSession(int sessionId) {
        this.currentSessionId = sessionId;
        List<MessageBean> messages = dbHelper.getMessagesBySession(sessionId);
        if (messages.isEmpty()) {
            checkAndEnterPreviewMode();
        } else {
            isPreviewMode = false;
            layoutGreetings.setVisibility(View.GONE);
            chatAdapter.setMessages(messages);
            if (!messages.isEmpty()) recyclerChat.scrollToPosition(messages.size() - 1);
        }
    }

    // ================= 预览与开局语逻辑 =================

    private void checkAndEnterPreviewMode() {
        if (currentCharacter == null) return;
        List<String> greetings = currentCharacter.getOpeningGreetings();
        boolean hasGreeting = false;
        if (greetings != null) {
            for (String g : greetings) if (g != null && !g.trim().isEmpty()) hasGreeting = true;
        }
        if (!hasGreeting) {
            isPreviewMode = false;
            layoutGreetings.setVisibility(View.GONE);
            chatAdapter.setMessages(new ArrayList<>());
            return;
        }
        isPreviewMode = true;
        layoutGreetings.setVisibility(View.VISIBLE);
        currentGreetingIndex = 0;
        showGreetingPreview();
    }

    private void showGreetingPreview() {
        if (!isPreviewMode || currentCharacter == null) return;
        List<String> greetings = currentCharacter.getOpeningGreetings();
        if (greetings == null || greetings.isEmpty()) {
            layoutGreetings.setVisibility(View.GONE);
            return;
        }

        if (currentGreetingIndex < 0) currentGreetingIndex = greetings.size() - 1;
        if (currentGreetingIndex >= greetings.size()) currentGreetingIndex = 0;

        String text = greetings.get(currentGreetingIndex);
        if (text == null) text = "";

        currentPreviewMsg = new MessageBean(currentSessionId, MessageBean.ROLE_AI, text);
        currentPreviewMsg.setId(-1);

        updateGreetingBarUI(greetings.size());
        chatAdapter.setMessages(Collections.singletonList(currentPreviewMsg));
    }

    private void updateGreetingBarUI(int total) {
        if (total > 1) {
            tvGreetIndex.setText((currentGreetingIndex + 1) + "/" + total);
            btnGreetPrev.setVisibility(View.VISIBLE);
            btnGreetNext.setVisibility(View.VISIBLE);
        } else {
            tvGreetIndex.setText("1/1");
            btnGreetPrev.setVisibility(View.INVISIBLE);
            btnGreetNext.setVisibility(View.INVISIBLE);
        }
    }

    private void switchGreeting(int direction) {
        if (!isPreviewMode) return;
        currentGreetingIndex += direction;
        showGreetingPreview();
        refreshAllForRegex();
    }

    // ================= 消息发送逻辑 (修复核心) =================

    // ================= 消息发送逻辑 (修复核心) =================

    // ================= 消息发送逻辑 (修复核心) =================

    private void sendMessage() {
        String rawContent = etInput.getText().toString().trim();
        if (rawContent.isEmpty()) return;
        if (currentCharacter == null) {
            Toast.makeText(this, "请先选择角色", Toast.LENGTH_SHORT).show();
            return;
        }

        // Session ID 容错保护：防止在空状态下发消息导致记录丢失
        if (currentSessionId == -1) {
            createNewSession(currentCharacter.getId());
        }

        // 1. 开局语固化 (如果还在预览模式，先将预览的开局语存入数据库)
        if (isPreviewMode && currentPreviewMsg != null) {
            List<String> greetings = currentCharacter.getOpeningGreetings();
            if (greetings != null && currentGreetingIndex < greetings.size()) {
                currentPreviewMsg.setContent(greetings.get(currentGreetingIndex));
            }
            long id = dbHelper.addMessage(currentPreviewMsg);
            currentPreviewMsg.setId((int) id);
            isPreviewMode = false;
            layoutGreetings.setVisibility(View.GONE);
        }

        etInput.setText("");

        // 2. 添加用户消息到数据库和界面
        // 注意：先入库，确保 PromptBuilder 读取历史时能读到这条消息
        MessageBean userMsg = new MessageBean(currentSessionId, MessageBean.ROLE_USER, rawContent);
        long uid = dbHelper.addMessage(userMsg);
        userMsg.setId((int) uid);

        chatAdapter.addMessage(userMsg);
        recyclerChat.smoothScrollToPosition(chatAdapter.getItemCount() - 1);

        // 3. 触发 AI 回复
        // 传入 null，因为消息已经入库 (详见 triggerAIReply 注释)
        triggerAIReply(null);
    }

    /**
     * 核心修复：重新生成逻辑
     * 逻辑说明：删除目标消息之后的所有记录，然后从数据库重新获取最新状态，再触发 AI。
     */
    private void regenerateResponse(MessageBean targetMsg, int position) {
        if (isSending) return;

        List<MessageBean> currentList = chatAdapter.getMessageList();
        int cutOffIndex = -1;
        MessageBean latestUserMsg = null;

        // A. 点击 AI 消息 -> 删掉它，重试上一条 User 消息
        if (targetMsg.getRole() == MessageBean.ROLE_AI) {
            int aiIndex = currentList.indexOf(targetMsg);
            if (aiIndex == -1) aiIndex = position;

            // 往前找最近的 User
            for (int i = aiIndex - 1; i >= 0; i--) {
                MessageBean m = currentList.get(i);
                if (m.getRole() == MessageBean.ROLE_USER) {
                    latestUserMsg = m;
                    // 保留 User，删除 User 之后的所有消息
                    cutOffIndex = i + 1;
                    break;
                }
            }
            if (latestUserMsg == null) {
                Toast.makeText(this, "上方没有用户消息，无法重新生成", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        // B. 点击 User 消息 -> 删掉它后面的所有，重试这条 User 消息
        else if (targetMsg.getRole() == MessageBean.ROLE_USER) {
            latestUserMsg = targetMsg;
            int userIndex = currentList.indexOf(targetMsg);
            if (userIndex == -1) userIndex = position;
            // 保留这条 User，删除它之后的所有
            cutOffIndex = userIndex + 1;
        }

        // 执行删除 (同时操作 DB 和 Adapter)
        if (cutOffIndex != -1 && cutOffIndex < currentList.size()) {
            for (int i = currentList.size() - 1; i >= cutOffIndex; i--) {
                MessageBean toDel = currentList.get(i);
                dbHelper.deleteMessage(toDel.getId());
                chatAdapter.removeMessage(i);
            }
        }

        if (latestUserMsg != null) {
            triggerAIReply(null); // 原代码是: triggerAIReply(latestUserMsg.getContent());
        }
    }

    private void triggerAIReply(String userText) {
        startLoading();

        // [核心修复]
        // 1. 尝试从数据库获取完整历史
        // 注意：由于之前的 I/O Error，这里可能返回空，或者不包含最新的一条。
        List<MessageBean> history = new ArrayList<>();
        if (currentSessionId != -1) {
            history = dbHelper.getMessagesBySession(currentSessionId);
        }

        // 2. 调试日志：检查数据库是否真的写入成功了
        Log.d("ChatActivity", "Trigger AI Reply. DB History Size: " + history.size());

        // 3. 构建 Prompt
        // 即使 history 里缺了最新那条，PromptBuilder 现在会用 userText 自动补上。
        // [修复] 传入 null 作为 userText。
        // 因为在调用此方法前，userText 已经被写入到 history (数据库) 的末尾了。
        // 传入 null 会让 PromptBuilder 自动识别数据库最后一条 User 消息为“最新输入”，
        // 从而正确地将其与前面的历史记录切分开，避免历史记录被误判或重复。
        // [修复] 传入 null，强制 PromptBuilder 使用数据库里刚刚写入的最后一条消息作为“最新输入”
        JSONArray messages = PromptBuilder.buildContext(this, currentCharacter, history, null);

        AIAnalysisUtils.chatWithHistory(this, messages, new AIAnalysisUtils.AICallback() {
            @Override
            public void onReply(String rawReply) {
                stopLoading();
                // AI 回复入库
                MessageBean aiMsg = new MessageBean(currentSessionId, MessageBean.ROLE_AI, rawReply);
                long aid = dbHelper.addMessage(aiMsg);
                aiMsg.setId((int) aid);

                // 更新 UI
                chatAdapter.addMessage(aiMsg);
                recyclerChat.smoothScrollToPosition(chatAdapter.getItemCount() - 1);
            }

            @Override
            public void onError(String error) {
                stopLoading();
                Toast.makeText(ChatActivity.this, "发送失败: " + error, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void startLoading() {
        isSending = true;
        btnSend.setEnabled(false);
        rotateAnimator = ObjectAnimator.ofFloat(btnSend, "rotation", 0f, 360f);
        rotateAnimator.setDuration(800);
        rotateAnimator.setInterpolator(new LinearInterpolator());
        rotateAnimator.setRepeatCount(ObjectAnimator.INFINITE);
        rotateAnimator.start();
        btnSend.setImageResource(android.R.drawable.ic_popup_sync);
    }

    private void stopLoading() {
        isSending = false;
        btnSend.setEnabled(true);
        if (rotateAnimator != null) {
            rotateAnimator.cancel();
            btnSend.setRotation(0f);
        }
        btnSend.setImageResource(android.R.drawable.ic_menu_send);
    }

    // ================= 辅助功能弹窗 =================

    private void showWorldBookMenu() {
        // [功能新增] 增加第一项：管理当前角色
        String[] options = {
                "👤 查看/编辑当前角色",
                "📜 历史会话管理",
                "🌍 管理全局世界书",
                "📖 绑定角色世界书",
                "📚 世界书库管理",
                "🔍 查看当前 Prompt (调试)",
                "🆕 开启新对话"
        };
        new AlertDialog.Builder(this)
                .setTitle("更多操作")
                .setItems(options, (d, which) -> {
                    switch (which) {
                        case 0: if (currentCharacter != null) showCharacterDetailDialog(currentCharacter); break;
                        case 1: if (currentCharacter != null) showSessionHistoryDialog(); break;
                        case 2: showGlobalWorldBookDialog(); break;
                        case 3: if (currentCharacter != null) showBindBookDialog(); break;
                        case 4: startActivity(new Intent(this, WorldBookActivity.class)); break;
                        case 5: showPromptDebugDialog(); break;
                        case 6: if (currentCharacter != null) createNewSession(currentCharacter.getId()); break;
                    }
                })
                .show();
    }

    private void showSessionHistoryDialog() {
        List<SessionBean> sessions = dbHelper.getSessionsByCharacter(currentCharacter.getId());
        if (sessions.isEmpty()) { Toast.makeText(this, "暂无会话", Toast.LENGTH_SHORT).show(); return; }

        String[] titles = new String[sessions.size()];
        for(int i=0; i<sessions.size(); i++) {
            String t = sessions.get(i).getTitle();
            if (sessions.get(i).getId() == currentSessionId) t = "[当前] " + t;
            titles[i] = t;
        }

        new AlertDialog.Builder(this)
                .setTitle("历史会话")
                .setItems(titles, (dialog, which) -> switchSession(sessions.get(which).getId()))
                .setNeutralButton("删除", (d, w) -> {
                    new AlertDialog.Builder(this)
                            .setTitle("删除会话")
                            .setItems(titles, (dd, ww) -> {
                                dbHelper.deleteSession(sessions.get(ww).getId());
                                Toast.makeText(this, "已删除", Toast.LENGTH_SHORT).show();
                                loadLatestSessionForCharacter(currentCharacter.getId());
                            }).show();
                })
                .show();
    }

    private void showGlobalWorldBookDialog() {
        List<WorldBookBean> allBooks = dbHelper.getAllWorldBooks();
        String[] names = new String[allBooks.size()];
        boolean[] checked = new boolean[allBooks.size()];
        for (int i = 0; i < allBooks.size(); i++) {
            names[i] = allBooks.get(i).getName();
            checked[i] = allBooks.get(i).isGlobal();
        }
        new AlertDialog.Builder(this)
                .setTitle("全局世界书配置")
                .setMultiChoiceItems(names, checked, (dialog, which, isChecked) -> {
                    WorldBookBean book = allBooks.get(which);
                    book.setGlobal(isChecked);
                    dbHelper.updateWorldBook(book);
                })
                .setPositiveButton("完成", null)
                .show();
    }

    private void showBindBookDialog() {
        List<WorldBookBean> books = dbHelper.getAllWorldBooks();
        String[] items = new String[books.size() + 1];
        items[0] = "不绑定 (无)";
        int selectedIdx = 0;
        for (int i = 0; i < books.size(); i++) {
            items[i + 1] = books.get(i).getName();
            if (currentCharacter.getBoundWorldBookId() == books.get(i).getId()) selectedIdx = i + 1;
        }
        new AlertDialog.Builder(this)
                .setTitle("绑定专属世界书")
                .setSingleChoiceItems(items, selectedIdx, (d, which) -> {
                    int bookId = (which == 0) ? -1 : books.get(which - 1).getId();
                    currentCharacter.setBoundWorldBookId(bookId);
                    dbHelper.updateCharacter(currentCharacter);
                    d.dismiss();
                    Toast.makeText(this, "绑定已更新", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showPromptDebugDialog() {
        if (currentCharacter == null) return;

        // 1. 获取当前会话的完整历史
        List<MessageBean> h = new ArrayList<>();
        if (currentSessionId != -1) {
            h = dbHelper.getMessagesBySession(currentSessionId);
        }

        // 2. 如果在预览模式，加上预览消息
        if (isPreviewMode && currentPreviewMsg != null) {
            h.add(currentPreviewMsg);
        }

        // 3. 【核心修正】正确处理“输入框内容”
        // 如果输入框是空的（通常是刚发完消息），我们传 null。
        // 这样 PromptBuilder 会自动把数据库里最后一条消息当做“当前输入”来处理，
        // 从而展示出包含完整历史的 JSON 结构。
        String debugInput = etInput.getText().toString().trim();
        if (debugInput.isEmpty()) {
            debugInput = null;
        }

        // 4. 执行构建（这会更新 PromptBuilder.lastConstructedPrompt）
        PromptBuilder.buildContext(this, currentCharacter, h, debugInput);

        // 5. 显示结果（现在的 content 是真实的 JSON 了）
        String content = PromptBuilder.lastConstructedPrompt;

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Prompt 真实数据预览");
        ScrollView scrollView = new ScrollView(this);
        TextView tv = new TextView(this);
        tv.setText(content);
        tv.setTextSize(12);
        int padding = (int) (10 * getResources().getDisplayMetrics().density);
        tv.setPadding(padding, padding, padding, padding);
        tv.setTextIsSelectable(true);
        // 使用等宽字体，方便看 JSON 格式
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        scrollView.addView(tv);
        builder.setView(scrollView);
        builder.setPositiveButton("关闭", null);
        builder.setNeutralButton("复制 JSON", (d, w) -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Prompt", content));
                Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
            }
        });
        builder.show();
    }

    // ================= 角色详情与编辑 =================

    private void showCharacterDetailDialog(CharacterBean charBean) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_character_detail, null);
        builder.setView(view);

        builder.setNeutralButton("📤 导出", (d, w) -> {
            String[] exportOpts = {"导出为 PNG 角色卡 (含正则/世界书)", "导出为 JSON 文本"};
            new AlertDialog.Builder(this)
                    .setTitle("选择导出格式")
                    .setItems(exportOpts, (dd, ww) -> performExportCharacter(charBean, ww == 0))
                    .show();
        });

        AlertDialog dialog = builder.create();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        ImageView ivAvatar = view.findViewById(R.id.iv_detail_avatar);
        TextView tvName = view.findViewById(R.id.tv_detail_name);
        TextView tvDesc = view.findViewById(R.id.tv_detail_desc);
        TextView tvBind = view.findViewById(R.id.tv_bind_info);

        tvName.setText(charBean.getName());
        tvDesc.setText(charBean.getDescription());
        if (charBean.getAvatarPath() != null) {
            try { ivAvatar.setImageURI(Uri.parse(charBean.getAvatarPath())); } catch (Exception e) {}
        }

        // 点击放大
        ivAvatar.setOnClickListener(v -> showImagePreview(charBean.getAvatarPath()));

        String bindText = (charBean.getBoundWorldBookId() == -1) ? "未绑定世界书" : "已绑定专属世界书";
        tvBind.setText(bindText);

        view.findViewById(R.id.btn_start_chat).setOnClickListener(v -> {
            switchCharacter(charBean);
            dialog.dismiss();
        });
        view.findViewById(R.id.btn_edit_char).setOnClickListener(v -> {
            dialog.dismiss();
            showEditCharacterDialog(charBean);
        });
        view.findViewById(R.id.btn_delete_char).setOnClickListener(v -> {
            new AlertDialog.Builder(this).setTitle("删除").setMessage("确定删除?")
                    .setPositiveButton("删除", (d,w)->{
                        dbHelper.deleteCharacter(charBean.getId());
                        loadCharacterList(null);
                        if(currentCharacter!=null && currentCharacter.getId()==charBean.getId()) {
                            currentCharacter=null; updateEmptyState();
                        }
                        dialog.dismiss();
                    }).setNegativeButton("取消",null).show();
        });

        dialog.show();
    }

    /**
     * 核心功能：全屏图片预览 (FIT_CENTER 适配 3:2)
     */
    private void showImagePreview(String uriStr) {
        if (uriStr == null || uriStr.isEmpty()) return;

        AlertDialog.Builder builder = new AlertDialog.Builder(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        ImageView iv = new ImageView(this);
        iv.setBackgroundColor(0xFF000000); // 纯黑背景
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        try {
            iv.setImageURI(Uri.parse(uriStr));
        } catch (Exception e) {
            Toast.makeText(this, "图片加载失败", Toast.LENGTH_SHORT).show();
            return;
        }

        builder.setView(iv);
        AlertDialog dialog = builder.create();
        iv.setOnClickListener(v -> dialog.dismiss()); // 点击关闭
        dialog.show();
    }

    private void showEditCharacterDialog(@Nullable CharacterBean existing) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_edit_character, null);
        builder.setView(view);
        AlertDialog dialog = builder.create();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        EditText etName = view.findViewById(R.id.et_char_name);
        EditText etDesc = view.findViewById(R.id.et_char_desc);
        tempAvatarPreview = view.findViewById(R.id.iv_char_avatar_preview);

        RecyclerView recyclerGreetings = view.findViewById(R.id.recycler_greetings);
        recyclerGreetings.setLayoutManager(new LinearLayoutManager(this));

        List<String> initGreetings = new ArrayList<>();
        if (existing != null && existing.getOpeningGreetings() != null) {
            initGreetings.addAll(existing.getOpeningGreetings());
        }
        if (initGreetings.isEmpty()) initGreetings.add("");

        EditGreetingAdapter greetingAdapter = new EditGreetingAdapter(initGreetings);
        recyclerGreetings.setAdapter(greetingAdapter);

        tempAvatarUri = "";
        if (existing != null) {
            etName.setText(existing.getName());
            etDesc.setText(existing.getDescription());
            tempAvatarUri = existing.getAvatarPath();
            if (tempAvatarUri != null) {
                try { tempAvatarPreview.setImageURI(Uri.parse(tempAvatarUri)); } catch (Exception e) {}
            }
        }

        view.findViewById(R.id.btn_pick_avatar).setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQ_PICK_CHAR_AVATAR);
        });

        view.findViewById(R.id.btn_add_greeting).setOnClickListener(v -> greetingAdapter.addNewItem());

        view.findViewById(R.id.btn_save).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            if (name.isEmpty()) { Toast.makeText(this, "名字不能为空", Toast.LENGTH_SHORT).show(); return; }

            List<String> rawGreetings = greetingAdapter.getResultList();

            if (existing == null) {
                CharacterBean newChar = new CharacterBean(name, tempAvatarUri, etDesc.getText().toString());
                newChar.setOpeningGreetings(rawGreetings);
                long id = dbHelper.addCharacter(newChar);
                newChar.setId((int) id);
                loadCharacterList(null);
                switchCharacter(newChar);
            } else {
                existing.setName(name);
                existing.setDescription(etDesc.getText().toString());
                existing.setAvatarPath(tempAvatarUri);
                existing.setOpeningGreetings(rawGreetings);
                dbHelper.updateCharacter(existing);
                loadCharacterList(null);
                reloadCurrentCharacter();
            }
            dialog.dismiss();
        });
        view.findViewById(R.id.btn_cancel).setOnClickListener(v -> dialog.dismiss());

        dialog.show();
    }
}