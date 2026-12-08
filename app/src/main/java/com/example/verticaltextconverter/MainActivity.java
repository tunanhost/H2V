package com.example.verticaltextconverter;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Toast;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.pdf.BaseFont;
import com.itextpdf.text.pdf.PdfWriter;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.regex.Pattern;

public class MainActivity extends AppCompatActivity {
    private EditText inputText, resultText, rowInput, colInput;
    private RadioGroup sortRadioGroup;
    private CheckBox highlightCheckbox;
    private static final int STORAGE_PERMISSION_CODE = 101;
    private static final int MANAGE_EXTERNAL_STORAGE_CODE = 102;
    // 符号占位适配：定义需要全角占位的符号
    private static final Pattern SYMBOL_PATTERN = Pattern.compile("[\\[\\]/']");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // 绑定基础控件
        inputText = findViewById(R.id.input_text);
        resultText = findViewById(R.id.result_text);
        rowInput = findViewById(R.id.row_input);
        colInput = findViewById(R.id.col_input);
        Button convertBtn = findViewById(R.id.convert_btn);
        Button copyBtn = findViewById(R.id.copy_btn);
        Button pdfBtn = findViewById(R.id.pdf_btn);

        // 新增：排序方式单选组（左→右/右→左）
        sortRadioGroup = findViewById(R.id.sort_radio_group);
        // 新增：首字高亮复选框
        highlightCheckbox = findViewById(R.id.highlight_checkbox);

        // 默认值
        rowInput.setText("10");
        colInput.setText("8");
        // 默认选中左→右排序
        ((RadioButton) findViewById(R.id.sort_left_to_right)).setChecked(true);

        // 转换按钮（新增排序+高亮逻辑）
        convertBtn.setOnClickListener(v -> {
            String text = inputText.getText().toString().replaceAll("\\s+", "");
            if (text.isEmpty()) {
                Toast.makeText(this, "请输入文本！", Toast.LENGTH_SHORT).show();
                return;
            }

            String rowStr = rowInput.getText().toString().trim();
            String colStr = colInput.getText().toString().trim();
            if (rowStr.isEmpty() || colStr.isEmpty()) {
                Toast.makeText(this, "行数/列数不能为空！", Toast.LENGTH_SHORT).show();
                return;
            }

            int rows = Integer.parseInt(rowStr);
            int cols = Integer.parseInt(colStr);
            if (rows <= 0 || cols <= 0) {
                Toast.makeText(this, "必须大于0！", Toast.LENGTH_SHORT).show();
                return;
            }

            // 获取排序方式：true=左→右，false=右→左
            boolean isLeftToRight = sortRadioGroup.getCheckedRadioButtonId() == R.id.sort_left_to_right;
            // 获取是否首字高亮
            boolean isHighlight = highlightCheckbox.isChecked();

            // 异步转换（传入排序+高亮参数）
            new ConvertTask().execute(text, String.valueOf(rows), String.valueOf(cols),
                    String.valueOf(isLeftToRight), String.valueOf(isHighlight));
        });

        // 复制按钮（适配高亮文本复制）
        copyBtn.setOnClickListener(v -> {
            String text = resultText.getText().toString();
            if (text.isEmpty()) {
                Toast.makeText(this, "无结果！", Toast.LENGTH_SHORT).show();
                return;
            }
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setText(text);
            Toast.makeText(this, "复制成功！", Toast.LENGTH_SHORT).show();
        });

        // PDF按钮（适配高亮+排序的PDF生成）
        pdfBtn.setOnClickListener(v -> {
            String text = resultText.getText().toString();
            if (text.isEmpty()) {
                Toast.makeText(this, "无结果！", Toast.LENGTH_SHORT).show();
                return;
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (!Environment.isExternalStorageManager()) {
                    showMiPermissionDialog();
                    return;
                }
            } else {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(this,
                            new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE},
                            STORAGE_PERMISSION_CODE);
                    return;
                }
            }

