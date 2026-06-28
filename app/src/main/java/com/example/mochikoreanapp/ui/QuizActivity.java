package com.example.mochikoreanapp.ui;

import android.content.Intent;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.util.Pair;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import com.example.mochikoreanapp.R;
import com.example.mochikoreanapp.database.*;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.button.MaterialButton;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.*;

public class QuizActivity extends AppCompatActivity {
    private AppDatabase db;
    private TextToSpeech tts;
    private List<Vocab> sessionVocabList = new ArrayList<>();
    private List<Pair<Vocab, Boolean>> sessionResults = new ArrayList<>();
    private int sessionTotal = 0;
    private int sessionDone = 0;
    private int selectedLevel = 0;

    public static final long[] SPACING_INTERVALS = {
            0,
            5 * 60 * 1000,
            2 * 60 * 60 * 1000,
            24 * 60 * 60 * 1000,
            3 * 24 * 60 * 60 * 1000,
            7 * 24 * 60 * 60 * 1000
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_quiz);

        db = AppDatabase.getInstance(this);
        selectedLevel = getIntent().getIntExtra("SELECTED_LEVEL", 0);

        initTTS();
        findViewById(R.id.btnBackQuiz).setOnClickListener(v -> showExitConfirm());
        
        startQuizSession();
    }

    private void initTTS() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) tts.setLanguage(Locale.KOREAN);
        });
    }

    private void playSound(int resId) {
        try {
            MediaPlayer mp = MediaPlayer.create(this, resId);
            if (mp != null) {
                mp.setOnCompletionListener(MediaPlayer::release);
                mp.start();
            }
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void startQuizSession() {
        List<Vocab> sourceList;
        if (selectedLevel == 0) {
            sourceList = db.vocabDao().getReady(System.currentTimeMillis() + 1000);
        } else {
            sourceList = db.vocabDao().getVocabsByLevel(selectedLevel);
        }

        if (sourceList.isEmpty()) {
            Toast.makeText(this, "Không có từ nào để ôn tập!", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        sessionVocabList = new ArrayList<>(sourceList);
        Collections.shuffle(sessionVocabList);
        sessionTotal = sessionVocabList.size();
        sessionDone = 0;
        sessionResults.clear();
        
        showQuestion();
    }

    private void showQuestion() {
        if (sessionDone >= sessionTotal) {
            finalizeSession();
            return;
        }

        Vocab target = sessionVocabList.get(sessionDone);
        
        ProgressBar pb = findViewById(R.id.quizProgressBar);
        pb.setMax(sessionTotal);
        pb.setProgress(sessionDone);

        TextView txtWord = findViewById(R.id.txtQuizWord);
        setupHint(target);

        int type = new Random().nextInt(3);
        setupQuizType(type, target, txtWord);
    }

    private void setupQuizType(int type, Vocab target, TextView txtWord) {
        findViewById(R.id.layoutMultipleChoice).setVisibility(View.GONE);
        findViewById(R.id.layoutTrueFalse).setVisibility(View.GONE);
        findViewById(R.id.layoutInput).setVisibility(View.GONE);
        findViewById(R.id.layoutFeedback).setVisibility(View.GONE);

        if (type == 0) {
            findViewById(R.id.layoutMultipleChoice).setVisibility(View.VISIBLE);
            txtWord.setText(target.word);
            setupMultipleChoice(target);
        } else if (type == 1) {
            findViewById(R.id.layoutTrueFalse).setVisibility(View.VISIBLE);
            boolean isCorrectDisplay = new Random().nextBoolean();
            String displayMeaning = isCorrectDisplay ? target.meaning : getWrongMeaning(target.meaning);
            txtWord.setText(target.word + "\ncó nghĩa là:\n\"" + displayMeaning + "\" ?");
            findViewById(R.id.btnTrue).setOnClickListener(v -> handleResult(target, isCorrectDisplay, isCorrectDisplay ? "Đúng" : "Sai"));
            findViewById(R.id.btnFalse).setOnClickListener(v -> handleResult(target, !isCorrectDisplay, !isCorrectDisplay ? "Sai" : "Đúng"));
        } else {
            findViewById(R.id.layoutInput).setVisibility(View.VISIBLE);
            txtWord.setText(target.meaning);
            EditText editInput = findViewById(R.id.editQuizInput);
            editInput.setText("");
            findViewById(R.id.btnSubmitInput).setOnClickListener(v -> {
                String input = editInput.getText().toString();
                boolean isCorrect = checkAnswer(input, target.word);
                handleResult(target, isCorrect, input);
            });
        }
    }

    private boolean checkAnswer(String input, String target) {
        if (input == null || target == null) return false;
        return cleanForComparison(input).equals(cleanForComparison(target));
    }

    private String cleanForComparison(String s) {
        if (s == null) return "";
        String normalized = Normalizer.normalize(s, Normalizer.Form.NFC);
        return normalized.replaceAll("[\\s\\p{Z}\\p{C}]", "").toLowerCase();
    }

    private void handleResult(Vocab target, boolean isCorrect, String userInput) {
        final int currentResultIndex = sessionResults.size();
        sessionResults.add(new Pair<>(target, isCorrect));
        sessionDone++;

        if (isCorrect) playSound(R.raw.correct); else playSound(R.raw.wrong);
        showDetailDialog(target, isCorrect, userInput, currentResultIndex);
    }

    private void showDetailDialog(Vocab vocab, boolean isCorrect, String userInput, int resultIndex) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View v = getLayoutInflater().inflate(R.layout.dialog_vocab_detail, null);
        dialog.setContentView(v);

        View root = v.findViewById(R.id.layoutDetailRoot);
        ImageView imgStatus = v.findViewById(R.id.imgDetailStatus);
        TextView txtStatus = v.findViewById(R.id.txtDetailStatus);
        TextView txtUserInput = v.findViewById(R.id.txtDetailUserInput);
        TextView txtWord = v.findViewById(R.id.txtDetailWord);
        TextView txtMeaning = v.findViewById(R.id.txtDetailMeaning);
        LinearLayout layoutEx = v.findViewById(R.id.layoutDetailExample);
        TextView txtEx = v.findViewById(R.id.txtDetailExample);
        TextView txtTrans = v.findViewById(R.id.txtDetailExTranslation);
        MaterialButton btnSpeak = v.findViewById(R.id.btnDetailSpeak);
        MaterialButton btnNext = v.findViewById(R.id.btnNextAfterDetail);
        MaterialButton btnForceCorrect = v.findViewById(R.id.btnDetailForceCorrect);

        int color = isCorrect ? Color.parseColor("#4CAF50") : Color.parseColor("#F44336");
        
        root.setBackgroundResource(R.drawable.rounded_dialog_bg);
        txtStatus.setText(isCorrect ? "Chính xác! ✨" : "Sai rồi, cố lên! ❌");
        txtStatus.setTextColor(color);
        imgStatus.setImageResource(isCorrect ? android.R.drawable.btn_star_big_on : android.R.drawable.ic_delete);
        imgStatus.setColorFilter(color);

        if (!isCorrect) {
            txtUserInput.setVisibility(View.VISIBLE);
            txtUserInput.setText("Bạn đã nhập: " + (userInput.isEmpty() ? "(để trống)" : userInput));
            btnForceCorrect.setVisibility(View.VISIBLE);
            btnForceCorrect.setOnClickListener(view -> {
                sessionResults.set(resultIndex, new Pair<>(vocab, true));
                txtStatus.setText("Đã ghi nhận đúng! ✅");
                txtStatus.setTextColor(Color.parseColor("#4CAF50"));
                imgStatus.setImageResource(android.R.drawable.btn_star_big_on);
                imgStatus.setColorFilter(Color.parseColor("#4CAF50"));
                btnForceCorrect.setVisibility(View.GONE);
                playSound(R.raw.correct);
            });
        } else {
            txtUserInput.setVisibility(View.GONE);
            btnForceCorrect.setVisibility(View.GONE);
        }

        txtWord.setText(vocab.word);
        txtMeaning.setText(vocab.meaning);

        if (vocab.example != null && !vocab.example.isEmpty()) {
            layoutEx.setVisibility(View.VISIBLE);
            txtEx.setText(vocab.example);
            if (vocab.exampleTranslation != null) txtTrans.setText(vocab.exampleTranslation);
        } else {
            layoutEx.setVisibility(View.GONE);
        }

        btnNext.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));
        btnNext.setTextColor(Color.WHITE);

        speak(vocab.word);

        btnSpeak.setOnClickListener(view -> speak(vocab.word));
        btnNext.setOnClickListener(view -> {
            dialog.dismiss();
            showQuestion();
        });

        dialog.setCancelable(false);
        dialog.show();
    }

    private void speak(String text) {
        if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, null);
    }

    private void finalizeSession() {
        playSound(R.raw.complete);
        long endTime = System.currentTimeMillis();
        int correctCount = 0;
        List<Vocab> correctList = new ArrayList<>();
        List<Vocab> incorrectList = new ArrayList<>();

        for (Pair<Vocab, Boolean> res : sessionResults) {
            Vocab v = res.first;
            if (res.second) {
                correctCount++;
                correctList.add(v);
            } else {
                incorrectList.add(v);
            }
            if (selectedLevel == 0) {
                v.level = res.second ? Math.min(v.level + 1, 5) : 1;
                v.nextReview = endTime + SPACING_INTERVALS[v.level];
                db.vocabDao().update(v);
            }
        }
        showSummaryDialog(correctCount, sessionResults.size() - correctCount, correctList, incorrectList);
    }

    private void showSummaryDialog(int correct, int incorrect, List<Vocab> correctList, List<Vocab> incorrectList) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View v = getLayoutInflater().inflate(R.layout.dialog_quiz_summary, null);
        dialog.setContentView(v);

        CircularProgressIndicator progressCorrect = v.findViewById(R.id.progressCorrect);
        TextView txtPercent = v.findViewById(R.id.txtSummaryPercent);
        TextView txtCorrect = v.findViewById(R.id.txtSummaryCorrect);
        TextView txtIncorrect = v.findViewById(R.id.txtSummaryIncorrect);
        LinearLayout layoutCorrect = v.findViewById(R.id.layoutCorrectList);
        LinearLayout layoutIncorrect = v.findViewById(R.id.layoutIncorrectList);
        Button btnFinish = v.findViewById(R.id.btnFinishSummary);
        Button btnExport = v.findViewById(R.id.btnExportSummary);

        int total = correct + incorrect;
        int percent = total > 0 ? (correct * 100 / total) : 0;

        txtPercent.setText(percent + "%");
        txtCorrect.setText(correct + " từ");
        txtIncorrect.setText(incorrect + " từ");
        if (progressCorrect != null) progressCorrect.setProgress(percent);

        for (Vocab voc : incorrectList) addSummaryRow(layoutIncorrect, "❌", voc);
        for (Vocab voc : correctList) addSummaryRow(layoutCorrect, "✅", voc);

        btnExport.setOnClickListener(view -> exportQuizResult(correctList, incorrectList));
        
        btnFinish.setOnClickListener(view -> {
            dialog.dismiss();
            finish();
        });
        dialog.setCancelable(false);
        dialog.show();
    }

    private void exportQuizResult(List<Vocab> correct, List<Vocab> incorrect) {
        StringBuilder sb = new StringBuilder();
        String date = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(new Date());
        
        sb.append("KẾT QUẢ ÔN TẬP MOCHI KOREAN\n");
        sb.append("Thời gian: ").append(date).append("\n");
        sb.append("Tỷ lệ chính xác: ").append(correct.size() * 100 / (correct.size() + incorrect.size())).append("%\n");
        sb.append("---------------------------------\n\n");

        sb.append("[ DANH SÁCH TỪ SAI (").append(incorrect.size()).append(") ]\n");
        for (Vocab v : incorrect) {
            sb.append("❌ ").append(v.word).append(" : ").append(v.meaning).append("\n");
        }

        sb.append("\n[ DANH SÁCH TỪ ĐÚNG (").append(correct.size()).append(") ]\n");
        for (Vocab v : correct) {
            sb.append("✅ ").append(v.word).append(" : ").append(v.meaning).append("\n");
        }

        try {
            File cachePath = new File(getCacheDir(), "exports");
            cachePath.mkdirs();
            File file = new File(cachePath, "KetQuaOnTap.txt");
            FileOutputStream stream = new FileOutputStream(file);
            stream.write(sb.toString().getBytes());
            stream.close();

            Uri contentUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            shareIntent.setDataAndType(contentUri, getContentResolver().getType(contentUri));
            shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
            shareIntent.setType("text/plain");
            startActivity(Intent.createChooser(shareIntent, "Xuất kết quả ôn tập:"));
        } catch (IOException e) {
            e.printStackTrace();
            Toast.makeText(this, "Lỗi khi xuất file!", Toast.LENGTH_SHORT).show();
        }
    }

    private void addSummaryRow(LinearLayout parent, String icon, Vocab voc) {
        View row = getLayoutInflater().inflate(R.layout.item_summary_row, parent, false);
        ((TextView)row.findViewById(R.id.txtStatusIcon)).setText(icon);
        ((TextView)row.findViewById(R.id.txtRowWord)).setText(voc.word);
        ((TextView)row.findViewById(R.id.txtRowMeaning)).setText(voc.meaning);
        row.findViewById(R.id.btnRevealRow).setVisibility(View.GONE);
        parent.addView(row);
    }

    private void setupHint(Vocab target) {
        View layoutHint = findViewById(R.id.layoutQuizHint);
        if (target.example != null && !target.example.isEmpty()) {
            layoutHint.setVisibility(View.VISIBLE);
            ((TextView)findViewById(R.id.txtQuizExample)).setText(target.example.replace(target.word, "___"));
            if (target.exampleTranslation != null) ((TextView)findViewById(R.id.txtQuizExTranslation)).setText("(" + target.exampleTranslation + ")");
        } else {
            layoutHint.setVisibility(View.GONE);
        }
    }

    private void setupMultipleChoice(Vocab target) {
        List<Vocab> all = db.vocabDao().getAll();
        List<String> options = new ArrayList<>();
        options.add(target.meaning);
        Collections.shuffle(all);
        for (Vocab v : all) if (!v.meaning.equals(target.meaning) && options.size() < 4) options.add(v.meaning);
        while (options.size() < 4) options.add("...");
        Collections.shuffle(options);
        
        int[] btnIds = {R.id.btnOpt1, R.id.btnOpt2, R.id.btnOpt3, R.id.btnOpt4};
        for (int i = 0; i < 4; i++) {
            Button btn = findViewById(btnIds[i]);
            final String opt = options.get(i);
            btn.setText(opt);
            btn.setOnClickListener(v -> {
                boolean isCorrect = opt.equals(target.meaning);
                handleResult(target, isCorrect, opt);
            });
        }
    }

    private String getWrongMeaning(String correct) {
        List<Vocab> all = db.vocabDao().getAll();
        for (Vocab v : all) if (!v.meaning.equals(correct)) return v.meaning;
        return "...";
    }

    private void showExitConfirm() {
        if (sessionDone == 0) {
            finish();
            return;
        }
        
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Kết thúc sớm?")
                .setMessage("Bạn có muốn dừng bài kiểm tra tại đây? Những từ đã ôn sẽ được lưu kết quả.")
                .setPositiveButton("Kết thúc và Lưu", (dialog, which) -> finalizeSession())
                .setNegativeButton("Hủy", null)
                .show();
    }

    @Override
    public void onBackPressed() {
        showExitConfirm();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
