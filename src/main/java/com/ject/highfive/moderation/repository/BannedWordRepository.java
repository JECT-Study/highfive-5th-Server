package com.ject.highfive.moderation.repository;

import com.ject.highfive.moderation.entity.BannedWord;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BannedWordRepository extends JpaRepository<BannedWord, Long> {

  @Query("select w.word from BannedWord w")
  List<String> findAllWords();
}
