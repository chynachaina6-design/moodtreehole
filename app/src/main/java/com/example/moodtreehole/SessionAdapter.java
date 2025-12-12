package com.example.moodtreehole;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 会话历史列表适配器
 * <p>
 * 用于在聊天界面中查看该角色的历史存档。
 */
public class SessionAdapter extends RecyclerView.Adapter<SessionAdapter.SessionViewHolder> {

    private Context context;
    private List<SessionBean> sessionList;
    private OnSessionItemClickListener listener;

    public interface OnSessionItemClickListener {
        void onSessionClick(SessionBean session);
        void onDeleteClick(SessionBean session, int position);
    }

    public SessionAdapter(Context context, List<SessionBean> sessionList, OnSessionItemClickListener listener) {
        this.context = context;
        this.sessionList = sessionList;
        this.listener = listener;
    }

    public void updateList(List<SessionBean> newList) {
        this.sessionList = newList;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public SessionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_session, parent, false);
        return new SessionViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull SessionViewHolder holder, int position) {
        SessionBean session = sessionList.get(position);

        holder.tvTitle.setText(session.getTitle());

        // 格式化时间戳 (例如: 12-09 14:30)
        SimpleDateFormat sdf = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
        holder.tvTime.setText(sdf.format(new Date(session.getTimestamp())));

        // 点击整个条目 -> 切换会话
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onSessionClick(session);
        });

        // 点击删除按钮
        holder.btnDelete.setOnClickListener(v -> {
            if (listener != null) listener.onDeleteClick(session, position);
        });
    }

    @Override
    public int getItemCount() {
        return sessionList.size();
    }

    static class SessionViewHolder extends RecyclerView.ViewHolder {
        TextView tvTitle, tvTime;
        ImageView btnDelete;

        public SessionViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tv_title);
            tvTime = itemView.findViewById(R.id.tv_time);
            btnDelete = itemView.findViewById(R.id.btn_delete_session);
        }
    }
}