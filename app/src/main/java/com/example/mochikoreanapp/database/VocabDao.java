package com.example.mochikoreanapp.database;
import androidx.room.*;
import java.util.List;

@Dao
public interface VocabDao {
    @Insert void insertAll(List<Vocab> vocabs);
    @Update void update(Vocab vocab);
    @Query("SELECT * FROM vocab_table") List<Vocab> getAll();
    @Query("SELECT word FROM vocab_table") List<String> getAllWords();
    @Query("SELECT * FROM vocab_table WHERE nextReview <= :now") List<Vocab> getReady(long now);
    @Query("SELECT COUNT(*) FROM vocab_table WHERE level = :lvl") int countByLevel(int lvl);
    @Query("SELECT MIN(nextReview) FROM vocab_table WHERE nextReview > :currentTime")
    Long getNextGoldenTime(long currentTime);
    
    @Query("SELECT COUNT(*) FROM vocab_table WHERE nextReview <= :time")
    int countReadyAt(long time);

    @Delete
    void delete(Vocab vocab);
    @Query("SELECT * FROM vocab_table WHERE level = :lvl")
    List<Vocab> getVocabsByLevel(int lvl);
}
