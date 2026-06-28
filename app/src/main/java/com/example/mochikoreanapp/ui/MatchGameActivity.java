package com.example.mochikoreanapp.ui;

import android.graphics.Color;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.gridlayout.widget.GridLayout;

import com.example.mochikoreanapp.R;
import com.example.mochikoreanapp.database.AppDatabase;
import com.example.mochikoreanapp.database.Vocab;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class MatchGameActivity extends AppCompatActivity {

    private GridLayout gridLayout;
    private TextView txtTimer;
    private List<MatchCard> cardList = new ArrayList<>();
    private MatchCard firstSelectedCard = null;
    private int matchedPairs = 0;
    private long startTime = 0L;
    private Handler timerHandler = new Handler();
    private int selectedLevel = 0;
    private int matchCountPerRound = 6;
    private int totalWordsLimit = -1;
    private int totalWordsRemainingInSession = 0;

    private List<Vocab> sessionVocabPool = new ArrayList<>();
    
    private MediaPlayer bgPlayer;
    private boolean isSoundOn = true;
    private ImageButton btnToggleSound;

    private Runnable timerRunnable = new Runnable() {
        @Override
        public void run() {
            long millis = SystemClock.uptimeMillis() - startTime;
            double seconds = millis / 1000.0;
            txtTimer.setText(String.format(Locale.getDefault(), "%.1f giây", seconds));
            timerHandler.postDelayed(this, 100);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_match_game);

        selectedLevel = getIntent().getIntExtra("SELECTED_LEVEL", 0);
        matchCountPerRound = getIntent().getIntExtra("MATCH_COUNT", 6);
        totalWordsLimit = getIntent().getIntExtra("TOTAL_COUNT", -1);

        gridLayout = findViewById(R.id.matchGrid);
        txtTimer = findViewById(R.id.txtTimer);
        btnToggleSound = findViewById(R.id.btnToggleSound);
        
        gridLayout.setColumnCount(3);

        findViewById(R.id.btnBackMatch).setOnClickListener(v -> showExitConfirm());
        findViewById(R.id.btnResetGame).setOnClickListener(v -> {
            sessionVocabPool.clear();
            startGame();
        });

        btnToggleSound.setOnClickListener(v -> toggleSound());

        initBackgroundMusic();
        startGame();
    }

    private void initBackgroundMusic() {
        try {
            bgPlayer = MediaPlayer.create(this, R.raw.sounduringgame);
            if (bgPlayer != null) {
                bgPlayer.setLooping(true);
                bgPlayer.setVolume(0.5f, 0.5f);
                if (isSoundOn) bgPlayer.start();
            }
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void toggleSound() {
        isSoundOn = !isSoundOn;
        if (isSoundOn) {
            btnToggleSound.setImageResource(R.drawable.ic_volume_up);
            if (bgPlayer != null && !bgPlayer.isPlaying()) bgPlayer.start();
        } else {
            btnToggleSound.setImageResource(android.R.drawable.ic_lock_silent_mode);
            if (bgPlayer != null && bgPlayer.isPlaying()) bgPlayer.pause();
        }
    }

    private void playSound(int resId) {
        if (!isSoundOn) return;
        try {
            MediaPlayer mp = MediaPlayer.create(this, resId);
            if (mp != null) {
                mp.setOnCompletionListener(MediaPlayer::release);
                mp.start();
            }
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void startGame() {
        gridLayout.removeAllViews();
        cardList.clear();
        firstSelectedCard = null;
        matchedPairs = 0;
        startTime = SystemClock.uptimeMillis();
        timerHandler.removeCallbacks(timerRunnable);
        timerHandler.postDelayed(timerRunnable, 0);

        List<Vocab> selected = pickUniquePairsFromPool();
        if (selected == null || selected.isEmpty()) return;

        for (Vocab v : selected) {
            cardList.add(new MatchCard(v.word, v.id, true));
            cardList.add(new MatchCard(v.meaning, v.id, false));
        }
        
        Collections.shuffle(cardList);

        for (MatchCard card : cardList) {
            View cardView = LayoutInflater.from(this).inflate(R.layout.item_match_card, gridLayout, false);
            TextView txtContent = cardView.findViewById(R.id.txtMatchContent);
            MaterialCardView root = cardView.findViewById(R.id.matchCardRoot);

            txtContent.setText(card.content);
            if (card.isKorean) {
                txtContent.setTextSize(18);
                txtContent.setTypeface(null, android.graphics.Typeface.BOLD);
            } else {
                txtContent.setTextSize(10);
            }

            card.view = root;
            root.setOnClickListener(v -> onCardClicked(card));
            gridLayout.addView(cardView);
        }
    }

    private List<Vocab> pickUniquePairsFromPool() {
        // Khởi tạo pool từ vựng cho toàn bộ phiên chơi nếu pool đang trống
        if (sessionVocabPool.isEmpty()) {
            List<Vocab> allFromDb;
            if (selectedLevel == 0) {
                allFromDb = AppDatabase.getInstance(this).vocabDao().getAll();
            } else {
                allFromDb = AppDatabase.getInstance(this).vocabDao().getVocabsByLevel(selectedLevel);
            }

            if (allFromDb.isEmpty()) {
                Toast.makeText(this, "Không có từ vựng!", Toast.LENGTH_SHORT).show();
                finish(); return null;
            }

            Collections.shuffle(allFromDb);
            
            // Giới hạn pool theo lựa chọn của người dùng (nếu có)
            if (totalWordsLimit > 0) {
                int limit = Math.min(totalWordsLimit, allFromDb.size());
                sessionVocabPool = new ArrayList<>(allFromDb.subList(0, limit));
            } else {
                sessionVocabPool = new ArrayList<>(allFromDb);
            }
        }

        // Lấy số từ cho lượt này (round)
        List<Vocab> pickedRound = new ArrayList<>();
        int countToPick = Math.min(matchCountPerRound, sessionVocabPool.size());
        
        for (int i = 0; i < countToPick; i++) {
            pickedRound.add(sessionVocabPool.remove(0));
        }

        if (pickedRound.isEmpty()) {
            Toast.makeText(this, "Bạn đã hoàn thành phiên ôn tập này!", Toast.LENGTH_LONG).show();
            finish();
            return null;
        }

        return pickedRound;
    }

    private void onCardClicked(MatchCard selectedCard) {
        if (selectedCard.isMatched || selectedCard == firstSelectedCard) return;

        selectedCard.view.setStrokeColor(Color.parseColor("#5C6BC0"));
        selectedCard.view.setStrokeWidth(4);
        selectedCard.view.setCardBackgroundColor(Color.parseColor("#F0F2FF"));

        if (firstSelectedCard == null) {
            firstSelectedCard = selectedCard;
        } else {
            if (firstSelectedCard.vocabId == selectedCard.vocabId) {
                playSound(R.raw.correct);
                matchedPairs++;
                firstSelectedCard.isMatched = true;
                selectedCard.isMatched = true;

                final MatchCard c1 = firstSelectedCard;
                final MatchCard c2 = selectedCard;
                
                new Handler().postDelayed(() -> {
                    c1.view.setVisibility(View.INVISIBLE);
                    c2.view.setVisibility(View.INVISIBLE);
                }, 300);

                // Khi ghép hết các cặp trong lượt này
                if (matchedPairs == gridLayout.getChildCount() / 2) {
                    timerHandler.removeCallbacks(timerRunnable);
                    playSound(R.raw.complete);
                    
                    if (sessionVocabPool.isEmpty()) {
                        Toast.makeText(this, "Thắng rồi! 🎉 Đã hoàn thành toàn bộ mục tiêu.", Toast.LENGTH_LONG).show();
                        new Handler().postDelayed(this::finish, 1500);
                    } else {
                        Toast.makeText(this, "Thắng rồi! 🎉 Còn lại " + sessionVocabPool.size() + " từ trong phiên này.", Toast.LENGTH_LONG).show();
                        // Tự động bắt đầu lượt tiếp theo sau 1 giây
                        new Handler().postDelayed(this::startGame, 1000);
                    }
                }
                firstSelectedCard = null;
            } else {
                playSound(R.raw.wrong);
                final MatchCard c1 = firstSelectedCard;
                final MatchCard c2 = selectedCard;
                c2.view.setStrokeColor(Color.RED);

                new Handler().postDelayed(() -> {
                    c1.view.setStrokeColor(Color.parseColor("#D1D9E6"));
                    c1.view.setStrokeWidth(2);
                    c1.view.setCardBackgroundColor(Color.WHITE);
                    c2.view.setStrokeColor(Color.parseColor("#D1D9E6"));
                    c2.view.setStrokeWidth(2);
                    c2.view.setCardBackgroundColor(Color.WHITE);
                }, 500);
                firstSelectedCard = null;
            }
        }
    }

    private void showExitConfirm() {
        if (matchedPairs == 0 && sessionVocabPool.size() == (totalWordsLimit > 0 ? totalWordsLimit : -1)) {
            finish();
            return;
        }
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Thoát trò chơi?")
                .setMessage("Bạn có chắc chắn muốn thoát? Tiến độ hiện tại sẽ không được lưu.")
                .setPositiveButton("Thoát", (dialog, which) -> finish())
                .setNegativeButton("Ở lại", null)
                .show();
    }

    @Override
    public void onBackPressed() {
        showExitConfirm();
    }

    private static class MatchCard {
        String content;
        int vocabId;
        boolean isKorean;
        boolean isMatched = false;
        MaterialCardView view;

        MatchCard(String content, int vocabId, boolean isKorean) {
            this.content = content;
            this.vocabId = vocabId;
            this.isKorean = isKorean;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (bgPlayer != null && bgPlayer.isPlaying()) bgPlayer.pause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isSoundOn && bgPlayer != null && !bgPlayer.isPlaying()) bgPlayer.start();
    }

    @Override
    protected void onDestroy() {
        timerHandler.removeCallbacks(timerRunnable);
        if (bgPlayer != null) {
            bgPlayer.stop();
            bgPlayer.release();
            bgPlayer = null;
        }
        super.onDestroy();
    }
}
