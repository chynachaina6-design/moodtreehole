package com.example.moodtreehole;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.RadioButton;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * 设置页面 (Settings Activity)
 * <p>
 * 功能：
 * 1. 管理 API 接口配置 (增删改查)。
 * 2. 支持 DeepSeek / OpenAI 兼容接口配置。
 * 3. 支持 Google Gemini 原生接口配置。
 * 4. 提供模型预设 (DeepSeek-R1, V3, Gemini 1.5 等) 快速填充。
 * 5. 集成连接测试功能。
 */
public class SettingsActivity extends AppCompatActivity {

    private DatabaseHelper dbHelper;
    private RecyclerView recyclerApiList;
    private ApiListAdapter adapter;
    private View layoutEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        dbHelper = new DatabaseHelper(this);

        initViews();
        loadApiList();
    }

    private void initViews() {
        ImageButton btnBack = findViewById(R.id.btn_back);
        recyclerApiList = findViewById(R.id.recycler_api_list);
        MaterialButton btnAddApi = findViewById(R.id.btn_add_api);
        layoutEmpty = findViewById(R.id.layout_empty_api);

        btnBack.setOnClickListener(v -> finish());
        btnAddApi.setOnClickListener(v -> showEditApiDialog(null));

        recyclerApiList.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ApiListAdapter(new ArrayList<>());
        recyclerApiList.setAdapter(adapter);
    }

    private void loadApiList() {
        List<ApiConfigBean> list = dbHelper.getAllApiConfigs();
        adapter.setList(list);

        if (list.isEmpty()) {
            layoutEmpty.setVisibility(View.VISIBLE);
            recyclerApiList.setVisibility(View.GONE);
        } else {
            layoutEmpty.setVisibility(View.GONE);
            recyclerApiList.setVisibility(View.VISIBLE);
        }
    }

    /**
     * 显示编辑/新建 API 的弹窗
     */
    private void showEditApiDialog(ApiConfigBean existingConfig) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_edit_api, null);
        builder.setView(view);
        AlertDialog dialog = builder.create();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        // --- 绑定控件 ---
        Spinner spinnerType = view.findViewById(R.id.spinner_api_type);
        Spinner spinnerPreset = view.findViewById(R.id.spinner_model_preset); // 新增：模型预设
        TextInputEditText etName = view.findViewById(R.id.et_api_name);
        TextInputEditText etUrl = view.findViewById(R.id.et_api_url);
        TextInputEditText etKey = view.findViewById(R.id.et_api_key);
        TextInputEditText etModel = view.findViewById(R.id.et_api_model);
        TextInputLayout layoutUrl = view.findViewById(R.id.layout_url_wrapper);

        MaterialButton btnTest = view.findViewById(R.id.btn_test_connection);
        TextView tvTestResult = view.findViewById(R.id.tv_test_result);
        View btnCancel = view.findViewById(R.id.btn_cancel);
        View btnSave = view.findViewById(R.id.btn_save);

        // --- 1. 配置接口类型下拉框 ---
        String[] types = {"DeepSeek / OpenAI 兼容", "Google Gemini (Native)"};
        ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, types);
        typeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerType.setAdapter(typeAdapter);

        // --- 2. 配置模型预设下拉框 ---
        // 包含 "自定义" 和常用热门模型
        String[] presets = {
                "自定义 (Custom)",
                "DeepSeek-V3 (推荐)",
                "DeepSeek-R1 (推理模型)",
                "Gemini 1.5 Pro",
                "Gemini 1.5 Flash",
                "GPT-4o",
                "GPT-3.5 Turbo"
        };
        ArrayAdapter<String> presetAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, presets);
        presetAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerPreset.setAdapter(presetAdapter);

        // --- 3. 联动逻辑 ---

        // 类型选择联动：Gemini 原生不需要 URL
        spinnerType.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == 1) { // Gemini Native
                    layoutUrl.setVisibility(View.GONE);
                } else { // OpenAI Compatible
                    layoutUrl.setVisibility(View.VISIBLE);
                    // 如果 URL 为空，且没有选中特定预设，给个默认 DeepSeek 地址
                    if (etUrl.getText().toString().isEmpty()) {
                        etUrl.setText("https://api.deepseek.com");
                    }
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        // 预设选择联动：自动填充 Model Name 和 URL (如果是 DeepSeek)
        spinnerPreset.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == 0) return; // 自定义，不改动

                String selected = presets[position];
                if (selected.contains("DeepSeek-V3")) {
                    etModel.setText("deepseek-chat");
                    spinnerType.setSelection(0); // OpenAI
                    if (etUrl.getText().toString().isEmpty()) etUrl.setText("https://api.deepseek.com");
                } else if (selected.contains("DeepSeek-R1")) {
                    etModel.setText("deepseek-reasoner");
                    spinnerType.setSelection(0); // OpenAI
                    if (etUrl.getText().toString().isEmpty()) etUrl.setText("https://api.deepseek.com");
                } else if (selected.contains("Gemini 1.5 Pro")) {
                    etModel.setText("gemini-1.5-pro");
                    spinnerType.setSelection(1); // Gemini Native
                } else if (selected.contains("Gemini 1.5 Flash")) {
                    etModel.setText("gemini-1.5-flash");
                    spinnerType.setSelection(1); // Gemini Native
                } else if (selected.contains("GPT-4o")) {
                    etModel.setText("gpt-4o");
                    spinnerType.setSelection(0); // OpenAI
                } else if (selected.contains("GPT-3.5")) {
                    etModel.setText("gpt-3.5-turbo");
                    spinnerType.setSelection(0); // OpenAI
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        // --- 4. 数据回填 (编辑模式) ---
        if (existingConfig != null) {
            etName.setText(existingConfig.getName());
            etUrl.setText(existingConfig.getApiUrl());
            etKey.setText(existingConfig.getApiKey());
            etModel.setText(existingConfig.getModelName());
            spinnerType.setSelection(existingConfig.getType() == ApiConfigBean.TYPE_GEMINI_NATIVE ? 1 : 0);
            // 预设保持在"自定义"，防止覆盖用户的修改
            spinnerPreset.setSelection(0);
        } else {
            // 新建模式默认值
            etName.setText("DeepSeek API");
            etModel.setText("deepseek-chat");
            etUrl.setText("https://api.deepseek.com");
            spinnerPreset.setSelection(1); // 默认选 DeepSeek-V3
        }

        // --- 5. 测试连接按钮 ---
        btnTest.setOnClickListener(v -> {
            String key = etKey.getText().toString().trim();
            if (key.isEmpty()) {
                tvTestResult.setText("⚠️ 请先输入 API Key");
                return;
            }

            btnTest.setEnabled(false);
            btnTest.setText("Testing...");
            tvTestResult.setText("正在连接...");
            tvTestResult.setTextColor(0xFF888888);

            // 构造临时对象进行测试
            int type = spinnerType.getSelectedItemPosition() == 1 ? ApiConfigBean.TYPE_GEMINI_NATIVE : ApiConfigBean.TYPE_OPENAI_COMPATIBLE;
            ApiConfigBean temp = new ApiConfigBean("Test", type, etUrl.getText().toString(), key, etModel.getText().toString());

            AIAnalysisUtils.testConnection(temp, new AIAnalysisUtils.TestCallback() {
                @Override
                public void onSuccess(String msg) {
                    btnTest.setEnabled(true);
                    btnTest.setText("测试连接");
                    // 显示具体的成功信息 (延迟 + 回复)
                    tvTestResult.setText("✅ " + msg);
                    tvTestResult.setTextColor(0xFF4CAF50);
                }

                @Override
                public void onFailure(String error) {
                    btnTest.setEnabled(true);
                    btnTest.setText("测试连接");
                    tvTestResult.setText("❌ " + error);
                    tvTestResult.setTextColor(0xFFF44336);
                }
            });
        });

        // --- 6. 保存与取消 ---
        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String key = etKey.getText().toString().trim();
            String model = etModel.getText().toString().trim();

            if (name.isEmpty() || key.isEmpty()) {
                Toast.makeText(this, "名称和 API Key 不能为空", Toast.LENGTH_SHORT).show();
                return;
            }

            int type = spinnerType.getSelectedItemPosition() == 1 ? ApiConfigBean.TYPE_GEMINI_NATIVE : ApiConfigBean.TYPE_OPENAI_COMPATIBLE;
            String url = etUrl.getText().toString().trim();

            if (existingConfig == null) {
                // 新建
                ApiConfigBean newConfig = new ApiConfigBean(name, type, url, key, model);
                dbHelper.addApiConfig(newConfig);
                // 如果是唯一的配置，自动选中
                if (dbHelper.getAllApiConfigs().size() == 1) {
                    dbHelper.setSelectedApi(dbHelper.getAllApiConfigs().get(0).getId());
                }
            } else {
                // 更新
                existingConfig.setName(name);
                existingConfig.setType(type);
                existingConfig.setApiUrl(url);
                existingConfig.setApiKey(key);
                existingConfig.setModelName(model);
                dbHelper.updateApiConfig(existingConfig);
            }
            loadApiList();
            dialog.dismiss();
            Toast.makeText(this, "已保存配置", Toast.LENGTH_SHORT).show();
        });

        dialog.show();
    }

    // --- Adapter ---
    class ApiListAdapter extends RecyclerView.Adapter<ApiListAdapter.Holder> {
        List<ApiConfigBean> list;

        ApiListAdapter(List<ApiConfigBean> list) { this.list = list; }

        void setList(List<ApiConfigBean> list) {
            this.list = list;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(SettingsActivity.this).inflate(R.layout.item_api_config, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            ApiConfigBean item = list.get(position);

            holder.tvName.setText(item.getName());
            holder.tvModel.setText(item.getModelName());
            holder.rbSelected.setChecked(item.isSelected());

            // 动态设置类型标签样式
            if (item.getType() == ApiConfigBean.TYPE_GEMINI_NATIVE) {
                holder.tvType.setText("Gemini");
                // 建议在 colors.xml 或 drawable 中定义 bg_tag_gemini, 这里简单设置背景色
                holder.tvType.setBackgroundColor(0xFFE1F5FE); // Light Blue
                holder.tvType.setTextColor(0xFF0288D1);
                holder.tvUrl.setText("Google Native Interface");
            } else {
                holder.tvType.setText("OpenAI");
                holder.tvType.setBackgroundColor(0xFFE8F5E9); // Light Green
                holder.tvType.setTextColor(0xFF2E7D32);
                holder.tvUrl.setText(item.getApiUrl());
            }

            // 点击整个条目切换选中
            holder.itemView.setOnClickListener(v -> {
                dbHelper.setSelectedApi(item.getId());
                loadApiList();
                Toast.makeText(SettingsActivity.this, "已切换为: " + item.getName(), Toast.LENGTH_SHORT).show();
            });

            // 编辑
            holder.btnEdit.setOnClickListener(v -> showEditApiDialog(item));

            // 删除
            holder.btnDelete.setOnClickListener(v -> {
                if (item.isSelected()) {
                    Toast.makeText(SettingsActivity.this, "无法删除正在使用的接口，请先切换", Toast.LENGTH_SHORT).show();
                    return;
                }
                new AlertDialog.Builder(SettingsActivity.this)
                        .setTitle("删除配置")
                        .setMessage("确定删除 \"" + item.getName() + "\" 吗？")
                        .setPositiveButton("删除", (d, w) -> {
                            dbHelper.deleteApiConfig(item.getId());
                            loadApiList();
                        })
                        .setNegativeButton("取消", null)
                        .show();
            });
        }

        @Override
        public int getItemCount() { return list.size(); }

        class Holder extends RecyclerView.ViewHolder {
            RadioButton rbSelected;
            TextView tvName, tvType, tvUrl, tvModel;
            View btnEdit, btnDelete;

            Holder(View v) {
                super(v);
                rbSelected = v.findViewById(R.id.rb_selected);
                tvName = v.findViewById(R.id.tv_api_name);
                tvType = v.findViewById(R.id.tv_api_type);
                tvUrl = v.findViewById(R.id.tv_api_url);
                tvModel = v.findViewById(R.id.tv_api_model);
                btnEdit = v.findViewById(R.id.btn_edit);
                btnDelete = v.findViewById(R.id.btn_delete);
            }
        }
    }
}