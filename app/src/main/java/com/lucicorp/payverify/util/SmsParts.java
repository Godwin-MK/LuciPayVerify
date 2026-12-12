package com.lucicorp.payverify.util;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reassembles multipart SMS: concatenates PDU bodies that share a sender, in order. */
public final class SmsParts {

    private SmsParts() {
    }

    /**
     * @param senders originating address of each PDU (null allowed)
     * @param bodies  body of each PDU, same order and size as {@code senders}
     * @return sender mapped to the concatenated body, in first-seen sender order
     */
    public static Map<String, String> groupBySender(List<String> senders, List<String> bodies) {
        Map<String, StringBuilder> grouped = new LinkedHashMap<>();
        int count = Math.min(senders.size(), bodies.size());
        for (int i = 0; i < count; i++) {
            String body = bodies.get(i);
            if (body == null) {
                continue;
            }
            String sender = senders.get(i) == null ? "" : senders.get(i);
            grouped.computeIfAbsent(sender, key -> new StringBuilder()).append(body);
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, StringBuilder> entry : grouped.entrySet()) {
            result.put(entry.getKey(), entry.getValue().toString());
        }
        return result;
    }
}
