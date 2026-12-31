-- A readable fingerprint of the schema, for `mise db:check-schema`: one sorted line per object, so two identical
-- schemas give identical outputs and `diff` shows what differs.
--
-- Column defaults are left out on purpose: those of BIGSERIAL columns name their sequence, which can differ between
-- two databases of the same schema.
SELECT 'colonne  ' || table_name || '.' || column_name
       || ' ' || data_type
       || COALESCE('(' || character_maximum_length || ')', '')
       || CASE WHEN is_nullable = 'YES' THEN ' NULL' ELSE ' NOT NULL' END
       || CASE WHEN (table_name LIKE 'social\_%' OR table_name LIKE 'dm\_%') AND column_default IS NOT NULL AND column_name <> 'id' THEN
              ' default=' || column_default
          ELSE '' END
  FROM information_schema.columns
 WHERE table_schema = 'public'

UNION ALL

SELECT 'index    ' || tablename || '.' || indexname
       || CASE WHEN tablename LIKE 'social\_%' OR tablename LIKE 'dm\_%' THEN ' ' || indexdef ELSE '' END
  FROM pg_indexes
 WHERE schemaname = 'public'

UNION ALL

-- contype is "char", not text: without the cast, PostgreSQL cannot choose an || operator and rejects the query.
SELECT 'contrainte ' || rel.relname || '.' || con.conname || ' ' || con.contype::text
       || CASE WHEN rel.relname IN ('users', 'chapter_comment', 'passage_annotation') OR rel.relname LIKE 'social\_%' OR rel.relname LIKE 'dm\_%' THEN ' ' || pg_get_constraintdef(con.oid) ELSE '' END
  FROM pg_constraint con
  JOIN pg_class rel ON rel.oid = con.conrelid
  JOIN pg_namespace nsp ON nsp.oid = rel.relnamespace
 WHERE nsp.nspname = 'public'

UNION ALL

SELECT 'function ' || regexp_replace(pg_get_functiondef(p.oid), '[[:space:]]+', ' ', 'g')
  FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
 WHERE n.nspname = 'public' AND (p.proname LIKE 'social\_%' OR p.proname = 'bind_quote_print')

UNION ALL

SELECT 'trigger  ' || pg_get_triggerdef(t.oid)
  FROM pg_trigger t JOIN pg_class c ON c.oid = t.tgrelid JOIN pg_namespace n ON n.oid = c.relnamespace
 WHERE n.nspname = 'public' AND NOT t.tgisinternal AND t.tgname LIKE 'social\_%'

UNION ALL

SELECT 'migration ' || name FROM schema_migration

 ORDER BY 1;
