package com.example.mochikoreanapp.ui;

import android.animation.Animator;
import android.animation.AnimatorInflater;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.mochikoreanapp.R;
import com.example.mochikoreanapp.database.AppDatabase;
import com.example.mochikoreanapp.database.Vocab;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class FlashcardActivity extends AppCompatActivity {
    private List<Vocab> vocabList;
    private int currentIndex = 0;
    private boolean isFrontShowing = true;
    private boolean isKoreanFirst = true;
    private TextToSpeech tts;
    private AppDatabase db;
    private GestureDetector gestureDetector;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_flashcard_study);

        db = AppDatabase.getInstance(this);
        int level = getIntent().getIntExtra("SELECTED_LEVEL", 1);
        vocabList = db.vocabDao().getVocabsByLevel(level);

        View cardContainer = findViewById(R.id.cardContainer);
        if (cardContainer != null) {
            float scale = getResources().getDisplayMetrics().density;
            cardContainer.setCameraDistance(8000 * scale);
        }

        if (vocabList == null || vocabList.isEmpty()) {
            Toast.makeText(this, "Cấp độ này chưa có từ vựng!", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        initTTS();
        initViews();
        showCard();
    }

    private void initTTS() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) tts.setLanguage(Locale.KOREAN);
        });
    }

    private void initViews() {
        View cardContainer = findViewById(R.id.cardContainer);
        gestureDetector = new GestureDetector(this, new SwipeGestureListener());
        
        if (cardContainer != null) {
            cardContainer.setOnTouchListener((v, event) -> {
                gestureDetector.onTouchEvent(event);
                return true;
            });
        }

        findViewById(R.id.btnShuffle).setOnClickListener(v -> {
            Collections.shuffle(vocabList);
            currentIndex = 0;
            showCardWithAnimation(true);
            Toast.makeText(this, "Đã tráo thứ tự thẻ! 🔀", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnSwitchSide).setOnClickListener(v -> {
            isKoreanFirst = !isKoreanFirst;
            showCard();
            String msg = isKoreanFirst ? "Chế độ: Hàn -> Việt" : "Chế độ: Việt -> Hàn";
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnFlashSpeak).setOnClickListener(v -> {
            if (vocabList.isEmpty()) return;
            String text = vocabList.get(currentIndex).word;
            if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, null);
        });
    }

    private class SwipeGestureListener extends GestureDetector.SimpleOnGestureListener {
        private static final int SWIPE_THRESHOLD = 60; 
        private static final int SWIPE_VELOCITY_THRESHOLD = 60;

        @Override
        public boolean onDown(MotionEvent e) {
            return true;
        }

        @Override
        public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
            if (e1 == null || e2 == null) return false;
            float diffX = e2.getX() - e1.getX();
            float diffY = e2.getY() - e1.getY();
            
            // Xử lý vuốt ngang
            if (Math.abs(diffX) > Math.abs(diffY) && 
                Math.abs(diffX) > SWIPE_THRESHOLD && 
                Math.abs(velocityX) > SWIPE_VELOCITY_THRESHOLD) {
                
                if (diffX > 0) {
                    currentIndex = (currentIndex - 1 + vocabList.size()) % vocabList.size();
                    showCardWithAnimation(false);
                } else {
                    currentIndex = (currentIndex + 1) % vocabList.size();
                    showCardWithAnimation(true);
                }
                return true;
            }
            return false;
        }

        @Override
        public boolean onSingleTapUp(MotionEvent e) {
            // Kiểm tra click vào nút loa thủ công
            View speakBtn = findViewById(R.id.btnFlashSpeak);
            if (speakBtn != null && speakBtn.getVisibility() == View.VISIBLE && isFrontShowing) {
                float x = e.getX();
                float y = e.getY();
                if (x > speakBtn.getLeft() && x < speakBtn.getRight() &&
                    y > speakBtn.getTop() && y < speakBtn.getBottom()) {
                    speakBtn.performClick();
                    return true;
                }
            }
            flipCard();
            return true;
        }
    }

    private void showCardWithAnimation(boolean isNext) {
        View card = findViewById(R.id.cardContainer);
        if (card == null) return;

        float moveOffset = card.getWidth() / 4f; 
        if (moveOffset == 0) moveOffset = 200f;

        float finalMoveOffset = moveOffset;
        float finalMoveOffset1 = moveOffset;
        card.animate()
                .translationX(isNext ? -moveOffset : moveOffset)
                .alpha(0f)
                .setDuration(150)
                .withEndAction(() -> {
                    showCard();
                    card.setTranslationX(isNext ? finalMoveOffset : -finalMoveOffset1);
                    card.animate()
                            .translationX(0)
                            .alpha(1f)
                            .setDuration(150)
                            .start();
                }).start();
    }

    private void showCard() {
        if (vocabList == null || vocabList.isEmpty()) return;
        Vocab v = vocabList.get(currentIndex);

        isFrontShowing = true;
        View front = findViewById(R.id.layoutFront);
        View back = findViewById(R.id.layoutBack);
        View card = findViewById(R.id.cardContainer);
        
        if (front != null) front.setVisibility(View.VISIBLE);
        if (back != null) { back.setVisibility(View.GONE); back.setRotationY(0f); }
        if (card != null) { card.setRotationY(0f); card.setTranslationX(0f); card.setAlpha(1.0f); }

        TextView txtFront = findViewById(R.id.txtFlashWord);
        TextView txtPhonetic = findViewById(R.id.txtFlashPhonetic);
        TextView txtExFront = findViewById(R.id.txtFlashExampleFront);
        
        TextView txtWordBack = findViewById(R.id.txtFlashWordBack);
        TextView txtMeaningBack = findViewById(R.id.txtFlashMeaning);
        TextView txtExBack = findViewById(R.id.txtFlashExampleBack);
        TextView txtTransBack = findViewById(R.id.txtFlashExTranslation);

        if (isKoreanFirst) {
            // Mặt trước: Tiếng Hàn + Ví dụ ẩn từ
            if (txtFront != null) txtFront.setText(v.word);
            if (txtPhonetic != null) {
                txtPhonetic.setVisibility(View.VISIBLE);
                txtPhonetic.setText("[" + v.word + "]"); 
            }
            if (v.example != null && !v.example.isEmpty()) {
                if (txtExFront != null) {
                    txtExFront.setVisibility(View.VISIBLE);
                    txtExFront.setText(v.example.replace(v.word, "___"));
                }
            } else {
                if (txtExFront != null) txtExFront.setVisibility(View.GONE);
            }

            // Mặt sau: Tiếng Hàn + Nghĩa + Ví dụ đầy đủ + Dịch
            if (txtWordBack != null) txtWordBack.setText(v.word);
            if (txtMeaningBack != null) txtMeaningBack.setText(v.meaning);
            if (v.example != null && !v.example.isEmpty()) {
                if (txtExBack != null) {
                    txtExBack.setVisibility(View.VISIBLE);
                    txtExBack.setText(v.example);
                }
                if (txtTransBack != null && v.exampleTranslation != null) {
                    txtTransBack.setVisibility(View.VISIBLE);
                    txtTransBack.setText("(" + v.exampleTranslation + ")");
                }
            } else {
                if (txtExBack != null) txtExBack.setVisibility(View.GONE);
                if (txtTransBack != null) txtTransBack.setVisibility(View.GONE);
            }
        } else {
            // Chế độ Việt -> Hàn (Ngược lại)
            if (txtFront != null) txtFront.setText(v.meaning);
            if (txtPhonetic != null) txtPhonetic.setVisibility(View.GONE);
            if (txtExFront != null) txtExFront.setVisibility(View.GONE);

            if (txtWordBack != null) txtWordBack.setText(v.word);
            if (txtMeaningBack != null) txtMeaningBack.setText(v.word); // Word is answer
            if (v.example != null && !v.example.isEmpty()) {
                if (txtExBack != null) {
                    txtExBack.setVisibility(View.VISIBLE);
                    txtExBack.setText(v.example);
                }
                if (txtTransBack != null) {
                    txtTransBack.setVisibility(View.VISIBLE);
                    txtTransBack.setText("(" + v.exampleTranslation + ")");
                }
            }
        }
    }

    private void flipCard() {
        final View front = findViewById(R.id.layoutFront);
        final View back = findViewById(R.id.layoutBack);
        final View card = findViewById(R.id.cardContainer);

        if (front == null || back == null || card == null) return;

        AnimatorSet outAnim = (AnimatorSet) AnimatorInflater.loadAnimator(this, R.animator.card_flip_out);
        AnimatorSet inAnim = (AnimatorSet) AnimatorInflater.loadAnimator(this, R.animator.card_flip_in);

        outAnim.setTarget(card);
        inAnim.setTarget(card);

        outAnim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (isFrontShowing) {
                    front.setVisibility(View.GONE);
                    back.setVisibility(View.VISIBLE);
                } else {
                    front.setVisibility(View.VISIBLE);
                    back.setVisibility(View.GONE);
                }
                isFrontShowing = !isFrontShowing;
                inAnim.start();
            }
        });
        outAnim.start();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
