package com.example.moodtreehole;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/**
 * 聊天列表适配器 (ChatAdapter) - 最终修复版
 * <p>
 * 修复重点：
 * 1. [核心一致性] 修复深度(Depth)计算逻辑。现在计算深度时会自动跳过 hidden 消息，
 *    确保 UI 层显示的正则清洗效果与 PromptBuilder 发送给 AI 的上下文完全一致。
 * 2. [健壮性] 增加对空消息列表的保护。
 */
public class ChatAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private Context context;
    private List<MessageBean> messageList;

    // 头像与名称数据
    private String userAvatarStr;
    private String aiAvatarStr;
    private String characterName = "AI"; // 默认为 AI，支持动态修改

    // 回调接口：将操作权移交回 Activity
    private OnMessageActionListener actionListener;

    // 当前角色ID，用于正则匹配 (区分不同角色的清洗规则)
    private int currentCharacterId = -1;

    /**
     * 动作监听接口
     */
    public interface OnMessageActionListener {
        void onDelete(MessageBean msg, int position);
        void onEdit(MessageBean msg, int position, String originalContent);
        void onRegenerate(MessageBean msg, int position);
        void onHide(MessageBean msg, int position, boolean newHiddenState);
        void onAvatarClick(String avatarUri); // 头像点击，传递给 Activity 处理全屏预览
    }

    public ChatAdapter(Context context, String userAvatar, String aiAvatar, OnMessageActionListener listener) {
        this.context = context;
        this.messageList = new ArrayList<>();
        this.userAvatarStr = userAvatar;
        this.aiAvatarStr = aiAvatar;
        this.actionListener = listener;
    }

    // --- 配置更新方法 ---

    public void setCharacterId(int charId) {
        this.currentCharacterId = charId;
    }

    public void setCharacterName(String name) {
        if (name != null && !name.isEmpty()) {
            this.characterName = name;
        } else {
            this.characterName = "AI";
        }
        notifyDataSetChanged();
    }

    public void setAvatars(String userAvatar, String aiAvatar) {
        this.userAvatarStr = userAvatar;
        this.aiAvatarStr = aiAvatar;
        notifyDataSetChanged();
    }

    // --- 数据列表操作 ---

    public void setMessages(List<MessageBean> list) {
        this.messageList = (list != null) ? new ArrayList<>(list) : new ArrayList<>();
        notifyDataSetChanged();
    }

    public List<MessageBean> getMessageList() {
        return messageList;
    }

    public void addMessage(MessageBean msg) {
        if (msg == null) return;
        this.messageList.add(msg);
        notifyItemInserted(messageList.size() - 1);
    }

    public void removeMessage(int position) {
        if (position >= 0 && position < messageList.size()) {
            messageList.remove(position);
            notifyItemRemoved(position);
            notifyItemRangeChanged(position, messageList.size() - position);
        }
    }

    public void updateMessageContent(int position, String content) {
        if (position >= 0 && position < messageList.size()) {
            messageList.get(position).setContent(content);
            notifyItemChanged(position);
        }
    }

    public void updateMessageHiddenState(int position, boolean isHidden) {
        if (position >= 0 && position < messageList.size()) {
            messageList.get(position).setHidden(isHidden);
            // 隐藏状态改变会影响深度计算，必须刷新整个列表或至少刷新该位置之前的所有项
            // 为了保险和简单，这里建议刷新全列表，或者至少刷新可视区域
            notifyDataSetChanged();
        }
    }

    // --- 视图创建逻辑 ---

    @Override
    public int getItemViewType(int position) {
        MessageBean msg = messageList.get(position);
        return (msg != null) ? msg.getRole() : MessageBean.ROLE_USER;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == MessageBean.ROLE_USER) {
            View view = LayoutInflater.from(context).inflate(R.layout.item_chat_right, parent, false);
            return new RightViewHolder(view);
        } else {
            // AI 或 System 消息都使用左侧布局
            View view = LayoutInflater.from(context).inflate(R.layout.item_chat_left, parent, false);
            return new LeftViewHolder(view);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        MessageBean msg = messageList.get(position);
        if (msg == null) return;

        if (holder instanceof RightViewHolder) {
            ((RightViewHolder) holder).bind(msg, position);
        } else if (holder instanceof LeftViewHolder) {
            ((LeftViewHolder) holder).bind(msg, position);
        }
    }

    @Override
    public int getItemCount() {
        return messageList != null ? messageList.size() : 0;
    }

    // ================= 核心内部逻辑 =================

    /**
     * 获取经过正则清洗后的显示文本
     * <p>
     * [核心修复] 深度计算逻辑重构：
     * 深度 (Depth) = 当前消息之后有多少条“非隐藏”消息。
     * 必须遍历后续列表进行统计，才能与 PromptBuilder 保持一致。
     */
    private String getDisplayContent(MessageBean msg, int position) {
        if (msg == null) return "";
        String rawContent = msg.getContent();

        // 1. 计算逻辑深度 (Logical Depth)
        int logicalDepth = 0;
        for (int i = position + 1; i < messageList.size(); i++) {
            MessageBean laterMsg = messageList.get(i);
            if (!laterMsg.isHidden()) {
                logicalDepth++;
            }
        }

        try {
            // 2. 调用 RegexManager，传入正确的深度
            return RegexManager.getInstance(context).processText(
                    rawContent,
                    RegexManager.SCENE_DISPLAY,
                    msg.getRole(),
                    currentCharacterId,
                    logicalDepth
            );
        } catch (Exception e) {
            return rawContent;
        }
    }

    /**
     * 复制文本到剪贴板
     */
    private void copyText(String text, String label) {
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("ChatContent", text));
            Toast.makeText(context, label + " 已复制", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * 显示长按菜单 (操作入口)
     */
    private void showLongPressMenu(MessageBean msg, int position, String displayContent) {
        String toggleHideText = msg.isHidden() ? "👀 取消隐藏 (加入上下文)" : "👻 设为隐藏 (幽灵模式)";

        // 菜单选项
        String[] options = {
                "📄 复制 (显示内容)",
                "📝 复制 (源码/Markdown)",
                "✏️ 编辑消息",
                toggleHideText,
                "🔄 重新生成 (Regenerate)",
                "🗑️ 删除消息"
        };

        new AlertDialog.Builder(context)
                .setTitle("消息操作")
                .setItems(options, (d, which) -> {
                    switch (which) {
                        case 0: // 复制显示
                            copyText(displayContent, "显示内容");
                            break;
                        case 1: // 复制源码
                            copyText(msg.getContent(), "原始内容");
                            break;
                        case 2: // 编辑
                            if (actionListener != null) {
                                actionListener.onEdit(msg, position, msg.getContent());
                            }
                            break;
                        case 3: // 隐藏/幽灵
                            if (actionListener != null) {
                                actionListener.onHide(msg, position, !msg.isHidden());
                            }
                            break;
                        case 4: // 重生成
                            if (actionListener != null) {
                                actionListener.onRegenerate(msg, position);
                            }
                            break;
                        case 5: // 删除
                            new AlertDialog.Builder(context)
                                    .setTitle("删除")
                                    .setMessage("确定永久删除这条消息吗？")
                                    .setPositiveButton("删除", (dd, ww) -> {
                                        if (actionListener != null) actionListener.onDelete(msg, position);
                                    })
                                    .setNegativeButton("取消", null)
                                    .show();
                            break;
                    }
                })
                .show();
    }

    /**
     * 统一处理头像样式 (填充模式 + 占位图)
     */
    private void setupAvatarView(ImageView iv, String uriStr, int placeholderRes) {
        if (iv == null) return;
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (uriStr != null && !uriStr.isEmpty()) {
            try {
                iv.setImageURI(Uri.parse(uriStr));
            } catch (Exception e) {
                iv.setImageResource(placeholderRes);
            }
        } else {
            iv.setImageResource(placeholderRes);
        }
    }

    // ================= ViewHolder 定义 =================

    class RightViewHolder extends RecyclerView.ViewHolder {
        TextView tvContent;
        ImageView ivAvatar;
        ImageView ivHiddenState;
        View bubbleContainer;

        RightViewHolder(View itemView) {
            super(itemView);
            tvContent = itemView.findViewById(R.id.tv_content);
            ivAvatar = itemView.findViewById(R.id.iv_user_avatar);
            ivHiddenState = itemView.findViewById(R.id.iv_hidden_state);
            bubbleContainer = itemView.findViewById(R.id.layout_bubble);
        }

        void bind(MessageBean msg, int position) {
            String displayContent = getDisplayContent(msg, position);
            tvContent.setText(displayContent.isEmpty() && !msg.getContent().isEmpty() ? "(内容已隐藏)" : displayContent);

            // 隐藏状态 UI
            if (msg.isHidden()) {
                if (bubbleContainer != null && bubbleContainer.getBackground() != null) {
                    bubbleContainer.getBackground().setColorFilter(Color.parseColor("#757575"), PorterDuff.Mode.MULTIPLY);
                }
                if (ivHiddenState != null) ivHiddenState.setVisibility(View.VISIBLE);
                tvContent.setAlpha(0.7f);
            } else {
                if (bubbleContainer != null && bubbleContainer.getBackground() != null) {
                    bubbleContainer.getBackground().clearColorFilter();
                }
                if (ivHiddenState != null) ivHiddenState.setVisibility(View.GONE);
                tvContent.setAlpha(1.0f);
            }

            setupAvatarView(ivAvatar, userAvatarStr, android.R.drawable.ic_menu_myplaces);
            if (ivAvatar != null) {
                ivAvatar.setOnClickListener(v -> {
                    if (actionListener != null) actionListener.onAvatarClick(userAvatarStr);
                });
            }

            View.OnLongClickListener longClick = v -> {
                showLongPressMenu(msg, position, displayContent);
                return true;
            };
            tvContent.setOnLongClickListener(longClick);
            if (bubbleContainer != null) bubbleContainer.setOnLongClickListener(longClick);
        }
    }

    class LeftViewHolder extends RecyclerView.ViewHolder {
        TextView tvContent;
        ImageView ivAvatar;
        ImageView ivHiddenState;
        View bubbleContainer;
        TextView tvNameLabel;

        LeftViewHolder(View itemView) {
            super(itemView);
            tvContent = itemView.findViewById(R.id.tv_content);
            ivAvatar = itemView.findViewById(R.id.iv_ai_avatar);
            ivHiddenState = itemView.findViewById(R.id.iv_hidden_state);
            bubbleContainer = itemView.findViewById(R.id.layout_bubble);
            tvNameLabel = itemView.findViewById(R.id.tv_char_name);
        }

        void bind(MessageBean msg, int position) {
            String displayContent = getDisplayContent(msg, position);
            tvContent.setText(displayContent.isEmpty() && !msg.getContent().isEmpty() ? "(内容已隐藏)" : displayContent);

            if (tvNameLabel != null) {
                tvNameLabel.setText(characterName);
                tvNameLabel.setVisibility(View.VISIBLE);
            }

            if (msg.isHidden()) {
                if (bubbleContainer != null && bubbleContainer.getBackground() != null) {
                    bubbleContainer.getBackground().setColorFilter(Color.parseColor("#E0E0E0"), PorterDuff.Mode.MULTIPLY);
                }
                if (ivHiddenState != null) ivHiddenState.setVisibility(View.VISIBLE);
                tvContent.setAlpha(0.6f);
            } else {
                if (bubbleContainer != null && bubbleContainer.getBackground() != null) {
                    bubbleContainer.getBackground().clearColorFilter();
                }
                if (ivHiddenState != null) ivHiddenState.setVisibility(View.GONE);
                tvContent.setAlpha(1.0f);
            }

            setupAvatarView(ivAvatar, aiAvatarStr, android.R.drawable.ic_btn_speak_now);
            if (ivAvatar != null) {
                ivAvatar.setOnClickListener(v -> {
                    if (actionListener != null) actionListener.onAvatarClick(aiAvatarStr);
                });
            }

            View.OnLongClickListener longClick = v -> {
                showLongPressMenu(msg, position, displayContent);
                return true;
            };
            tvContent.setOnLongClickListener(longClick);
            if (bubbleContainer != null) bubbleContainer.setOnLongClickListener(longClick);
        }
    }
}