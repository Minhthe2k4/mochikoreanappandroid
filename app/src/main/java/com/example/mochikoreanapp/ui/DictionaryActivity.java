package com.example.mochikoreanapp.ui;

import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import com.example.mochikoreanapp.R;
import com.example.mochikoreanapp.database.AppDatabase;
import com.example.mochikoreanapp.database.Vocab;
import com.example.mochikoreanapp.database.VocabDao;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import java.io.IOException;
import java.util.*;
import okhttp3.*;
import org.jetbrains.annotations.NotNull;

public class DictionaryActivity extends AppCompatActivity {
    private TextToSpeech tts;
    private VocabDao dao;

    // Chu kỳ giãn dần theo nguyên lý Spaced Repetition
    public static final long[] MOCHI_GAPS = {
            0,
            5 * 60 * 1000,           // Lần 1: 5 phút
            2 * 60 * 60 * 1000,      // Lần 2: 2 giờ
            24 * 60 * 60 * 1000,     // Lần 3: 1 ngày
            3 * 24 * 60 * 60 * 1000, // Lần 4: 3 ngày
            7 * 24 * 60 * 60 * 1000  // Lần 5: 7 ngày (Ghi nhớ vĩnh viễn)
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dictionary);

        dao = AppDatabase.getInstance(this).vocabDao();

        // 1. Toolbar & Nút thoát
        Toolbar toolbar = findViewById(R.id.toolbarDict);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        // 2. Phát âm (TTS)
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = tts.setLanguage(Locale.KOREAN);

                // Kiểm tra xem máy có dữ liệu tiếng Hàn chưa
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Toast.makeText(this, "Máy bạn thiếu dữ liệu tiếng Hàn! Hãy cài đặt trong Cài đặt hệ thống.", Toast.LENGTH_LONG).show();
                }
            } else {
                Toast.makeText(this, "Khởi tạo TTS thất bại!", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.btnDoSearch).setOnClickListener(v -> performSearch());
        findViewById(R.id.btnSpeak).setOnClickListener(v -> {
            String word = ((TextView)findViewById(R.id.txtWord)).getText().toString();
            tts.speak(word, TextToSpeech.QUEUE_FLUSH, null, null);
        });
    }

    private void performSearch() {
        String query = ((EditText)findViewById(R.id.editSearch)).getText().toString().trim();
        if (query.isEmpty()) return;

        findViewById(R.id.loading).setVisibility(View.VISIBLE);
        findViewById(R.id.layoutResult).setVisibility(View.GONE);

        String apiKey = "A2A4517BEDA39C3D0CFBE64A75F9FFB7"; // KRDict API Key
        String url = "https://krdict.korean.go.kr/api/search?key=" + apiKey + "&q=" + query + "&translated=y&trans_lang=7";

        new OkHttpClient().newCall(new Request.Builder().url(url).build()).enqueue(new Callback() {
            @Override
            public void onResponse(@NotNull Call c, @NotNull Response r) throws IOException {
                if (r.body() == null) return;
                String xml = r.body().string();
                runOnUiThread(() -> {
                    findViewById(R.id.loading).setVisibility(View.GONE);
                    displayConciseResult(xml);
                });
            }
            @Override
            public void onFailure(@NotNull Call c, @NotNull IOException e) {
                runOnUiThread(() -> {
                    findViewById(R.id.loading).setVisibility(View.GONE);
                    Toast.makeText(DictionaryActivity.this, "Lỗi kết nối!", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void displayConciseResult(String xml) {
        String word = extract(xml, "<word>", "</word>");
        if (word.isEmpty()) {
            Toast.makeText(this, "Không tìm thấy từ này!", Toast.LENGTH_SHORT).show();
            return;
        }

        // Đổ dữ liệu cơ bản
        ((TextView)findViewById(R.id.txtWord)).setText(word);
        String phonetic = extract(xml, "<pronunciation>", "</pronunciation>");
        String pos = extract(xml, "<pos>", "</pos>");
        ((TextView)findViewById(R.id.txtPhonetic)).setText("[" + phonetic + "] • " + pos);

        // Xử lý từ đồng nghĩa (Chips)
        ChipGroup chipGroup = findViewById(R.id.chipGroupSynonyms);
        chipGroup.removeAllViews();
        String[] rels = xml.split("<rel_info>");
        for (int i = 1; i < rels.length; i++) {
            if (extract(rels[i], "<type>", "</type>").equals("유의어")) {
                Chip chip = new Chip(this);
                chip.setText(extract(rels[i], "<rel_word>", "</rel_word>"));
                chipGroup.addView(chip);
            }
        }

        // BÓC TÁCH VÍ DỤ & BẢN DỊCH VÍ DỤ
        LinearLayout layoutEx = findViewById(R.id.layoutExample);
        TextView txtExKor = findViewById(R.id.txtExampleKor);
        TextView txtExVie = findViewById(R.id.txtExampleVie);

        String exampleSection = xml.contains("<example_info>") ? xml.split("<example_info>")[1].split("</example_info>")[0] : "";
        String korEx = extract(exampleSection, "<example>", "</example>");
        String vieEx = extract(exampleSection, "<trans_dfn>", "</trans_dfn>");

        if (!korEx.isEmpty()) {
            layoutEx.setVisibility(View.VISIBLE);
            txtExKor.setText(korEx);
            txtExVie.setText("(Dịch: " + vieEx + ")");
        } else {
            layoutEx.setVisibility(View.GONE);
        }

        // Hiển thị nghĩa cô đọng
        LinearLayout meaningContainer = findViewById(R.id.listMeanings);
        meaningContainer.removeAllViews();
        String[] meanings = xml.split("<trans_dfn>");
        for (int i = 1; i < Math.min(meanings.length, 4); i++) {
            String fullM = meanings[i].split("</trans_dfn>")[0].replace("<![CDATA[", "").replace("]]>", "");
            String shortM = fullM.split("[,.;]")[0].trim(); // Lấy nghĩa chính

            CheckBox cb = new CheckBox(this);
            cb.setText(shortM);
            cb.setTag(fullM); // Lưu nghĩa đầy đủ vào tag
            meaningContainer.addView(cb);
        }

        findViewById(R.id.layoutResult).setVisibility(View.VISIBLE);

        // Lưu vào Sổ tay với ngữ cảnh đầy đủ
        findViewById(R.id.btnFinalSave).setOnClickListener(v -> {
            List<Vocab> toAdd = new ArrayList<>();
            for (int i = 0; i < meaningContainer.getChildCount(); i++) {
                CheckBox cb = (CheckBox) meaningContainer.getChildAt(i);
                if (cb.isChecked()) {
                    Vocab voc = new Vocab();
                    voc.word = word;
                    voc.meaning = cb.getText().toString(); // Lưu nghĩa cô đọng
                    voc.example = korEx;
                    voc.exampleTranslation = vieEx;
                    voc.level = 1;
                    // Lần ôn tập đầu tiên sau 5 phút theo "Thời điểm vàng"
                    voc.nextReview = System.currentTimeMillis() + MOCHI_GAPS[1];
                    toAdd.add(voc);
                }
            }
            if (!toAdd.isEmpty()) {
                dao.insertAll(toAdd);
                Toast.makeText(this, "Đã lưu vào Sổ tay!", Toast.LENGTH_SHORT).show();
                finish();
            } else {
                Toast.makeText(this, "Vui lòng chọn ít nhất một nghĩa!", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private String extract(String source, String start, String end) {
        if (!source.contains(start)) return "";
        return source.split(start)[1].split(end)[0].replace("<![CDATA[", "").replace("]]>", "");
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}