            // 获取是否首字高亮（PDF也适配高亮）
            boolean isHighlight = highlightCheckbox.isChecked();
            new PdfTask().execute(text, String.valueOf(isHighlight));
        });
    }

    // 手机储存权限引导对话框
    private void showMiPermissionDialog() {
        new AlertDialog.Builder(this)
                .setTitle("存储权限")
                .setMessage("需要存储权限生成PDF\n请允许管理所有文件")
                .setPositiveButton("去设置", (dialog, which) -> {
                    try {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                        intent.setData(Uri.parse("package:" + getPackageName()));
                        startActivityForResult(intent, MANAGE_EXTERNAL_STORAGE_CODE);
                    } catch (ActivityNotFoundException e) {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                        startActivityForResult(intent, MANAGE_EXTERNAL_STORAGE_CODE);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // 核心转换任务：支持排序切换+首字高亮+符号占位适配
    private class ConvertTask extends AsyncTask<String, Void, SpannableString> {
        @Override
        protected SpannableString doInBackground(String... params) {
            String text = params[0];
            int rows = Integer.parseInt(params[1]);
            int cols = Integer.parseInt(params[2]);
            boolean isLeftToRight = Boolean.parseBoolean(params[3]);
            boolean isHighlight = Boolean.parseBoolean(params[4]);

            StringBuilder sb = new StringBuilder();
            int total = text.length();

            // 符号占位适配：将[ / ' 替换为全角占位，避免错位
            text = SYMBOL_PATTERN.matcher(text).replaceAll("　");

            // 核心排序逻辑（支持左→右/右→左切换）
            for (int i = 0; i < rows; i++) {
                for (int j = 0; j < cols; j++) {
                    int pos;
                    if (isLeftToRight) {
                        // 左→右排序（原稳定版逻辑）
                        pos = j * rows + i;
                    } else {
                        // 右→左排序（适配需求）
                        pos = (cols - 1 - j) * rows + i;
                    }

                    if (pos < total) {
                        sb.append(text.charAt(pos));
                    } else {
                        sb.append("　"); // 全角空格占位
                    }
                    if (j != cols - 1) {
                        sb.append("  "); // 列间距
                    }
                }
                if (i != rows - 1) {
                    sb.append("\n");
                }
            }

            // 首字高亮处理
            SpannableString spannable = new SpannableString(sb.toString());
            if (isHighlight && sb.length() > 0) {
                // 第一段第一个字设为红色高亮
                spannable.setSpan(new ForegroundColorSpan(Color.RED),
                        0, 1, SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE);

                // 每段开头第一个字高亮（按换行分割）
                int lastIndex = 0;
                while ((lastIndex = sb.toString().indexOf("\n", lastIndex)) != -1) {
                    lastIndex++; // 换行后下一个字符
                    if (lastIndex < sb.length()) {
                        spannable.setSpan(new ForegroundColorSpan(Color.RED),
                                lastIndex, lastIndex + 1, SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
            }

            return spannable;
        }

        @Override
        protected void onPostExecute(SpannableString s) {
            resultText.setText(s); // 显示高亮文本
            Toast.makeText(MainActivity.this, "转换完成！", Toast.LENGTH_SHORT).show();
        }
    }

    // PDF生成任务：适配高亮+符号占位
    private class PdfTask extends AsyncTask<String, Void, Boolean> {
        @Override
        protected Boolean doInBackground(String... params) {
            String text = params[0];
            boolean isHighlight = Boolean.parseBoolean(params[1]);

            try {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "竖排转换器");
                if (!dir.exists()) dir.mkdirs();
                File file = new File(dir, "竖排_" + System.currentTimeMillis() + ".pdf");

                Document doc = new Document(PageSize.A4.rotate());
                PdfWriter.getInstance(doc, new FileOutputStream(file));
                doc.open();

                // 宋体+小六号（6.5pt），适配符号占位
                BaseFont bf = BaseFont.createFont("STSong-Light", "UniGB-UCS2-H", BaseFont.NOT_EMBEDDED);
                com.itextpdf.text.Font normalFont = new com.itextpdf.text.Font(bf, 6.5f);
                com.itextpdf.text.Font highlightFont = new com.itextpdf.text.Font(bf, 6.5f, com.itextpdf.text.Font.NORMAL, BaseColor.RED);

                String[] lines = text.split("\n");
                for (String line : lines) {
                    Paragraph p = new Paragraph();
                    if (isHighlight && line.length() > 0) {
                        // PDF中首字红色高亮
                        p.add(new Paragraph(String.valueOf(line.charAt(0)), highlightFont));
                        if (line.length() > 1) {
                            p.add(new Paragraph(line.substring(1), normalFont));
                        }
                    } else {
                        p.add(new Paragraph(line, normalFont));
                    }
                    p.setAlignment(com.itextpdf.text.Element.ALIGN_LEFT);
                    doc.add(p);
                }

                doc.close();
                return true;
            } catch (Exception e) {
                e.printStackTrace();
                return false;
            }
        }

        @Override
        protected void onPostExecute(Boolean success) {
            if (success) {
                Toast.makeText(MainActivity.this, "PDF生成成功！\n路径：Download/竖排转换器", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(MainActivity.this, "PDF生成失败！", Toast.LENGTH_SHORT).show();
            }
        }
    }

    // 权限回调
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == STORAGE_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "权限成功！", Toast.LENGTH_SHORT).show();
            } else {
                showMiPermissionDialog();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == MANAGE_EXTERNAL_STORAGE_CODE) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (Environment.isExternalStorageManager()) {
                    Toast.makeText(this, "权限成功！", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "未授权！", Toast.LENGTH_SHORT).show();
                }
            }
        }
    }
}