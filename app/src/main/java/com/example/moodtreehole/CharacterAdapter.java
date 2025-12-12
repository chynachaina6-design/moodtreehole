package com.example.moodtreehole;

import android.content.Context;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/**
 * 角色列表适配器
 * <p>
 * 用于侧边栏或搜索页，展示角色头像、名称、简介以及世界书绑定状态。
 */
public class CharacterAdapter extends RecyclerView.Adapter<CharacterAdapter.ViewHolder> {

    private Context context;
    private List<CharacterBean> characterList;
    private OnCharacterClickListener listener;

    public interface OnCharacterClickListener {
        void onCharacterClick(CharacterBean character);
    }

    public CharacterAdapter(Context context, List<CharacterBean> characterList, OnCharacterClickListener listener) {
        this.context = context;
        this.characterList = characterList;
        this.listener = listener;
    }

    public void updateList(List<CharacterBean> newList) {
        this.characterList = newList;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_character, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        CharacterBean character = characterList.get(position);

        holder.tvName.setText(character.getName());

        // 截取简介预览 (防止过长撑破布局)
        String desc = character.getDescription();
        if (desc != null && desc.length() > 30) {
            desc = desc.substring(0, 30) + "...";
        }
        holder.tvDesc.setText((desc != null && !desc.isEmpty()) ? desc : "暂无描述");

        // 加载头像
        String avatarPath = character.getAvatarPath();
        if (avatarPath != null && !avatarPath.isEmpty()) {
            try {
                holder.ivAvatar.setImageURI(Uri.parse(avatarPath));
            } catch (Exception e) {
                holder.ivAvatar.setImageResource(android.R.drawable.ic_menu_myplaces);
            }
        } else {
            holder.ivAvatar.setImageResource(android.R.drawable.ic_menu_myplaces);
        }

        // 绑定世界书状态标识
        if (character.getBoundWorldBookId() != -1) {
            holder.tvBindStatus.setVisibility(View.VISIBLE);
            holder.tvBindStatus.setText("已绑定世界书");
            holder.tvBindStatus.setTextColor(0xFF3F51B5); // Indigo
        } else {
            holder.tvBindStatus.setVisibility(View.GONE);
        }

        // 点击事件
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onCharacterClick(character);
            }
        });
    }

    @Override
    public int getItemCount() {
        return characterList.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView ivAvatar;
        TextView tvName;
        TextView tvDesc;
        TextView tvBindStatus;
        CardView cardAvatarContainer;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivAvatar = itemView.findViewById(R.id.iv_item_char_avatar);
            tvName = itemView.findViewById(R.id.tv_item_char_name);
            tvDesc = itemView.findViewById(R.id.tv_item_char_desc);
            tvBindStatus = itemView.findViewById(R.id.tv_item_bind_status);
            cardAvatarContainer = itemView.findViewById(R.id.card_avatar_container);
        }
    }
}