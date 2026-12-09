\timing off
\o /dev/null
CREATE TEMP TABLE q AS SELECT embedding AS v FROM policy_embeddings WHERE policy_id = (SELECT min(policy_id) FROM policy_embeddings);
\o
EXPLAIN (ANALYZE, BUFFERS, COSTS OFF)
SELECT e.policy_id FROM policy_embeddings e JOIN policies p ON p.id = e.policy_id, q
WHERE p.archived_at IS NULL ORDER BY e.embedding <=> q.v LIMIT 20;
