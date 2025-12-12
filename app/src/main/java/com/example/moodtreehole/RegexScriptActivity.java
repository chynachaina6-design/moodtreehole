package com.example.moodtreehole;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 正则脚本管理页面 (最终完整版)
 * <p>
 * 核心升级：
 * 1. [修复] 实时测试 (Live Test) 按钮现在完美支持 /pattern/flags (如 /abc/s) 语法，与实际聊天效果一致。
 * 2. [保留] 完整的批量导入/导出功能。
 * 3. [保留] 完整的 CRUD 和 作用域/深度 控制。
 */
public class RegexScriptActivity extends AppCompatActivity {

    public static final String EXTRA_CHAR_ID = "extra_char_id";

    // SAF 请求码
    private static final int REQ_EXPORT_JSON = 401;
    private static final int REQ_IMPORT_JSON = 402; // 单个
    private static final int REQ_BATCH_IMPORT = 403; // 批量

    // 当前操作的角色ID (-1 表示从主页进入的全局模式)
    private int currentCharId = -1;

    private DatabaseHelper dbHelper;
    private RecyclerView recyclerRegex;
    private RegexAdapter adapter;
    private EditText etSearch;
    private View layoutEmpty;
    private TextView tvSubtitle;

    // 数据源
    private List<RegexScriptBean> allScripts = new ArrayList<>();

