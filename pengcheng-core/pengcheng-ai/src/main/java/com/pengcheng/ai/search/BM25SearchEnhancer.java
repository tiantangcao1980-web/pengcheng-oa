package com.pengcheng.ai.search;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * BM25 检索 Fallback。
 * <p>
 * 当向量检索（DashScope embedding）失败 / 超时 / 0 命中时，
 * 退回到本地 BM25 倒排索引检索，保证 RAG 链不中断。
 * <p>
 * 实现说明：
 * <ul>
 *   <li>纯 Java 内存版 BM25（k1=1.2, b=0.75），无外部依赖</li>
 *   <li>支持中英文混合 token（按非字母数字字符切分）</li>
 *   <li>线程安全：读写锁保护倒排索引</li>
 *   <li>由 {@code KnowledgeBaseService} 在写入向量库时同步索引文档片段</li>
 * </ul>
 *
 * @see WP-S6-C-1 RAG BM25 fallback
 */
@Slf4j
@Service
public class BM25SearchEnhancer {

    private static final double K1 = 1.2d;
    private static final double B = 0.75d;

    private final ReadWriteLock lock = new ReentrantReadWriteLock();

    /** 文档片段：docId -> {text, projectId, terms[]} */
    private final Map<String, IndexedDoc> docs = new ConcurrentHashMap<>();
    /** 倒排索引：term -> {docId -> tf} */
    private final Map<String, Map<String, Integer>> inverted = new HashMap<>();
    /** 累计文档总长（用于 avgDocLen） */
    private long totalDocLen = 0L;

    /**
     * 索引一段文本。
     *
     * @param docId     文档片段唯一标识（建议 source + chunkIndex）
     * @param text      原文
     * @param projectId 项目维度（可空，0/null 表示全局）
     */
    public void index(String docId, String text, Long projectId) {
        if (docId == null || text == null || text.isBlank()) {
            return;
        }
        List<String> tokens = tokenize(text);
        if (tokens.isEmpty()) {
            return;
        }
        lock.writeLock().lock();
        try {
            // 已存在则先移除
            removeInternal(docId);
            IndexedDoc doc = new IndexedDoc(docId, text, projectId, tokens);
            docs.put(docId, doc);
            totalDocLen += tokens.size();
            // 更新倒排
            Map<String, Integer> tfPerToken = new HashMap<>();
            for (String t : tokens) {
                tfPerToken.merge(t, 1, Integer::sum);
            }
            for (Map.Entry<String, Integer> e : tfPerToken.entrySet()) {
                inverted.computeIfAbsent(e.getKey(), k -> new HashMap<>()).put(docId, e.getValue());
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * 删除一个文档片段。
     */
    public void remove(String docId) {
        lock.writeLock().lock();
        try {
            removeInternal(docId);
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void removeInternal(String docId) {
        IndexedDoc existing = docs.remove(docId);
        if (existing == null) {
            return;
        }
        totalDocLen -= existing.terms.size();
        Set<String> uniqueTerms = new HashSet<>(existing.terms);
        for (String t : uniqueTerms) {
            Map<String, Integer> postings = inverted.get(t);
            if (postings != null) {
                postings.remove(docId);
                if (postings.isEmpty()) {
                    inverted.remove(t);
                }
            }
        }
    }

    /**
     * BM25 搜索。
     *
     * @param query     查询语句
     * @param topK      返回数量
     * @param projectId 项目维度过滤（可空，null/0 表示不过滤）
     * @return 文本列表（按相关性降序）
     */
    public List<String> search(String query, int topK, Long projectId) {
        List<String> queryTokens = tokenize(query);
        if (queryTokens.isEmpty()) {
            return List.of();
        }
        lock.readLock().lock();
        try {
            int n = docs.size();
            if (n == 0) {
                return List.of();
            }
            double avgDocLen = totalDocLen / (double) n;
            Map<String, Double> scores = new HashMap<>();
            Set<String> uniqueQ = new HashSet<>(queryTokens);
            for (String qt : uniqueQ) {
                Map<String, Integer> postings = inverted.get(qt);
                if (postings == null || postings.isEmpty()) {
                    continue;
                }
                int df = postings.size();
                // BM25 IDF 平滑公式
                double idf = Math.log(1.0d + (n - df + 0.5d) / (df + 0.5d));
                for (Map.Entry<String, Integer> e : postings.entrySet()) {
                    String docId = e.getKey();
                    IndexedDoc doc = docs.get(docId);
                    if (doc == null) continue;
                    if (projectId != null && projectId != 0L
                            && doc.projectId != null && doc.projectId != 0L
                            && !doc.projectId.equals(projectId)) {
                        continue;
                    }
                    int tf = e.getValue();
                    double dl = doc.terms.size();
                    double norm = tf * (K1 + 1)
                            / (tf + K1 * (1 - B + B * dl / Math.max(1.0d, avgDocLen)));
                    scores.merge(docId, idf * norm, Double::sum);
                }
            }
            return scores.entrySet().stream()
                    .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                    .limit(Math.max(1, topK))
                    .map(e -> docs.get(e.getKey()))
                    .filter(d -> d != null)
                    .map(d -> d.text)
                    .toList();
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * 当前索引的文档片段数（测试 / 监控用）。
     */
    public int size() {
        lock.readLock().lock();
        try {
            return docs.size();
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * 清空索引（测试 / 重建用）。
     */
    public void clear() {
        lock.writeLock().lock();
        try {
            docs.clear();
            inverted.clear();
            totalDocLen = 0;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * 简易 tokenize：按非字母数字 / 中文字符切分；单独把每个中文字当作 token，
     * 同时保留连续的英文/数字片段。
     */
    static List<String> tokenize(String text) {
        if (text == null || text.isBlank()) return List.of();
        List<String> result = new ArrayList<>();
        StringBuilder ascii = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isAsciiAlphaNum(c)) {
                ascii.append(Character.toLowerCase(c));
            } else if (isCjk(c)) {
                if (ascii.length() > 0) {
                    result.add(ascii.toString());
                    ascii.setLength(0);
                }
                result.add(String.valueOf(c));
            } else {
                if (ascii.length() > 0) {
                    result.add(ascii.toString());
                    ascii.setLength(0);
                }
            }
        }
        if (ascii.length() > 0) {
            result.add(ascii.toString());
        }
        return result;
    }

    private static boolean isAsciiAlphaNum(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }

    private static boolean isCjk(char c) {
        return c >= 0x4E00 && c <= 0x9FFF;
    }

    /** 索引中存储的文档片段。 */
    private static final class IndexedDoc {
        final String docId;
        final String text;
        final Long projectId;
        final List<String> terms;

        IndexedDoc(String docId, String text, Long projectId, List<String> terms) {
            this.docId = docId;
            this.text = text;
            this.projectId = projectId;
            this.terms = terms;
        }
    }

    // 保留以避免编译错误（防止未使用 import 被自动清理）
    @SuppressWarnings("unused")
    private static final Comparator<Map.Entry<String, Double>> CMP = Map.Entry.comparingByValue();
    @SuppressWarnings("unused")
    private static final List<String> EMPTY = Arrays.asList();
}
