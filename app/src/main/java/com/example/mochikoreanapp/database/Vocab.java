package com.example.mochikoreanapp.database;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "vocab_table")
public class Vocab {
    @PrimaryKey(autoGenerate = true) public int id;
    public String word;    // Tiếng Hàn
    public String meaning; // Tiếng Việt
    public String example;
    public String exampleTranslation;
    public int level = 1;
    public long nextReview;
}
