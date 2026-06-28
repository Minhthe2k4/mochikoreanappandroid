package com.example.mochikoreanapp.ui;

import android.graphics.Color;
import android.view.*;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.mochikoreanapp.R;
import com.example.mochikoreanapp.database.Vocab;
import com.google.android.material.card.MaterialCardView;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class VocabAdapter extends RecyclerView.Adapter<VocabAdapter.VocabViewHolder> {

    private List<Vocab> vocabList;
    private OnActionClickListener listener;
    private boolean hideKorean = false;
    private boolean hideMeaning = false;
    private Set<Integer> revealedIds = new HashSet<>(); // Lưu các ID được mở thủ công

    public interface OnActionClickListener {
        void onDeleteClick(Vocab vocab);
        void onEditClick(Vocab vocab);
    }

    public VocabAdapter(List<Vocab> vocabList, OnActionClickListener listener) {
        this.vocabList = vocabList;
        this.listener = listener;
    }

    public void setHideKorean(boolean hide) {
        this.hideKorean = hide;
        revealedIds.clear(); // Reset khi đổi chế độ
        notifyDataSetChanged();
    }

    public void setHideMeaning(boolean hide) {
        this.hideMeaning = hide;
        revealedIds.clear(); // Reset khi đổi chế độ
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VocabViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_vocab_card, parent, false);
        return new VocabViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull VocabViewHolder holder, int position) {
        Vocab vocab = vocabList.get(position);
        
        holder.txtWord.setText(vocab.word);
        holder.txtMeaning.setText(vocab.meaning);
        
        boolean isRevealed = revealedIds.contains(vocab.id);

        // Xử lý hiển thị dựa trên Checkbox và trạng thái mở thủ công
        if (hideKorean) {
            holder.txtWord.setVisibility(isRevealed ? View.VISIBLE : View.INVISIBLE);
        } else {
            holder.txtWord.setVisibility(View.VISIBLE);
        }

        if (hideMeaning) {
            holder.txtMeaning.setVisibility(isRevealed ? View.VISIBLE : View.INVISIBLE);
        } else {
            holder.txtMeaning.setVisibility(View.VISIBLE);
        }

        // Hiện nút Reveal nếu có nội dung bị ẩn
        if (hideKorean || hideMeaning) {
            holder.btnReveal.setVisibility(View.VISIBLE);
            holder.btnReveal.setImageResource(isRevealed ? android.R.drawable.ic_menu_close_clear_cancel : android.R.drawable.ic_menu_view);
        } else {
            holder.btnReveal.setVisibility(View.GONE);
        }

        holder.txtLevel.setText("LV" + vocab.level);

        int color;
        switch (vocab.level) {
            case 1: color = Color.parseColor("#FF5252"); break;
            case 2: color = Color.parseColor("#FFC107"); break;
            case 3: color = Color.parseColor("#4FC3F7"); break;
            case 4: color = Color.parseColor("#2196F3"); break;
            case 5: color = Color.parseColor("#4CAF50"); break;
            default: color = Color.GRAY;
        }
        holder.cardBg.setCardBackgroundColor(color);
        holder.txtLevel.setTextColor(color);

        holder.btnDelete.setOnClickListener(v -> listener.onDeleteClick(vocab));
        holder.btnEdit.setOnClickListener(v -> listener.onEditClick(vocab));
        
        holder.btnReveal.setOnClickListener(v -> {
            if (revealedIds.contains(vocab.id)) {
                revealedIds.remove(vocab.id);
            } else {
                revealedIds.add(vocab.id);
            }
            notifyItemChanged(position);
        });
    }

    @Override
    public int getItemCount() {
        return vocabList.size();
    }

    public static class VocabViewHolder extends RecyclerView.ViewHolder {
        TextView txtWord, txtMeaning, txtLevel;
        MaterialCardView cardBg;
        ImageButton btnDelete, btnEdit, btnReveal;

        public VocabViewHolder(@NonNull View itemView) {
            super(itemView);
            txtWord = itemView.findViewById(R.id.txtWord);
            txtMeaning = itemView.findViewById(R.id.txtMeaning);
            txtLevel = itemView.findViewById(R.id.txtLevelCircle);
            cardBg = itemView.findViewById(R.id.cardBg);
            btnDelete = itemView.findViewById(R.id.btnDelete);
            btnEdit = itemView.findViewById(R.id.btnEdit);
            btnReveal = itemView.findViewById(R.id.btnReveal);
        }
    }

    public void updateData(List<Vocab> newList) {
        this.vocabList = newList;
        notifyDataSetChanged();
    }
}
