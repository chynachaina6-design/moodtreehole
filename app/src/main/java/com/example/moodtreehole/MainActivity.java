package com.example.moodtreehole;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * App 主页 (Dashboard) - 最终完整版
 *
 * 核心功能：
 * 1. [仪表盘] 实时显示 API、人设、世界书、正则的配置状态，一目了然。
 * 2. [导航] 包含通往 聊天、人设、世界书、正则、设置 的完整入口。
 * 3. [状态自检] 每次返回主页自动刷新状态，确保显示的数据是最新的。
 * 4. [新增] 许可声明 (LICENSE) 自动读取 assets/LICENSE.txt 并支持滚动查看。
 */
public class MainActivity extends AppCompatActivity {

    private DatabaseHelper dbHelper;

    // 状态显示控件
    private TextView tvStatusApi;
    private TextView tvStatusApiLabel;
    private TextView tvStatusPersona;
    private TextView tvStatusWorldInfo; // 显示全局世界书状态
    private TextView tvStatusRegex;     // 显示全局正则状态

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dbHelper = new DatabaseHelper(this);
        initViews();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 每次回到主页，全面刷新系统状态，确保信息同步
        refreshSystemStatus();
    }

    private void initViews() {
        // 绑定状态显示控件
        tvStatusApi = findViewById(R.id.tv_status_api);
        tvStatusApiLabel = findViewById(R.id.tv_status_api_label);
        tvStatusPersona = findViewById(R.id.tv_status_persona);
        tvStatusWorldInfo = findViewById(R.id.tv_status_world_book);
        tvStatusRegex = findViewById(R.id.tv_status_regex);

        // 1. 进入对话空间 (ChatActivity)
        setupCard(R.id.card_enter_chat, v -> {
            if (checkConfigReady()) {
                startActivity(new Intent(MainActivity.this, ChatActivity.class));
            }
        });

        // 2. 身份管理 (UserPersonaActivity)
        setupCard(R.id.card_personas, v -> {
            startActivity(new Intent(MainActivity.this, UserPersonaActivity.class));
        });

        // 3. 世界书管理 (WorldBookActivity)
        setupCard(R.id.card_world_book, v -> {
            startActivity(new Intent(MainActivity.this, WorldBookActivity.class));
        });

        // 4. 正则脚本 (RegexScriptActivity)
        setupCard(R.id.card_regex, v -> {
            Intent intent = new Intent(MainActivity.this, RegexScriptActivity.class);
            // 不传 EXTRA_CHAR_ID，表示管理全局脚本
            startActivity(intent);
        });

        // 5. 系统设置 (SettingsActivity)
        setupCard(R.id.card_settings, v -> {
            startActivity(new Intent(MainActivity.this, SettingsActivity.class));
        });

        // 6. 关于软件
        setupCard(R.id.card_about, v -> {
            new AlertDialog.Builder(this)
                    .setTitle("关于 情绪树洞 Pro")
                    .setMessage("版本: 5.0 Final Release\n\n" +
                            "核心特性：\n" +
                            "• DeepSeek / Gemini 双引擎支持\n" +
                            "• 三明治 Prompt 架构 (D0/Suffix)\n" +
                            "• 深度正则清洗 (JS语法兼容)\n" +
                            "• 幽灵消息 (Ghost Message)\n" +
                            "• 角色 PNG/JSON 完美导入导出\n\n" +
                            "© 2025 MoodTreeHole Dev Team\n" )
                    .setPositiveButton("确定", null)
                    .show();
        });

        // 7. 开源许可声明 (核心逻辑)
        setupCard(R.id.card_license, v -> {
            String licenseText = readLicenseFromAssets();
            if (licenseText == null || licenseText.isEmpty()) {
                Toast.makeText(this, "未找到 LICENSE.txt，请确保文件位于 assets 目录", Toast.LENGTH_LONG).show();
                return;
            }

            // 构建可滚动的视图显示长文本
            ScrollView scrollView = new ScrollView(this);
            TextView textView = new TextView(this);
            textView.setText(licenseText);
            // 设置 20dp 的内边距
            int padding = (int) (20 * getResources().getDisplayMetrics().density);
            textView.setPadding(padding, padding, padding, padding);
            textView.setTextSize(14);
            textView.setTextIsSelectable(true); // 允许长按复制
            scrollView.addView(textView);

            new AlertDialog.Builder(this)
                    .setTitle("开源许可声明 (LICENSE)")
                    .setView(scrollView)
                    .setPositiveButton("已阅读", null)
                    .show();
        });
    }

    /**
     * 卡片点击初始化辅助方法
     */
    private void setupCard(int cardId, View.OnClickListener listener) {
        View view = findViewById(cardId);
        if (view != null) {
            view.setOnClickListener(listener);
        }
    }

    /**
     * 从 assets 目录读取 LICENSE.txt
     */
    private String readLicenseFromAssets() {
        StringBuilder sb = new StringBuilder();
        try {
            // 注意：文件名必须与 assets 目录下的文件大小写完全一致
            InputStream is = getAssets().open("LICENSE.txt");
            BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            reader.close();
            is.close();
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
        return sb.toString();
    }

    /**
     * 刷新系统状态仪表盘
     */
    private void refreshSystemStatus() {
        // 1. 刷新 API 状态
        ApiConfigBean api = dbHelper.getSelectedApiConfig();
        if (api != null) {
            tvStatusApi.setText(api.getName());
            if (api.getApiKey() == null || api.getApiKey().trim().isEmpty()) {
                if (tvStatusApiLabel != null) tvStatusApiLabel.setText("⚠️ Key 缺失");
                tvStatusApi.setTextColor(0xFFEF6C00); // 橙色警告
            } else {
                if (tvStatusApiLabel != null) tvStatusApiLabel.setText("API 就绪");
                tvStatusApi.setTextColor(0xFF4CAF50); // 绿色正常
            }
        } else {
            tvStatusApi.setText("未配置");
            tvStatusApi.setTextColor(0xFFF44336); // 红色缺失
            if (tvStatusApiLabel != null) tvStatusApiLabel.setText("API 缺失");
        }

        // 2. 刷新人设状态
        UserPersonaBean persona = dbHelper.getSelectedUserPersona();
        if (persona != null) {
            tvStatusPersona.setText(persona.getName());
            tvStatusPersona.setTextColor(0xFF333333);
        } else {
            tvStatusPersona.setText("默认用户");
            tvStatusPersona.setTextColor(0xFF9E9E9E);
        }

        // 3. 刷新世界书状态
        if (tvStatusWorldInfo != null) {
            List<WorldBookBean> globalBooks = dbHelper.getGlobalWorldBooks();
            if (globalBooks.isEmpty()) {
                tvStatusWorldInfo.setText("无全局生效");
                tvStatusWorldInfo.setTextColor(0xFF9E9E9E);
            } else {
                tvStatusWorldInfo.setText(globalBooks.size() + " 本书已激活");
                tvStatusWorldInfo.setTextColor(0xFF2196F3); // 蓝色激活
            }
        }

        // 4. 刷新正则状态
        if (tvStatusRegex != null) {
            List<RegexScriptBean> scripts = dbHelper.getRegexScripts(-1);
            int enabledCount = 0;
            for (RegexScriptBean s : scripts) {
                if (s.isEnabled()) enabledCount++;
            }
            if (enabledCount == 0) {
                tvStatusRegex.setText("无全局脚本");
                tvStatusRegex.setTextColor(0xFF9E9E9E);
            } else {
                tvStatusRegex.setText(enabledCount + " 个脚本运行中");
                tvStatusRegex.setTextColor(0xFF9C27B0); // 紫色激活
            }
        }
    }

    /**
     * 对话前置检查
     */
    private boolean checkConfigReady() {
        if (dbHelper.getSelectedApiConfig() == null) {
            Toast.makeText(this, "请先在设置中配置并选中一个 API 接口", Toast.LENGTH_LONG).show();
            startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            return false;
        }
        return true;
    }
}