    // 导出时暂存的内容
    private String tempExportContent = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_regex_script);

        // 获取传入的角色ID
        currentCharId = getIntent().getIntExtra(EXTRA_CHAR_ID, -1);
        dbHelper = new DatabaseHelper(this);

        initViews();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadData();
    }

    private void initViews() {
        ImageButton btnBack = findViewById(R.id.btn_back);
        etSearch = findViewById(R.id.et_search);
        recyclerRegex = findViewById(R.id.recycler_regex);
        layoutEmpty = findViewById(R.id.layout_empty);
        FloatingActionButton fabAdd = findViewById(R.id.fab_add);
        tvSubtitle = findViewById(R.id.tv_subtitle);

        // 尝试获取XML中可能存在的导出按钮
        View btnExport = findViewById(R.id.btn_export);
        if (btnExport != null) {
            btnExport.setOnClickListener(v -> performExport());
        }

        // 设置副标题
        if (currentCharId != -1) {
            tvSubtitle.setText("当前模式: 角色专属 + 全局脚本");
            tvSubtitle.setTextColor(0xFF2E7D32); // Green
        } else {
            tvSubtitle.setText("当前模式: 全局脚本管理");
            tvSubtitle.setTextColor(0xFFEF6C00); // Orange
        }

        btnBack.setOnClickListener(v -> finish());

        // 点击 FAB 弹出菜单
        fabAdd.setOnClickListener(v -> showAddMenuDialog());

        // 初始化列表
        recyclerRegex.setLayoutManager(new LinearLayoutManager(this));

        adapter = new RegexAdapter(this, new ArrayList<>(), new RegexAdapter.OnActionListener() {
            @Override
            public void onEdit(RegexScriptBean script) {
                showEditDialog(script);
            }

            @Override
            public void onDelete(RegexScriptBean script) {
                new AlertDialog.Builder(RegexScriptActivity.this)
                        .setTitle("删除脚本")
                        .setMessage("确定删除 \"" + script.getName() + "\" 吗？")
                        .setPositiveButton("删除", (d, w) -> {
                            dbHelper.deleteRegexScript(script.getId());
                            loadData(); // 刷新列表
                        })
                        .setNegativeButton("取消", null)
                        .show();
            }

            @Override
            public void onToggle(RegexScriptBean script, boolean isEnabled) {
                script.setEnabled(isEnabled);
                dbHelper.updateRegexScript(script);
            }
        });
        recyclerRegex.setAdapter(adapter);

        // 搜索框监听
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
        // 获取当前角色相关的所有脚本 (全局 + 角色专属)
        allScripts = dbHelper.getRegexScripts(currentCharId);
        filterList(etSearch.getText().toString());
    }

    private void filterList(String keyword) {
        if (keyword == null || keyword.isEmpty()) {
            updateListUI(allScripts);
            return;
        }
        List<RegexScriptBean> filtered = new ArrayList<>();
        String k = keyword.toLowerCase();
        for (RegexScriptBean item : allScripts) {
            if (item.getName().toLowerCase().contains(k) || item.getPattern().contains(k)) {
                filtered.add(item);
            }
        }
        updateListUI(filtered);
    }

    private void updateListUI(List<RegexScriptBean> list) {
        adapter.setList(list);
        if (list.isEmpty()) {
            layoutEmpty.setVisibility(View.VISIBLE);
            recyclerRegex.setVisibility(View.GONE);
        } else {
            layoutEmpty.setVisibility(View.GONE);
            recyclerRegex.setVisibility(View.VISIBLE);
        }
    }

    // ================= 导入导出逻辑 (含批量) =================

    private void showAddMenuDialog() {
        String[] options = {"📝 新建空白脚本", "📂 从文件导入 JSON (单个)", "📦 批量导入 (多选 JSON)", "📤 导出当前列表"};
        new AlertDialog.Builder(this)
                .setTitle("脚本操作")
                .setItems(options, (d, which) -> {
                    switch (which) {
                        case 0: showEditDialog(null); break;
                        case 1: performImport(false); break;
                        case 2: performImport(true); break;
                        case 3: performExport(); break;
                    }
                })
                .show();
    }

    private void performExport() {
        if (allScripts.isEmpty()) {
            Toast.makeText(this, "当前列表为空，无法导出", Toast.LENGTH_SHORT).show();
            return;
        }
        tempExportContent = BackupUtils.exportRegexScripts(allScripts);
        if (tempExportContent.isEmpty()) {
            Toast.makeText(this, "生成导出数据失败", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        String prefix = (currentCharId == -1) ? "Global" : "Char";
        String fileName = "Regex_" + prefix + "_" + System.currentTimeMillis() + ".json";
        intent.putExtra(Intent.EXTRA_TITLE, fileName);
        startActivityForResult(intent, REQ_EXPORT_JSON);
    }

    private void performImport(boolean isBatch) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        if (isBatch) {
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        }
        intent.setType("application/json");
        startActivityForResult(intent, isBatch ? REQ_BATCH_IMPORT : REQ_IMPORT_JSON);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK || data == null) return;

        Uri uri = data.getData();

        if (requestCode == REQ_EXPORT_JSON && uri != null) {
            boolean success = BackupUtils.writeTextToUri(this, uri, tempExportContent);
            if (success) Toast.makeText(this, "导出成功", Toast.LENGTH_SHORT).show();
            else Toast.makeText(this, "导出失败", Toast.LENGTH_SHORT).show();
            return;
        }

        // 批量/单个导入逻辑
        if (requestCode == REQ_BATCH_IMPORT || requestCode == REQ_IMPORT_JSON) {
            List<RegexScriptBean> bufferList = new ArrayList<>();
            // ClipData 多选情况
            if (data.getClipData() != null) {
                int count = data.getClipData().getItemCount();
                for (int i = 0; i < count; i++) {
                    Uri u = data.getClipData().getItemAt(i).getUri();
                    String json = BackupUtils.readTextFromUri(this, u);
                    if (json != null) bufferList.addAll(BackupUtils.importRegexScripts(json, -1));
                }
            }
            // 单选 Fallback
            else if (data.getData() != null) {
                String json = BackupUtils.readTextFromUri(this, data.getData());
                if (json != null) bufferList.addAll(BackupUtils.importRegexScripts(json, -1));
            }

            if (bufferList.isEmpty()) {
                Toast.makeText(this, "未能解析到有效脚本", Toast.LENGTH_SHORT).show();
            } else {
                showBatchImportTargetDialog(bufferList);
            }
        }
    }

    private void showBatchImportTargetDialog(List<RegexScriptBean> scripts) {
        List<String> options = new ArrayList<>();
        options.add("🌍 导入为全局脚本 (所有角色生效)");
        if (currentCharId != -1) {
            options.add("👤 导入为当前角色专属脚本");
        }

        new AlertDialog.Builder(this)
                .setTitle("导入 " + scripts.size() + " 条脚本到...")
                .setItems(options.toArray(new String[0]), (d, which) -> {
                    int targetId = -1;
                    if (which == 1 && currentCharId != -1) {
                        targetId = currentCharId;
                    }
                    int count = 0;
                    for (RegexScriptBean bean : scripts) {
                        bean.setCharacterId(targetId);
                        dbHelper.addRegexScript(bean);
                        count++;
                    }
                    Toast.makeText(this, "成功导入 " + count + " 条脚本", Toast.LENGTH_SHORT).show();
                    loadData();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ================= 编辑弹窗逻辑 (测试功能修复) =================

    private void showEditDialog(RegexScriptBean existing) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_edit_regex, null);
        builder.setView(view);
        AlertDialog dialog = builder.create();
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        // 绑定控件
        EditText etName = view.findViewById(R.id.et_name);
        EditText etPattern = view.findViewById(R.id.et_pattern);
        EditText etReplace = view.findViewById(R.id.et_replacement);
        EditText etOrder = view.findViewById(R.id.et_order);
        EditText etMinDepth = view.findViewById(R.id.et_min_depth);
        EditText etMaxDepth = view.findViewById(R.id.et_max_depth);

        CheckBox cbRunUser = view.findViewById(R.id.cb_scope_input);
        CheckBox cbRunAI = view.findViewById(R.id.cb_scope_ai);
        CheckBox cbRunDisplay = view.findViewById(R.id.cb_scope_display);
        CheckBox cbRunPrompt = view.findViewById(R.id.cb_scope_prompt);

        RadioGroup rgOwner = view.findViewById(R.id.rg_ownership);
        RadioButton rbGlobal = view.findViewById(R.id.rb_global);
        RadioButton rbCharacter = view.findViewById(R.id.rb_character);

        // 测试区域
        EditText etTestInput = view.findViewById(R.id.et_test_input);
        Button btnRunTest = view.findViewById(R.id.btn_run_test);
        TextView tvTestResult = view.findViewById(R.id.tv_test_result);

        Button btnSave = view.findViewById(R.id.btn_save);
        Button btnCancel = view.findViewById(R.id.btn_cancel);

        // 初始化状态
        if (currentCharId == -1) {
            rbCharacter.setEnabled(false);
            rbCharacter.setText("仅角色 (需从聊天页进入)");
            rbGlobal.setChecked(true);
        } else {
            if (existing == null) rbCharacter.setChecked(true);
        }

        if (existing != null) {
            etName.setText(existing.getName());
            etPattern.setText(existing.getPattern());
            etReplace.setText(existing.getReplacement());
            etOrder.setText(String.valueOf(existing.getOrderIndex()));
            etMinDepth.setText(String.valueOf(existing.getMinDepth()));
            if (existing.getMaxDepth() == -1) etMaxDepth.setText("");
            else etMaxDepth.setText(String.valueOf(existing.getMaxDepth()));

            cbRunUser.setChecked(existing.isRunOnUser());
            cbRunAI.setChecked(existing.isRunOnAI());
            cbRunDisplay.setChecked(existing.isRunOnDisplay());
            cbRunPrompt.setChecked(existing.isRunOnPrompt());

            if (existing.getCharacterId() == -1) rbGlobal.setChecked(true);
            else rbCharacter.setChecked(true);
        } else {
            etMinDepth.setText("0");
            etMaxDepth.setText("");
            cbRunAI.setChecked(true);
            cbRunDisplay.setChecked(true);
            cbRunPrompt.setChecked(true);
            etOrder.setText("0");
        }

        // --- 测试按钮逻辑 (核心修复) ---
        btnRunTest.setOnClickListener(v -> {
            String pStr = etPattern.getText().toString();
            String rStr = etReplace.getText().toString();
            String iStr = etTestInput.getText().toString();

            if (pStr.isEmpty()) {
                tvTestResult.setText("❌ 正则表达式不能为空");
                return;
            }
            try {
                // [修复] 使用与 RegexManager 一致的智能解析逻辑
                // 如果是 /abc/flags 格式，自动解析；否则默认开启 DOTALL
                Pattern p = parsePatternCompatible(pStr);
                Matcher m = p.matcher(iStr);
                String result = m.replaceAll(rStr == null ? "" : rStr);

                if (result.isEmpty() && !iStr.isEmpty()) tvTestResult.setText("(结果为空字符串)");
                else if (result.equals(iStr)) tvTestResult.setText("(无变化 / 未匹配)");
                else tvTestResult.setText(result);

                tvTestResult.setTextColor(0xFF4CAF50); // Green
            } catch (Exception e) {
                tvTestResult.setText("❌ 语法错误: " + e.getMessage());
                tvTestResult.setTextColor(0xFFF44336); // Red
            }
        });

        // 保存按钮
        btnSave.setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            String pattern = etPattern.getText().toString();
            if (name.isEmpty() || pattern.isEmpty()) {
                Toast.makeText(this, "名称和正则不能为空", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!cbRunUser.isChecked() && !cbRunAI.isChecked()) {
                Toast.makeText(this, "至少选择一种目标(User/AI)", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!cbRunDisplay.isChecked() && !cbRunPrompt.isChecked()) {
                Toast.makeText(this, "至少选择一种场景(Display/Prompt)", Toast.LENGTH_SHORT).show();
                return;
            }

            String replacement = etReplace.getText().toString();
            int order = 0;
            try { order = Integer.parseInt(etOrder.getText().toString().trim()); } catch (Exception e) {}
            int minDepth = 0;
            try { minDepth = Integer.parseInt(etMinDepth.getText().toString().trim()); } catch (Exception e) {}
            int maxDepth = -1;
            String maxStr = etMaxDepth.getText().toString().trim();
            if (!maxStr.isEmpty()) try { maxDepth = Integer.parseInt(maxStr); } catch (Exception e) {}

            int targetCharId = -1;
            if (rbCharacter.isChecked()) {
                if (currentCharId != -1) targetCharId = currentCharId;
            }

            if (existing == null) {
                RegexScriptBean newScript = new RegexScriptBean(
                        0, name, pattern, replacement, targetCharId,
                        cbRunUser.isChecked(), cbRunAI.isChecked(),
                        cbRunDisplay.isChecked(), cbRunPrompt.isChecked(),
                        order, true, minDepth, maxDepth
                );
                dbHelper.addRegexScript(newScript);
            } else {
                existing.setName(name);
                existing.setPattern(pattern);
                existing.setReplacement(replacement);
                existing.setCharacterId(targetCharId);
                existing.setRunOnUser(cbRunUser.isChecked());
                existing.setRunOnAI(cbRunAI.isChecked());
                existing.setRunOnDisplay(cbRunDisplay.isChecked());
                existing.setRunOnPrompt(cbRunPrompt.isChecked());
                existing.setOrderIndex(order);
                existing.setMinDepth(minDepth);
                existing.setMaxDepth(maxDepth);
                dbHelper.updateRegexScript(existing);
            }
            loadData();
            dialog.dismiss();
            Toast.makeText(this, "保存成功", Toast.LENGTH_SHORT).show();
        });

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    /**
     * 本地实现的正则智能解析器 (与 RegexManager 逻辑保持一致)
     * 解决 /pattern/s 无法在测试按钮中生效的问题
     */
    private Pattern parsePatternCompatible(String rawPattern) {
        if (rawPattern == null) return Pattern.compile("");

        String patternStr = rawPattern.trim();
        int flags = 0;
        boolean isUniversalFormat = false;

        // 检测 /.../flags 格式
        if (patternStr.startsWith("/") && patternStr.length() > 2) {
            int lastSlashIndex = patternStr.lastIndexOf('/');
            if (lastSlashIndex > 0) {
                isUniversalFormat = true;
                String body = patternStr.substring(1, lastSlashIndex);
                String flagsStr = patternStr.substring(lastSlashIndex + 1);

                if (flagsStr.contains("i")) flags |= Pattern.CASE_INSENSITIVE;
                if (flagsStr.contains("s")) flags |= Pattern.DOTALL;
                if (flagsStr.contains("m")) flags |= Pattern.MULTILINE;
                if (flagsStr.contains("x")) flags |= Pattern.COMMENTS;
                if (flagsStr.contains("u")) flags |= Pattern.UNICODE_CASE;
                if (flagsStr.contains("d")) flags |= Pattern.UNIX_LINES;

                patternStr = body;
            }
        }

        // 默认行为：如果不是通用格式，强制开启 DOTALL 以适应 AI 清洗场景
        if (!isUniversalFormat) {
            flags |= Pattern.DOTALL;
        }

        return Pattern.compile(patternStr, flags);
    }
}