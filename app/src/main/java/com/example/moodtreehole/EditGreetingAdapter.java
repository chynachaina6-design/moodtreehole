package com.example.moodtreehole;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/**
 * 开局语编辑列表适配器 (加强完整版)
 * <p>
 * 核心功能：
 * 1. 动态增删开局语输入框。
 * 2. 完美解决 RecyclerView 复用导致的 EditText 数据错乱问题。
 * 3. 实时同步输入内容到 List 数据源。
 * 4. 防止用户删除最后一行导致无法输入。
 */
public class EditGreetingAdapter extends RecyclerView.Adapter<EditGreetingAdapter.ViewHolder> {

    // 数据源：存储每一行开局语的文本
    private List<String> greetings;

    public EditGreetingAdapter(List<String> greetings) {
        // 使用 ArrayList 包装，确保列表可变（支持增删）
        this.greetings = (greetings != null) ? new ArrayList<>(greetings) : new ArrayList<>();

        // 逻辑完善：如果传入的是空列表，默认加一行空的，方便用户直接开始打字
        if (this.greetings.isEmpty()) {
            this.greetings.add("");
        }
    }

    /**
     * 外部调用：添加一行新的输入框
     */
    public void addNewItem() {
        greetings.add(""); // 数据源加空字符串
        // 通知 RecyclerView 在末尾插入了一项，会有动画效果
        notifyItemInserted(greetings.size() - 1);
    }

    /**
     * 外部调用：获取最终编辑结果
     * 逻辑完善：自动过滤掉全空的行，防止存入垃圾数据
     */
    public List<String> getResultList() {
        List<String> result = new ArrayList<>();
        for (String s : greetings) {
            if (s != null && !s.trim().isEmpty()) {
                result.add(s);
            }
        }
        return result;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // 加载 item_edit_greeting.xml 布局
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_edit_greeting, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        // --- 核心难点解决：防止 EditText 数据错乱 ---

        // 1. 必须先移除旧的 TextWatcher
        // 原因：RecyclerView 会复用 View。如果不移除，上一个 Item 的监听器还会残留在 EditText 里，
        // 当我们调用 setText 时，会错误地触发旧监听器，导致数据修改到错误的行。
        if (holder.textWatcher != null) {
            holder.etContent.removeTextChangedListener(holder.textWatcher);
        }

        // 2. 绑定当前行的数据
        // 增加越界判断，由 position 保证安全
        if (position < greetings.size()) {
            holder.etContent.setText(greetings.get(position));
        } else {
            holder.etContent.setText("");
        }

        // 3. 设置提示语 (Hint)
        holder.etContent.setHint("开局语 " + (position + 1) + " (支持换行)");

        // 4. 创建新的 TextWatcher
        holder.textWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                // 逻辑完善：使用 holder.getAdapterPosition() 获取实时位置
                // 不要使用方法参数里的 final position，因为删除条目后，final position 不会更新，
                // 但 getAdapterPosition() 会返回当前的正确位置。
                int currentPos = holder.getAdapterPosition();

                // 确保位置有效且未越界
                if (currentPos != RecyclerView.NO_POSITION && currentPos < greetings.size()) {
                    greetings.set(currentPos, s.toString());
                }
            }
        };

        // 5. 添加新的监听器
        holder.etContent.addTextChangedListener(holder.textWatcher);

        // 6. 删除按钮逻辑
        holder.btnDelete.setOnClickListener(v -> {
            int currentPos = holder.getAdapterPosition();
            if (currentPos != RecyclerView.NO_POSITION && currentPos < greetings.size()) {
                // 移除数据
                greetings.remove(currentPos);
                // 通知 UI 移除
                notifyItemRemoved(currentPos);
                // 逻辑完善：通知后续所有条目位置改变，这样它们的 Hint (开局语 2 -> 开局语 1) 才会刷新
                notifyItemRangeChanged(currentPos, greetings.size() - currentPos);

                // 逻辑完善：如果删光了，自动补一行，防止空白
                if (greetings.isEmpty()) {
                    greetings.add("");
                    notifyItemInserted(0);
                }
            }
        });

        // 7. 逻辑完善：强制 EditText 获取焦点时的行为（可选优化）
        // 确保点击时光标定位到末尾（根据用户习惯可加可不加，这里为了稳定性暂不强制移动光标）
    }

    @Override
    public int getItemCount() {
        return greetings.size();
    }

    /**
     * ViewHolder 缓存类
     */
    static class ViewHolder extends RecyclerView.ViewHolder {
        EditText etContent;
        ImageButton btnDelete;

        // 关键：持有 TextWatcher 的引用，以便在 onBindViewHolder 中移除
        TextWatcher textWatcher;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            etContent = itemView.findViewById(R.id.et_greeting_content);
            btnDelete = itemView.findViewById(R.id.btn_delete_greeting);
        }
    }
}