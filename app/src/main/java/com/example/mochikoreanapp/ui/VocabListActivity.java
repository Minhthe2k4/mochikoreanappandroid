package com.example.mochikoreanapp.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.mochikoreanapp.R;
import com.example.mochikoreanapp.database.AppDatabase;
import com.example.mochikoreanapp.database.Vocab;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import java.util.ArrayList;
import java.util.List;

public class VocabListActivity extends AppCompatActivity {
    private AppDatabase db;
    private int selectedLevel;
    private VocabAdapter adapter;
    private List<Vocab> fullList = new ArrayList<>(); // Danh sách gốc để lọc

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_vocab_list);

        db = AppDatabase.getInstance(this);
        selectedLevel = getIntent().getIntExtra("SELECTED_LEVEL", 0);

        Toolbar toolbar = findViewById(R.id.toolbarList);
        if (toolbar != null) {
            setSupportActionBar(toolbar);
            toolbar.setNavigationOnClickListener(v -> finish());
        }

        initSearch();
        initDisplayControls();
        initLevelActions();
        loadData();
    }

    private void initSearch() {
        EditText editSearch = findViewById(R.id.editSearchVocab);
        if (editSearch != null) {
            editSearch.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    filter(s.toString());
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }
    }

    private void initDisplayControls() {
        CheckBox cbHideKorean = findViewById(R.id.cbHideKorean);
        CheckBox cbHideMeaning = findViewById(R.id.cbHideMeaning);

        if (cbHideKorean != null) {
            cbHideKorean.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (adapter != null) adapter.setHideKorean(isChecked);
            });
        }

        if (cbHideMeaning != null) {
            cbHideMeaning.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (adapter != null) adapter.setHideMeaning(isChecked);
            });
        }
    }

    private void initLevelActions() {
        View layoutActions = findViewById(R.id.levelActionsLayout);
        Button btnQuiz = findViewById(R.id.btnLevelQuiz);
        Button btnMatch = findViewById(R.id.btnLevelMatch);

        if (selectedLevel > 0) {
            if (layoutActions != null) layoutActions.setVisibility(View.VISIBLE);
            
            if (btnQuiz != null) {
                btnQuiz.setOnClickListener(v -> {
                    if (fullList.isEmpty()) {
                        Toast.makeText(this, "Không có từ nào để kiểm tra!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Intent intent = new Intent(this, QuizActivity.class);
                    intent.putExtra("SELECTED_LEVEL", selectedLevel);
                    startActivity(intent);
                });
            }

            if (btnMatch != null) {
                btnMatch.setOnClickListener(v -> showMatchCountDialog(selectedLevel));
            }
        } else {
            if (layoutActions != null) layoutActions.setVisibility(View.GONE);
        }
    }

    private void showMatchCountDialog(int level) {
        BottomSheetDialog d = new BottomSheetDialog(this);
        View v = getLayoutInflater().inflate(R.layout.dialog_select_match_count, null);
        d.setContentView(v);

        final int[] selectedTotalCount = {12}; // Mặc định 12

        EditText editTotal = v.findViewById(R.id.editTotalCount);
        com.google.android.material.button.MaterialButton tAll = v.findViewById(R.id.btnTotalAll);
        Button btnStart = v.findViewById(R.id.btnStartMatchNow);

        tAll.setOnClickListener(view -> {
            tAll.setStrokeWidth(6);
            editTotal.setText("");
            selectedTotalCount[0] = -1;
        });

        editTotal.setOnFocusChangeListener((view, hasFocus) -> {
            if (hasFocus) tAll.setStrokeWidth(2);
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
            intent.putExtra("MATCH_COUNT", 6); // Mặc định 6 từ mỗi lượt (12 thẻ)
            intent.putExtra("TOTAL_COUNT", total);
            startActivity(intent);
            d.dismiss();
        });
        d.show();
    }

    private void filter(String query) {
        List<Vocab> filteredList = new ArrayList<>();
        String lowerCaseQuery = query.toLowerCase().trim();

        for (Vocab vocab : fullList) {
            if (vocab.word.toLowerCase().contains(lowerCaseQuery) || 
                vocab.meaning.toLowerCase().contains(lowerCaseQuery)) {
                filteredList.add(vocab);
            }
        }
        
        if (adapter != null) {
            adapter.updateData(filteredList);
        }
    }

    private void loadData() {
        if (db == null) return;
        
        if (selectedLevel == 0) {
            fullList = db.vocabDao().getAll();
            if (getSupportActionBar() != null) getSupportActionBar().setTitle("Tất cả (" + fullList.size() + ")");
        } else {
            fullList = db.vocabDao().getVocabsByLevel(selectedLevel);
            if (getSupportActionBar() != null) getSupportActionBar().setTitle("Cấp độ " + selectedLevel + " (" + fullList.size() + ")");
        }

        RecyclerView rv = findViewById(R.id.rvVocab);
        if (rv != null) {
            rv.setLayoutManager(new LinearLayoutManager(this));
            if (adapter == null) {
                adapter = new VocabAdapter(fullList, new VocabAdapter.OnActionClickListener() {
                    @Override
                    public void onDeleteClick(Vocab vocab) { showDeleteConfirm(vocab); }

                    @Override
                    public void onEditClick(Vocab vocab) { showEditDialog(vocab); }
                });
                rv.setAdapter(adapter);
            } else {
                adapter.updateData(fullList);
            }
        }
    }

    private void showEditDialog(Vocab vocab) {
        BottomSheetDialog d = new BottomSheetDialog(this);
        View v = getLayoutInflater().inflate(R.layout.dialog_import_vocab, null);
        d.setContentView(v);

        EditText ed = v.findViewById(R.id.editImportText);
        Button btnSave = v.findViewById(R.id.btnSaveImport);
        
        StringBuilder sb = new StringBuilder();
        sb.append(vocab.word).append("\n").append(vocab.meaning);
        if (vocab.example != null && !vocab.example.isEmpty()) sb.append("\n").append(vocab.example);
        if (vocab.exampleTranslation != null && !vocab.exampleTranslation.isEmpty()) sb.append("\n").append(vocab.exampleTranslation);
        
        if (ed != null) ed.setText(sb.toString());
        if (btnSave != null) {
            btnSave.setText("CẬP NHẬT THÔNG TIN");
            btnSave.setOnClickListener(view -> {
                String input = ed.getText().toString().trim();
                String[] lines = input.split("\n");
                
                if (lines.length >= 2) {
                    vocab.word = lines[0].trim();
                    vocab.meaning = lines[1].trim();
                    vocab.example = (lines.length >= 3) ? lines[2].trim() : "";
                    vocab.exampleTranslation = (lines.length >= 4) ? lines[3].trim() : "";
                    
                    db.vocabDao().update(vocab);
                    Toast.makeText(this, "Đã cập nhật!", Toast.LENGTH_SHORT).show();
                    loadData();
                    d.dismiss();
                } else {
                    Toast.makeText(this, "Vui lòng nhập ít nhất Từ và Nghĩa!", Toast.LENGTH_SHORT).show();
                }
            });
        }
        d.show();
    }

    private void showDeleteConfirm(Vocab vocab) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Xác nhận xóa")
                .setMessage("Bạn có chắc chắn muốn xóa từ '" + vocab.word + "' không?")
                .setPositiveButton("Xóa", (dialog, which) -> {
                    db.vocabDao().delete(vocab);
                    loadData();
                    Toast.makeText(this, "Đã xóa!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Hủy", null)
                .show();
    }
}
