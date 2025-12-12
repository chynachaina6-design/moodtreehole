package com.example.moodtreehole;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.List;

/**
 * 正则脚本列表适配器
 * <p>
 * 核心职责：
 * 1. 展示脚本名称、正则预览。
 * 2. 动态生成作用域徽章 (User/AI/Display/Prompt)。
 * 3. 动态生成深度徽章 (Depth)。
 * 4. 处理开关切换、编辑、删除操作。
 */
public class RegexAdapter extends RecyclerView.Adapter<RegexAdapter.Holder> {

    private Context context;
    private List<RegexScriptBean> list;
    private OnActionListener listener;

    public interface OnActionListener {
        void onEdit(RegexScriptBean script);
        void onDelete(RegexScriptBean script);
        void onToggle(RegexScriptBean script, boolean isEnabled);
    }

    public RegexAdapter(Context context, List<RegexScriptBean> list, OnActionListener listener) {
        this.context = context;
        this.list = list;
        this.listener = listener;
    }

    public void setList(List<RegexScriptBean> list) {
        this.list = list;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_regex_script, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        RegexScriptBean item = list.get(position);

        // 1. 基本信息
        holder.tvName.setText(item.getName());

        // 预览只显示前50个字符，防止过长
        // 提示用户这是 DOTALL 模式 (/s)
        String patternPreview = "/" + item.getPattern() + "/s";
        if (patternPreview.length() > 60) {
            patternPreview = patternPreview.substring(0, 60) + "...";
        }
        holder.tvPattern.setText(patternPreview);

        // 2. 生成作用域徽章 (Badges)
        StringBuilder sbScope = new StringBuilder();

        // --- 目标徽章 (Who) ---
        if (item.isRunOnUser() && item.isRunOnAI()) {
            sbScope.append("[双向] ");
        } else if (item.isRunOnUser()) {
            sbScope.append("[User] ");
        } else if (item.isRunOnAI()) {
            sbScope.append("[AI] ");
        } else {
            sbScope.append("[OFF] "); // 理论不应存在
        }

        // --- 场景徽章 (Where) ---
        if (item.isRunOnDisplay() && item.isRunOnPrompt()) {
            sbScope.append("[全场景] ");
        } else if (item.isRunOnDisplay()) {
            sbScope.append("[仅显示] ");
        } else if (item.isRunOnPrompt()) {
            sbScope.append("[仅Prompt] ");
        } else {
            sbScope.append("[无效] ");
        }

        // --- 深度徽章 (Depth) ---
        // 格式: @Depth(0-5) 或 @Depth(0+)
        if (item.getMinDepth() > 0 || item.getMaxDepth() != -1) {
            sbScope.append(" @D(").append(item.getMinDepth());
            if (item.getMaxDepth() != -1) {
                sbScope.append("-").append(item.getMaxDepth());
            } else {
                sbScope.append("+"); // 无限深
            }
            sbScope.append(")");
        } else {
            // 默认 0+ (即对所有消息生效)
            // 可以选择不显示，或者显示 @All
        }

        holder.tvScopeBadge.setText(sbScope.toString());

        // 3. 设置归属徽章颜色和文字
        if (item.getCharacterId() == -1) {
            holder.tvOwnerBadge.setText("全局 Global");
            // 橙色背景 (Global)
            holder.tvOwnerBadge.setBackgroundTintList(ColorStateList.valueOf(0xFFFFF3E0));
            holder.tvOwnerBadge.setTextColor(0xFFEF6C00);
        } else {
            holder.tvOwnerBadge.setText("专属 Character");
            // 绿色背景 (Local)
            holder.tvOwnerBadge.setBackgroundTintList(ColorStateList.valueOf(0xFFE8F5E9));
            holder.tvOwnerBadge.setTextColor(0xFF2E7D32);
        }

        // 4. 开关状态
        // 移除监听器防止复用时触发
        holder.switchEnable.setOnCheckedChangeListener(null);
        holder.switchEnable.setChecked(item.isEnabled());

        // 绑定新监听器
        holder.switchEnable.setOnCheckedChangeListener((v, isChecked) -> {
            item.setEnabled(isChecked);
            listener.onToggle(item, isChecked);
        });

        // 5. 编辑和删除按钮
        holder.btnEdit.setOnClickListener(v -> listener.onEdit(item));
        holder.btnDelete.setOnClickListener(v -> listener.onDelete(item));
    }

    @Override
    public int getItemCount() {
        return list.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        TextView tvName, tvPattern, tvScopeBadge, tvOwnerBadge;
        SwitchMaterial switchEnable;
        Button btnEdit, btnDelete;

        public Holder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tv_name);
            tvPattern = itemView.findViewById(R.id.tv_pattern_preview);
            tvScopeBadge = itemView.findViewById(R.id.tv_scope_badge);
            tvOwnerBadge = itemView.findViewById(R.id.tv_owner_badge);
            switchEnable = itemView.findViewById(R.id.switch_enable);
            btnEdit = itemView.findViewById(R.id.btn_edit);
            btnDelete = itemView.findViewById(R.id.btn_delete);
        }
    }
}