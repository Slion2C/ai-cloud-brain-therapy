SET NAMES utf8mb4;

UPDATE rag_knowledge
SET vector_synced = FALSE
WHERE vector_synced IS NULL;

ALTER TABLE rag_knowledge
  MODIFY vector_synced BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE rag_knowledge
  MODIFY enabled BOOLEAN NOT NULL DEFAULT TRUE;

DELETE rk
FROM rag_knowledge rk
JOIN (
  SELECT id
  FROM (
    SELECT older.id
    FROM rag_knowledge older
    JOIN rag_knowledge keeper
      ON older.scene <=> keeper.scene
     AND older.primary_keyword <=> keeper.primary_keyword
     AND (
          COALESCE(keeper.priority, 0) > COALESCE(older.priority, 0)
       OR (COALESCE(keeper.priority, 0) = COALESCE(older.priority, 0) AND keeper.id < older.id)
     )
  ) duplicate_rows
) doomed ON rk.id = doomed.id;

CREATE UNIQUE INDEX uk_rag_knowledge_scene_keyword
  ON rag_knowledge (scene, primary_keyword);
