package com.example.moodtreehole;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.List;

/**
 * 世界书管理主页 (最终完整版)
 * <p>
 * 功能更新：
 * 1. [修复] 弹窗按钮消失问题：使用自定义 XML 布局 (dialog_simple_input.xml) 代替原生 AlertDialog。
 * 2. [保留] 批量导入、深度导出、核心增删改查功能。
 */
public class WorldBookActivity extends AppCompatActivity {

    // SAF 请求码
    private static final int REQ_EXPORT_BOOK = 501;
    private static final int REQ_IMPORT_BOOK = 502; // 单个导入
    private static final int REQ_BATCH_IMPORT = 503; // 批量导入

    private DatabaseHelper dbHelper;
    private RecyclerView recyclerBooks;
    private EditText etSearch;
    private BookAdapter adapter;
    private LinearLayout layoutEmpty; // 空状态视图

    // 导出时的临时变量
    private String tempExportContent = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_world_book);

        dbHelper = new DatabaseHelper(this);
        initViews();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 每次返回时刷新数据
        loadBooks(etSearch.getText().toString());
    }

    private void initViews() {
        ImageButton btnBack = findViewById(R.id.btn_back);
        etSearch = findViewById(R.id.et_search_book);
        recyclerBooks = findViewById(R.id.recycler_books);
        layoutEmpty = findViewById(R.id.layout_empty);
        FloatingActionButton fabAdd = findViewById(R.id.fab_add_book);

        btnBack.setOnClickListener(v -> finish());

        // 新建按钮 -> 弹出菜单
        fabAdd.setOnClickListener(v -> showAddMenuDialog());

        recyclerBooks.setLayoutManager(new LinearLayoutManager(this));
        adapter = new BookAdapter(new ArrayList<>());
        recyclerBooks.setAdapter(adapter);

        // 搜索框实时监听
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                loadBooks(s.toString());
            }
        });
    }

    private void loadBooks(String keyword) {
        List<WorldBookBean> books = dbHelper.searchWorldBooks(keyword);
        adapter.setList(books);

        // 控制空状态显示
        if (books.isEmpty()) {
            layoutEmpty.setVisibility(View.VISIBLE);
            recyclerBooks.setVisibility(View.GONE);
        } else {
            layoutEmpty.setVisibility(View.GONE);
            recyclerBooks.setVisibility(View.VISIBLE);
        }
    }

    // ================= 核心功能：导入导出 (含批量) =================

    private void showAddMenuDialog() {
        String[] options = {
                "📖 新建空白世界书",
                "📂 从 JSON 导入 (单个)",
                "📦 批量导入 (支持多选 JSON)"
        };
        new AlertDialog.Builder(this)
                .setTitle("添加世界书")
                .setItems(options, (d, which) -> {
                    switch (which) {
                        case 0:
                            showNameDialog(null, false);
                            break;
                        case 1:
                            performImport(false);
                            break;
                        case 2:
                            performImport(true);
                            break;
                    }
                })
                .show();
    }

    private void performImport(boolean isBatch) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        if (isBatch) {
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        intent.setType("application/json");
        startActivityForResult(intent, isBatch ? REQ_BATCH_IMPORT : REQ_IMPORT_BOOK);
    }

    private void performExport(WorldBookBean book) {
        List<WorldEntryBean> entries = dbHelper.getEntriesByBook(book.getId());
        tempExportContent = BackupUtils.exportWorldBook(book, entries);
        if (tempExportContent.isEmpty()) {
            Toast.makeText(this, "导出数据生成失败", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        String safeName = book.getName().replaceAll("[^a-zA-Z0-9\\u4e00-\\u9fa5]", "_");
        String fileName = "WorldBook_" + safeName + ".json";
        intent.putExtra(Intent.EXTRA_TITLE, fileName);
        startActivityForResult(intent, REQ_EXPORT_BOOK);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK || data == null) {
            return;
        }

        // 批量导入
        if (requestCode == REQ_BATCH_IMPORT) {
            int successCount = 0;
            if (data.getClipData() != null) {
                int count = data.getClipData().getItemCount();
                for (int i = 0; i < count; i++) {
                    Uri uri = data.getClipData().getItemAt(i).getUri();
                    if (handleSingleImportUri(uri)) successCount++;
                }
                Toast.makeText(this, "批量导入结束: 成功 " + successCount + " / " + count, Toast.LENGTH_LONG).show();
            } else if (data.getData() != null) {
                if (handleSingleImportUri(data.getData())) {
                    Toast.makeText(this, "导入成功", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "导入失败", Toast.LENGTH_SHORT).show();
                }
            }
            loadBooks(etSearch.getText().toString());
            return;
        }

        Uri uri = data.getData();
        if (uri == null) return;

        // 单个导出
        if (requestCode == REQ_EXPORT_BOOK) {
            boolean success = BackupUtils.writeTextToUri(this, uri, tempExportContent);
            if (success) Toast.makeText(this, "导出成功", Toast.LENGTH_SHORT).show();
            else Toast.makeText(this, "导出失败", Toast.LENGTH_SHORT).show();
        }
        // 单个导入
        else if (requestCode == REQ_IMPORT_BOOK) {
            if (handleSingleImportUri(uri)) {
                Toast.makeText(this, "导入成功", Toast.LENGTH_SHORT).show();
                loadBooks(etSearch.getText().toString());
            } else {
                Toast.makeText(this, "读取或解析失败", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private boolean handleSingleImportUri(Uri uri) {
        String json = BackupUtils.readTextFromUri(this, uri);
        if (json != null) {
            return handleImportJsonContent(json);
        }
        return false;
    }

    private boolean handleImportJsonContent(String json) {
        BackupUtils.WorldBookPackage pkg = BackupUtils.importWorldBook(json);
        if (pkg == null || pkg.book == null) {
            return false;
        }
        pkg.book.setGlobal(false); // 默认不开启全局
        int newBookId = dbHelper.createWorldBook(pkg.book.getName());
        if (pkg.entries != null) {
            for (WorldEntryBean entry : pkg.entries) {
                entry.setBookId(newBookId);
                dbHelper.addWorldEntry(entry);
            }
        }
        return true;
    }

    // ================= 基础逻辑：新建/重命名/复制 (已修复弹窗) =================

    private void showNameDialog(WorldBookBean book, boolean isCopy) {
        // 使用自定义的布局 dialog_simple_input.xml
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_simple_input, null);
        builder.setView(view);

        // 创建 Dialog 实例 (注意：这里不再使用 setPositiveButton 等原生按钮)
        AlertDialog dialog = builder.create();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        // 绑定控件
        TextView tvTitle = view.findViewById(R.id.tv_dialog_title);
        EditText etInput = view.findViewById(R.id.et_input);
        Button btnCancel = view.findViewById(R.id.btn_cancel);
        Button btnConfirm = view.findViewById(R.id.btn_confirm);

        // 设置标题和初始文本
        String titleStr = isCopy ? "复制世界书" : (book == null ? "新建世界书" : "重命名世界书");
        tvTitle.setText(titleStr);

        if (book != null) {
            etInput.setText(isCopy ? book.getName() + " (副本)" : book.getName());
        }

        // 按钮点击事件
        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnConfirm.setOnClickListener(v -> {
            String name = etInput.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, "名称不能为空", Toast.LENGTH_SHORT).show();
                return;
            }

            if (isCopy && book != null) {
                dbHelper.copyWorldBook(book.getId(), name);
                Toast.makeText(this, "已创建副本", Toast.LENGTH_SHORT).show();
            } else if (book == null) {
                dbHelper.createWorldBook(name);
            } else {
                book.setName(name);
                dbHelper.updateWorldBook(book);
            }
            loadBooks(etSearch.getText().toString());
            dialog.dismiss();
        });

        dialog.show();
    }

    // --- Adapter ---
    class BookAdapter extends RecyclerView.Adapter<BookAdapter.Holder> {
        List<WorldBookBean> list;

        BookAdapter(List<WorldBookBean> list) { this.list = list; }

        void setList(List<WorldBookBean> list) {
            this.list = list;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(WorldBookActivity.this).inflate(R.layout.item_world_book, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            WorldBookBean book = list.get(position);

            holder.tvName.setText(book.getName());
            int entryCount = dbHelper.getEntriesByBook(book.getId()).size();
            holder.tvCount.setText(entryCount + " 个词条");

            if (book.isGlobal()) {
                holder.tvGlobalTag.setVisibility(View.VISIBLE);
                holder.btnToggleGlobal.setText("取消全局");
                holder.btnToggleGlobal.setTextColor(Color.parseColor("#9E9E9E"));
            } else {
                holder.tvGlobalTag.setVisibility(View.GONE);
                holder.btnToggleGlobal.setText("设为全局");
                holder.btnToggleGlobal.setTextColor(Color.parseColor("#F44336"));
            }

            holder.btnToggleGlobal.setOnClickListener(v -> {
                boolean newState = !book.isGlobal();
                book.setGlobal(newState);
                dbHelper.updateWorldBook(book);
                String toastMsg = newState ? "已开启全局" : "已取消全局";
                Toast.makeText(WorldBookActivity.this, toastMsg, Toast.LENGTH_SHORT).show();
                notifyItemChanged(position);
            });

            holder.itemView.setOnClickListener(v -> {
                Intent intent = new Intent(WorldBookActivity.this, WorldEntryActivity.class);
                intent.putExtra(WorldEntryActivity.EXTRA_BOOK_ID, book.getId());
                intent.putExtra(WorldEntryActivity.EXTRA_BOOK_NAME, book.getName());
                startActivity(intent);
            });

            holder.itemView.setOnLongClickListener(v -> {
                new AlertDialog.Builder(WorldBookActivity.this)
                        .setTitle(book.getName())
                        .setItems(new String[]{"📤 导出 (JSON)", "📋 复制", "❌ 删除"}, (d, w) -> {
                            if (w == 0) performExport(book);
                            else if (w == 1) showNameDialog(book, true);
                            else if (w == 2) confirmDelete(book);
                        })
                        .show();
                return true;
            });

            holder.btnEdit.setOnClickListener(v -> showNameDialog(book, false));
            holder.btnCopy.setOnClickListener(v -> showNameDialog(book, true));
            holder.btnDelete.setOnClickListener(v -> confirmDelete(book));
        }

        private void confirmDelete(WorldBookBean book) {
            new AlertDialog.Builder(WorldBookActivity.this)
                    .setTitle("删除警告")
                    .setMessage("确定删除《" + book.getName() + "》吗？\n所有词条将丢失！")
                    .setPositiveButton("删除", (d, w) -> {
                        dbHelper.deleteWorldBook(book.getId());
                        loadBooks(etSearch.getText().toString());
                    })
                    .setNegativeButton("取消", null)
                    .show();
        }

        @Override
        public int getItemCount() { return list.size(); }

        class Holder extends RecyclerView.ViewHolder {
            TextView tvName, tvCount, tvGlobalTag;
            Button btnEdit, btnCopy, btnDelete, btnToggleGlobal;

            Holder(View v) {
                super(v);
                tvName = v.findViewById(R.id.tv_book_name);
                tvCount = v.findViewById(R.id.tv_entry_count);
                tvGlobalTag = v.findViewById(R.id.tv_global_tag);
                btnToggleGlobal = v.findViewById(R.id.btn_toggle_global);
                btnEdit = v.findViewById(R.id.btn_edit_name);
                btnCopy = v.findViewById(R.id.btn_copy);
                btnDelete = v.findViewById(R.id.btn_delete);
            }
        }
    }
}