package com.example.mochikoreanapp.ui;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.work.*;

import com.example.mochikoreanapp.R;
import com.example.mochikoreanapp.database.*;
import com.example.mochikoreanapp.worker.ReviewWorker;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class MainActivity extends AppCompatActivity {
    private AppDatabase db;
    private TextToSpeech tts;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable countdownRunnable;

    public static final long[] SPACING_INTERVALS = {
            0,
            5 * 60 * 1000,           // Lv1: 5 phút
            2 * 60 * 60 * 1000,      // Lv2: 2 giờ
            24 * 60 * 60 * 1000,     // Lv3: 1 ngày
            3 * 24 * 60 * 60 * 1000, // Lv4: 3 ngày
            7 * 24 * 60 * 60 * 1000  // Lv5: 7 ngày
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        androidx.core.splashscreen.SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        db = AppDatabase.getInstance(this);

        initTTS();
        createNotificationChannel();
        checkNotificationPermission();

        initViews();
        updateUI();
        scheduleNextReview();
    }

    private void initTTS() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) tts.setLanguage(Locale.KOREAN);
        });
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            CharSequence name = "Mochi Korean Reminder";
            String description = "Thông báo nhắc nhở học từ vựng";
            int importance = NotificationManager.IMPORTANCE_HIGH;
            NotificationChannel channel = new NotificationChannel("MOCHI_CHANNEL", name, importance);
            channel.setDescription(description);
            NotificationManager notificationManager = getSystemService(NotificationManager.class);
            if (notificationManager != null) {
                notificationManager.createNotificationChannel(channel);
            }
        }
    }

    private void checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }
    }

    private void initViews() {
        findViewById(R.id.btnStartReview).setOnClickListener(v -> {
            Intent intent = new Intent(this, QuizActivity.class);
            intent.putExtra("SELECTED_LEVEL", 0); 
            startActivity(intent);
        });

        findViewById(R.id.btnImport).setOnClickListener(v -> showImportDialog());
        findViewById(R.id.btnDict).setOnClickListener(v -> startActivity(new Intent(this, DictionaryActivity.class)));
        
        findViewById(R.id.btnMatchGame).setOnClickListener(v -> showMatchCountDialog(0));

        findViewById(R.id.btnFlashcard).setOnClickListener(v -> showLevelSelectionDialog());
        
        findViewById(R.id.btnExportData).setOnClickListener(v -> exportVocabData());

        findViewById(R.id.notebookIcon).setOnClickListener(v -> showImportDialog());
        findViewById(R.id.linearLayout).setOnClickListener(v -> {
            Intent i = new Intent(this, VocabListActivity.class);
            i.putExtra("SELECTED_LEVEL", 0);
            startActivity(i);
        });
        setupChartClicks();
    }

    private void showMatchCountDialog(int level) {
        BottomSheetDialog d = new BottomSheetDialog(this);
        View v = getLayoutInflater().inflate(R.layout.dialog_select_match_count, null);
        d.setContentView(v);

        final int[] selectedTotalCount = {12}; // Mặc định 12

        EditText editTotal = v.findViewById(R.id.editTotalCount);
        MaterialButton tAll = v.findViewById(R.id.btnTotalAll);
        Button btnStart = v.findViewById(R.id.btnStartMatchNow);

        tAll.setOnClickListener(view -> {
            tAll.setStrokeWidth(6);
            editTotal.setText("");
            selectedTotalCount[0] = -1;
        });

        editTotal.setOnFocusChangeListener((view, hasFocus) -> {
            if (hasFocus) {
                tAll.setStrokeWidth(2);
            }
        });

        btnStart.setOnClickListener(view -> {
            String input = editTotal.getText().toString().trim();
            int total = selectedTotalCount[0];
            if (!input.isEmpty()) {
                try {
                    total = Integer.parseInt(input);
                } catch (NumberFormatException e) {
                    Toast.makeText(this, "Số từ không hợp lệ!", Toast.LENGTH_SHORT).show();
                    return;
                }
            }

            Intent intent = new Intent(this, MatchGameActivity.class);
            intent.putExtra("SELECTED_LEVEL", level);
            intent.putExtra("MATCH_COUNT", 6); // Mặc định 6 từ mỗi lượt
            intent.putExtra("TOTAL_COUNT", total);
            startActivity(intent);
            d.dismiss();
        });
        d.show();
    }

    private void showLevelSelectionDialog() {
        BottomSheetDialog d = new BottomSheetDialog(this);
        View v = getLayoutInflater().inflate(R.layout.dialog_flashcard_levels, null);
        d.setContentView(v);
        
        TextView title = v.findViewById(R.id.txtTitleLevelDialog);
        if (title != null) title.setText("CHỌN CẤP ĐỘ FLASHCARD");

        int[] btnIds = {R.id.btnLvl1, R.id.btnLvl2, R.id.btnLvl3, R.id.btnLvl4, R.id.btnLvl5};
        for (int i = 0; i < 5; i++) {
            final int level = i + 1;
            Button b = v.findViewById(btnIds[i]);
            if (b != null) b.setOnClickListener(view -> {
                Intent intent = new Intent(this, FlashcardActivity.class);
                intent.putExtra("SELECTED_LEVEL", level);
                startActivity(intent);
                d.dismiss();
            });
        }
        d.show();
    }

    private void exportVocabData() {
        if (db == null) return;
        List<Vocab> all = db.vocabDao().getAll();
        if (all.isEmpty()) {
            Toast.makeText(this, "Sổ tay đang trống!", Toast.LENGTH_SHORT).show();
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("DANH SÁCH TỪ VỰNG MOCHI KOREAN\n");
        sb.append("Tổng cộng: ").append(all.size()).append(" từ\n");
        sb.append("----------------------------\n\n");

        for (Vocab v : all) {
            sb.append(v.word).append("\n")
              .append(v.meaning).append("\n");
            if (v.example != null && !v.example.isEmpty()) {
                sb.append(v.example).append("\n");
            }
            if (v.exampleTranslation != null && !v.exampleTranslation.isEmpty()) {
                sb.append(v.exampleTranslation).append("\n");
            }
            sb.append("\n");
        }

        try {
            File cachePath = new File(getCacheDir(), "exports");
            if (!cachePath.exists()) cachePath.mkdirs();
            File file = new File(cachePath, "MochiKorean_Vocab.txt");
            FileOutputStream stream = new FileOutputStream(file);
            stream.write(sb.toString().getBytes());
            stream.close();

            Uri contentUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);

            if (contentUri != null) {
                Intent shareIntent = new Intent();
                shareIntent.setAction(Intent.ACTION_SEND);
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
                shareIntent.setType("text/plain");
                startActivity(Intent.createChooser(shareIntent, "Xuất danh sách từ vựng:"));
            }
        } catch (IOException e) {
            e.printStackTrace();
            Toast.makeText(this, "Lỗi khi tạo file: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void updateUI() {
        if (db == null) return;
        for (int i = 1; i <= 5; i++) {
            int count = db.vocabDao().countByLevel(i);
            updateText(getResources().getIdentifier("countLvl" + i, "id", getPackageName()), count + " từ");
            updateBarHeight(getResources().getIdentifier("barLvl" + i, "id", getPackageName()), count);
        }
        int total = db.vocabDao().getAll().size();
        updateText(R.id.txtTotalVocab, "Sổ tay đã có " + total + " từ");
        List<Vocab> ready = db.vocabDao().getReady(System.currentTimeMillis() + 1000);
        TextView txtReady = findViewById(R.id.txtReadyCount);
        View btnReview = findViewById(R.id.btnStartReview);
        if (txtReady != null) {
            if (!ready.isEmpty()) {
                if (countdownRunnable != null) handler.removeCallbacks(countdownRunnable);
                txtReady.setText(String.format(Locale.getDefault(), "Chuẩn bị ôn tập: %d từ", ready.size()));
                if (btnReview != null) btnReview.setVisibility(View.VISIBLE);
            } else {
                if (btnReview != null) btnReview.setVisibility(View.GONE);
                startGoldenCountdown();
            }
        }
    }

    private void startGoldenCountdown() {
        if (countdownRunnable != null) handler.removeCallbacks(countdownRunnable);
        countdownRunnable = new Runnable() {
            @Override
            public void run() {
                Long next = db.vocabDao().getNextGoldenTime(System.currentTimeMillis());
                TextView txt = findViewById(R.id.txtReadyCount);
                if (txt == null) return;
                if (next == null) { txt.setText("Chưa có từ cần học"); return; }
                long diff = next - System.currentTimeMillis();
                if (diff > 500) {
                    int count = db.vocabDao().countReadyAt(next + 100);
                    txt.setText(String.format(Locale.getDefault(), "Thời điểm vàng sau: %02d:%02d:%02d (%d từ)",
                            TimeUnit.MILLISECONDS.toHours(diff),
                            TimeUnit.MILLISECONDS.toMinutes(diff) % 60,
                            TimeUnit.MILLISECONDS.toSeconds(diff) % 60,
                            count));
                    handler.postDelayed(this, 1000);
                } else { updateUI(); }
            }
        };
        handler.post(countdownRunnable);
    }

    private String cleanForComparison(String s) {
        if (s == null) return "";
        String normalized = Normalizer.normalize(s, Normalizer.Form.NFC);
        return normalized.replaceAll("[\\s\\p{Z}\\p{C}]", "").toLowerCase();
    }

    public void scheduleNextReview() {
        if (db == null) return;
        Long nextTime = db.vocabDao().getNextGoldenTime(System.currentTimeMillis());
        if (nextTime != null) {
            long delay = Math.max(0, nextTime - System.currentTimeMillis());
            OneTimeWorkRequest work = new OneTimeWorkRequest.Builder(ReviewWorker.class)
                    .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                    .addTag("REVIEW_NOTIFICATION")
                    .build();
            WorkManager.getInstance(this).enqueueUniqueWork("SINGLE_REVIEW_NOTIF", ExistingWorkPolicy.REPLACE, work);
        }
    }

    private void updateBarHeight(int id, int count) {
        View bar = findViewById(id);
        if (bar != null) {
            LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) bar.getLayoutParams();
            p.height = Math.min(20 + (count * 10), 500);
            bar.setLayoutParams(p);
        }
    }

    private void updateText(int id, String text) {
        TextView tv = findViewById(id);
        if (tv != null) tv.setText(text);
    }

    private void showImportDialog() {
        BottomSheetDialog d = new BottomSheetDialog(this);
        View v = getLayoutInflater().inflate(R.layout.dialog_import_vocab, null);
        d.setContentView(v);
        EditText ed = v.findViewById(R.id.editImportText);
        Button btn = v.findViewById(R.id.btnSaveImport);
        if (btn != null) {
            btn.setOnClickListener(view -> {
                String input = ed.getText().toString().trim();
                if (input.isEmpty()) return;

                List<String> existingWords = db.vocabDao().getAllWords();
                Set<String> existingSet = new HashSet<>();
                for (String w : existingWords) {
                    existingSet.add(cleanForComparison(w));
                }

                List<Vocab> listToAdd = new ArrayList<>();
                List<String> duplicates = new ArrayList<>();

                String[] wordBlocks = input.split("\\n\\s*\\n");
                for (String block : wordBlocks) {
                    String[] lines = block.split("\\n");
                    if (lines.length >= 2) {
                        String wordRaw = lines[0].trim();
                        String wordClean = cleanForComparison(wordRaw);
                        
                        if (existingSet.contains(wordClean)) {
                            duplicates.add(wordRaw);
                            continue;
                        }
                        Vocab voc = new Vocab();
                        voc.word = Normalizer.normalize(wordRaw, Normalizer.Form.NFC);
                        voc.meaning = lines[1].trim();
                        if (lines.length >= 3) voc.example = lines[2].trim();
                        if (lines.length >= 4) voc.exampleTranslation = lines[3].trim();
                        voc.level = 1;
                        voc.nextReview = System.currentTimeMillis() + SPACING_INTERVALS[1];
                        listToAdd.add(voc);
                        existingSet.add(wordClean);
                    }
                }

                if (!listToAdd.isEmpty()) {
                    db.vocabDao().insertAll(listToAdd);
                    updateUI();
                    scheduleNextReview();
                }

                StringBuilder message = new StringBuilder();
                if (!listToAdd.isEmpty()) {
                    message.append("Đã thêm ").append(listToAdd.size()).append(" từ mới. ");
                }
                if (!duplicates.isEmpty()) {
                    message.append("\nBỏ qua ").append(duplicates.size()).append(" từ trùng: ")
                            .append(String.join(", ", duplicates));
                }
                
                if (message.length() > 0) {
                    Toast.makeText(this, message.toString(), Toast.LENGTH_LONG).show();
                }

                d.dismiss();
            });
        }
        d.show();
    }

    private void setupChartClicks() {
        int[] barIds = {R.id.barLvl1, R.id.barLvl2, R.id.barLvl3, R.id.barLvl4, R.id.barLvl5};
        for (int i = 0; i < barIds.length; i++) {
            final int level = i + 1;
            View bar = findViewById(barIds[i]);
            if (bar != null) bar.setOnClickListener(v -> {
                Intent intent = new Intent(this, VocabListActivity.class);
                intent.putExtra("SELECTED_LEVEL", level);
                startActivity(intent);
            });
        }
    }

    @Override
    protected void onResume() { super.onResume(); updateUI(); }
    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
