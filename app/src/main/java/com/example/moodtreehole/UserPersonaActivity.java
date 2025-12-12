package com.example.moodtreehole;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.List;

/**
 * 用户人设管理页
 * <p>
 * 功能：
 * 1. 管理用户的多重身份 (Persona)。
 * 2. 切换当前生效的身份 (PromptBuilder 会读取这个身份)。
 * 3. 设置用户头像 (ChatActivity 中显示)。
 */
public class UserPersonaActivity extends AppCompatActivity {

    private static final int REQ_PICK_AVATAR = 301;

    private DatabaseHelper dbHelper;
    private RecyclerView recyclerPersonas;
    private PersonaAdapter adapter;

    // 临时变量用于头像选择
    private String tempAvatarUri = "";
    private ImageView tempAvatarPreview;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_user_persona);

        dbHelper = new DatabaseHelper(this);
        initViews();
        loadPersonas();
    }

    private void initViews() {
        ImageButton btnBack = findViewById(R.id.btn_back);
        recyclerPersonas = findViewById(R.id.recycler_personas);
        FloatingActionButton fabAdd = findViewById(R.id.fab_add_persona);

        btnBack.setOnClickListener(v -> finish());
        fabAdd.setOnClickListener(v -> showEditDialog(null));

        recyclerPersonas.setLayoutManager(new LinearLayoutManager(this));
        adapter = new PersonaAdapter(new ArrayList<>());
        recyclerPersonas.setAdapter(adapter);
    }

    private void loadPersonas() {
        List<UserPersonaBean> list = dbHelper.getAllUserPersonas();
        adapter.setList(list);
    }

    private void showEditDialog(@Nullable UserPersonaBean existing) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        // 复用通用的角色编辑弹窗布局，或者专门的布局
        View view = getLayoutInflater().inflate(R.layout.dialog_edit_persona, null);
        builder.setView(view);
        AlertDialog dialog = builder.create();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        EditText etName = view.findViewById(R.id.et_user_name);
        EditText etDesc = view.findViewById(R.id.et_user_desc);
        tempAvatarPreview = view.findViewById(R.id.iv_user_avatar_preview);
        Button btnPick = view.findViewById(R.id.btn_pick_avatar);
        Button btnSave = view.findViewById(R.id.btn_save);
        Button btnCancel = view.findViewById(R.id.btn_cancel);

        tempAvatarUri = "";
        if (existing != null) {
            etName.setText(existing.getName());
            etDesc.setText(existing.getDescription());
            tempAvatarUri = existing.getAvatarPath();
            if (tempAvatarUri != null) {
                try { tempAvatarPreview.setImageURI(Uri.parse(tempAvatarUri)); } catch (Exception e) {}
            }
        } else {
            // 默认值
            etName.setText("User");
        }

        btnPick.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQ_PICK_AVATAR);
        });

        btnSave.setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, "名称不能为空", Toast.LENGTH_SHORT).show();
                return;
            }
            String desc = etDesc.getText().toString();

            if (existing == null) {
                UserPersonaBean newPersona = new UserPersonaBean(name, tempAvatarUri, desc);
                // 如果是第一个添加的，自动选中
                dbHelper.addUserPersona(newPersona);
                if (dbHelper.getAllUserPersonas().size() == 1) {
                    dbHelper.setSelectedUserPersona(dbHelper.getAllUserPersonas().get(0).getId());
                }
            } else {
                existing.setName(name);
                existing.setDescription(desc);
                existing.setAvatarPath(tempAvatarUri);
                dbHelper.updateUserPersona(existing);
            }
            loadPersonas();
            dialog.dismiss();
        });

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_AVATAR && resultCode == Activity.RESULT_OK && data != null) {
            Uri uri = data.getData();
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            tempAvatarUri = uri.toString();
            if (tempAvatarPreview != null) tempAvatarPreview.setImageURI(uri);
        }
    }

    // --- Adapter ---
    class PersonaAdapter extends RecyclerView.Adapter<PersonaAdapter.Holder> {
        List<UserPersonaBean> list;

        PersonaAdapter(List<UserPersonaBean> list) { this.list = list; }

        void setList(List<UserPersonaBean> list) {
            this.list = list;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_user_persona, parent, false);
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            UserPersonaBean p = list.get(position);
            holder.tvName.setText(p.getName());

            String desc = p.getDescription();
            if (desc == null || desc.isEmpty()) desc = "(无详细设定)";
            holder.tvDesc.setText(desc);

            if (p.getAvatarPath() != null) {
                try { holder.ivAvatar.setImageURI(Uri.parse(p.getAvatarPath())); }
                catch (Exception e) { holder.ivAvatar.setImageResource(android.R.drawable.ic_menu_myplaces); }
            } else {
                holder.ivAvatar.setImageResource(android.R.drawable.ic_menu_myplaces);
            }

            // 状态显示
            if (p.isSelected()) {
                holder.tvStatus.setVisibility(View.VISIBLE);
                holder.tvStatus.setText("当前使用");
                holder.tvStatus.setTextColor(0xFF2196F3); // Blue
                holder.itemView.setBackgroundColor(0xFFE3F2FD); // Light Blue Bg
            } else {
                holder.tvStatus.setVisibility(View.GONE);
                holder.itemView.setBackgroundColor(0xFFFFFFFF);
            }

            holder.itemView.setOnClickListener(v -> {
                dbHelper.setSelectedUserPersona(p.getId());
                loadPersonas();
                Toast.makeText(UserPersonaActivity.this, "已切换为: " + p.getName(), Toast.LENGTH_SHORT).show();
            });

            holder.btnEdit.setOnClickListener(v -> showEditDialog(p));

            holder.btnDelete.setOnClickListener(v -> {
                if (p.isSelected()) {
                    Toast.makeText(UserPersonaActivity.this, "无法删除当前正在使用的人设", Toast.LENGTH_SHORT).show();
                    return;
                }
                new AlertDialog.Builder(UserPersonaActivity.this)
                        .setTitle("删除")
                        .setMessage("确定删除人设 " + p.getName() + " 吗？")
                        .setPositiveButton("删除", (d, w) -> {
                            dbHelper.deleteUserPersona(p.getId());
                            loadPersonas();
                        })
                        .setNegativeButton("取消", null)
                        .show();
            });
        }

        @Override
        public int getItemCount() { return list.size(); }

        class Holder extends RecyclerView.ViewHolder {
            TextView tvName, tvDesc, tvStatus;
            ImageView ivAvatar;
            View btnEdit, btnDelete;

            Holder(View v) {
                super(v);
                tvName = v.findViewById(R.id.tv_persona_name);
                tvDesc = v.findViewById(R.id.tv_persona_desc);
                tvStatus = v.findViewById(R.id.tv_status);
                ivAvatar = v.findViewById(R.id.iv_persona_avatar);
                btnEdit = v.findViewById(R.id.btn_edit);
                btnDelete = v.findViewById(R.id.btn_delete);
            }
        }
    }
}