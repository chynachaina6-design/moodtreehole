package com.example.moodtreehole;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.List;

/**
 * 词条管理页 (World Entry Management) - 最终完整版
 * <p>
 * 核心升级：
 * 1. UI 适配新的三明治结构，在下拉菜单中增加 [Pos 5: Suffix] 选项。
 * 2. 优化列表项的 Badge 显示，支持所有 6 种层级颜色区分。
 * 3. 完美支持深度(Depth)参数的录入与回显。
 */
public class WorldEntryActivity extends AppCompatActivity {

    public static final String EXTRA_BOOK_ID = "book_id";
    public static final String EXTRA_BOOK_NAME = "book_name";

    private int bookId;
    private String bookName;
    private DatabaseHelper dbHelper;
    private List<WorldEntryBean> allEntries = new ArrayList<>();
    private EntryAdapter adapter;
    private EditText etSearch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_world_entry);

        bookId = getIntent().getIntExtra(EXTRA_BOOK_ID, -1);
        bookName = getIntent().getStringExtra(EXTRA_BOOK_NAME);
        if (bookId == -1) {
            finish();
            return;
        }

        dbHelper = new DatabaseHelper(this);
        initViews();
        loadData();
    }

    private void initViews() {
        ImageButton btnBack = findViewById(R.id.btn_back);
        TextView tvTitle = findViewById(R.id.tv_title);
        TextView tvSubtitle = findViewById(R.id.tv_subtitle);
        etSearch = findViewById(R.id.et_search_entry);
        RecyclerView recyclerEntries = findViewById(R.id.recycler_entries);
        FloatingActionButton fabAdd = findViewById(R.id.fab_add_entry);

        tvTitle.setText(bookName);
        tvSubtitle.setText("词条管理 (ID: " + bookId + ")");

        btnBack.setOnClickListener(v -> finish());
        fabAdd.setOnClickListener(v -> showEditDialog(null));

        recyclerEntries.setLayoutManager(new LinearLayoutManager(this));
        adapter = new EntryAdapter();
        recyclerEntries.setAdapter(adapter);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                filterList(s.toString());
            }
        });
    }

    private void loadData() {
        allEntries = dbHelper.getEntriesByBook(bookId);
        filterList(etSearch.getText().toString());
    }

    private void filterList(String keyword) {
        if (keyword == null || keyword.isEmpty()) {
            adapter.setList(allEntries);
            return;
        }
        List<WorldEntryBean> filtered = new ArrayList<>();
        String k = keyword.toLowerCase();
        for (WorldEntryBean entry : allEntries) {
            boolean matchKey = entry.getKeys() != null && entry.getKeys().toLowerCase().contains(k);
            boolean matchContent = entry.getContent() != null && entry.getContent().toLowerCase().contains(k);
            if (matchKey || matchContent) {
                filtered.add(entry);
            }
        }
        adapter.setList(filtered);
    }

    private void showEditDialog(WorldEntryBean existing) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_edit_entry, null);
        builder.setView(view);
        AlertDialog dialog = builder.create();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        // --- 绑定控件 ---
        EditText etKeys = view.findViewById(R.id.et_keys);
        EditText etContent = view.findViewById(R.id.et_content);
        Spinner spinnerPos = view.findViewById(R.id.spinner_position);

        // 深度控制容器
        LinearLayout layoutDepth = view.findViewById(R.id.layout_depth_container);
        EditText etDepth = view.findViewById(R.id.et_depth);
        EditText etOrder = view.findViewById(R.id.et_order);

        View btnSave = view.findViewById(R.id.btn_save);
        View btnCancel = view.findViewById(R.id.btn_cancel);

        // --- 配置位置下拉框 (完整 6 层结构) ---
        // 对应 WorldEntryBean 中的常量 0-5
        String[] positions = {
                "0: System 头部 (Top/Head)",       // Pos 0
                "1: 角色设定后 (Top/Trait)",        // Pos 1
                "2: 示例/历史前 (Mid/Info)",        // Pos 2
                "3: 示例/历史后 (Mid/Rule)",        // Pos 3
                "4: @D 深度插入 (Inject/History)",  // Pos 4 (用于 D0 夹心)
                "5: 回复锚点 (Bottom/Suffix)"       // Pos 5 (用户消息之后)
        };
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, positions);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerPos.setAdapter(spinnerAdapter);

        // --- 联动逻辑：只有选 @D (index 4) 才显示深度输入框 ---
        spinnerPos.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                // 如果选择了 Pos 4: Depth
                if (position == 4) {
                    layoutDepth.setVisibility(View.VISIBLE);
                } else {
                    layoutDepth.setVisibility(View.GONE);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        // --- 回填数据 ---
        if (existing != null) {
            etKeys.setText(existing.getKeys());
            etContent.setText(existing.getContent());
            etOrder.setText(String.valueOf(existing.getOrderIndex()));

            int pos = existing.getPosition();
            if (pos >= 0 && pos < positions.length) {
                spinnerPos.setSelection(pos);
            }

            // 如果是深度位置，回填深度
            if (pos == 4) {
                etDepth.setText(String.valueOf(existing.getDepth()));
                layoutDepth.setVisibility(View.VISIBLE);
            } else {
                etDepth.setText("0"); // 默认深度0 (即 D0)
                layoutDepth.setVisibility(View.GONE);
            }
        } else {
            // 新建默认值
            etOrder.setText("0");
            etDepth.setText("0"); // 默认推荐 0 (插在最新消息前)
            layoutDepth.setVisibility(View.GONE);
        }

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            String content = etContent.getText().toString().trim();
            if (content.isEmpty()) {
                Toast.makeText(this, "内容不能为空", Toast.LENGTH_SHORT).show();
                return;
            }
            String keys = etKeys.getText().toString().trim();
            int pos = spinnerPos.getSelectedItemPosition();

            int depth = 0;
            try { depth = Integer.parseInt(etDepth.getText().toString().trim()); } catch (Exception e) {}

            int order = 0;
            try { order = Integer.parseInt(etOrder.getText().toString().trim()); } catch (Exception e) {}

            if (existing == null) {
                // 默认 enabled = true
                WorldEntryBean newEntry = new WorldEntryBean(bookId, keys, content, pos, depth, order);
                dbHelper.addWorldEntry(newEntry);
            } else {
                existing.setKeys(keys);
                existing.setContent(content);
                existing.setPosition(pos);
                existing.setDepth(depth);
                existing.setOrderIndex(order);
                dbHelper.updateWorldEntry(existing);
            }
            loadData();
            dialog.dismiss();
        });

        dialog.show();
    }

    // --- Adapter ---
    class EntryAdapter extends RecyclerView.Adapter<EntryAdapter.Holder> {
        List<WorldEntryBean> list = new ArrayList<>();

        void setList(List<WorldEntryBean> list) {
            this.list = list;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(WorldEntryActivity.this).inflate(R.layout.item_world_entry, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            WorldEntryBean item = list.get(position);

            holder.tvContent.setText(item.getContent());
            holder.tvOrder.setText("权重: " + item.getOrderIndex());

            // 触发词样式
            if (item.getKeys() == null || item.getKeys().isEmpty()) {
                holder.tvKeys.setText("🚀 常驻生效 (Always Active)");
                holder.tvKeys.setTextColor(0xFF009688); // Teal
            } else {
                holder.tvKeys.setText("🔑 触发词: " + item.getKeys());
                holder.tvKeys.setTextColor(0xFF555555);
            }

            // 位置徽章样式 (适配所有 6 层)
            String badgeText;
            int badgeColor;
            switch (item.getPosition()) {
                case 0: badgeText = "Top: Head(0)"; badgeColor = 0xFF2196F3; break; // Blue
                case 1: badgeText = "Top: Trait(1)"; badgeColor = 0xFF3F51B5; break; // Indigo
                case 2: badgeText = "Mid: Info(2)"; badgeColor = 0xFF9C27B0; break; // Purple
                case 3: badgeText = "Mid: Rule(3)"; badgeColor = 0xFF673AB7; break; // Deep Purple
                case 4: badgeText = "@D Depth:" + item.getDepth(); badgeColor = 0xFFFF5722; break; // Deep Orange
                case 5: badgeText = "Bot: Suffix(5)"; badgeColor = 0xFF263238; break; // Blue Grey (Dark)
                default: badgeText = "Unknown"; badgeColor = 0xFF9E9E9E; break;
            }
            holder.tvBadge.setText(badgeText);
            holder.tvBadge.setBackgroundColor(badgeColor);

            holder.cbEnable.setChecked(item.isEnabled());
            holder.cbEnable.setOnClickListener(v -> {
                item.setEnabled(holder.cbEnable.isChecked());
                dbHelper.updateWorldEntry(item);
            });

            holder.btnEdit.setOnClickListener(v -> showEditDialog(item));

            holder.btnDelete.setOnClickListener(v -> {
                new AlertDialog.Builder(WorldEntryActivity.this)
                        .setTitle("删除词条")
                        .setMessage("确定删除该词条吗？")
                        .setPositiveButton("删除", (d, w) -> {
                            dbHelper.deleteWorldEntry(item.getId());
                            loadData();
                        })
                        .setNegativeButton("取消", null)
                        .show();
            });
        }

        @Override
        public int getItemCount() { return list.size(); }

        class Holder extends RecyclerView.ViewHolder {
            TextView tvBadge, tvKeys, tvContent, tvOrder;
            View btnEdit, btnDelete;
            CheckBox cbEnable;

            Holder(View v) {
                super(v);
                tvBadge = v.findViewById(R.id.tv_position_badge);
                tvKeys = v.findViewById(R.id.tv_keys);
                tvContent = v.findViewById(R.id.tv_content_preview);
                tvOrder = v.findViewById(R.id.tv_order_info);
                cbEnable = v.findViewById(R.id.cb_enable);
                btnEdit = v.findViewById(R.id.btn_edit_entry);
                btnDelete = v.findViewById(R.id.btn_delete_entry);
            }
        }
    }
}