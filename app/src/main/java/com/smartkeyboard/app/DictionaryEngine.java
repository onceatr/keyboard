package com.smartkeyboard.app;

import java.util.*;

public class DictionaryEngine {
    private static class TrieNode {
        Map<Character, TrieNode> children = new HashMap<>();
        boolean isWord = false;
    }

    private final TrieNode root = new TrieNode();

    public DictionaryEngine() {
        List<String> seeds = Arrays.asList(
                "السلام", "عليكم", "ورحمة", "الله", "مرحبا", "شكرا", "ممتاز",
                "تطبيق", "كيبورد", "ذكي", "صباح", "الخير", "مساء", "النور",
                "hello", "thanks", "please", "good", "android", "smart", "keyboard"
        );
        for (String w : seeds) insert(w);
    }

    public void insert(String word) {
        if (word == null || word.isEmpty()) return;
        TrieNode curr = root;
        for (char c : word.toLowerCase().toCharArray()) {
            curr.children.putIfAbsent(c, new TrieNode());
            curr = curr.children.get(c);
        }
        curr.isWord = true;
    }

    public List<String> suggest(String prefix, int limit) {
        List<String> results = new ArrayList<>();
        if (prefix == null || prefix.isEmpty()) return results;
        TrieNode curr = root;
        for (char c : prefix.toLowerCase().toCharArray()) {
            curr = curr.children.get(c);
            if (curr == null) return results;
        }
        collect(curr, new StringBuilder(prefix), results, limit);
        return results;
    }

    private void collect(TrieNode node, StringBuilder sb, List<String> res, int limit) {
        if (res.size() >= limit) return;
        if (node.isWord) res.add(sb.toString());
        for (Map.Entry<Character, TrieNode> e : node.children.entrySet()) {
            sb.append(e.getKey());
            collect(e.getValue(), sb, res, limit);
            sb.deleteCharAt(sb.length() - 1);
            if (res.size() >= limit) break;
        }
    }
}
