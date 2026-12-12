package com.lucicorp.payverify;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.lucicorp.payverify.util.SmsParts;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

public class SmsPartsTest {

    @Test
    public void concatenatesSegmentsFromTheSameSenderInOrder() {
        Map<String, String> grouped = SmsParts.groupBySender(
                Arrays.asList("MPESA", "MPESA"), Arrays.asList("part one, ", "part two"));
        assertEquals(1, grouped.size());
        assertEquals("part one, part two", grouped.get("MPESA"));
    }

    @Test
    public void keepsDifferentSendersSeparate() {
        Map<String, String> grouped = SmsParts.groupBySender(
                Arrays.asList("MPESA", "OTHER"), Arrays.asList("a", "b"));
        assertEquals(2, grouped.size());
        assertEquals("a", grouped.get("MPESA"));
        assertEquals("b", grouped.get("OTHER"));
    }

    @Test
    public void toleratesNullSenderAndSkipsNullBody() {
        Map<String, String> grouped = SmsParts.groupBySender(
                Arrays.asList(null, "MPESA"), Arrays.asList("x", null));
        assertEquals("x", grouped.get(""));
        assertTrue(!grouped.containsKey("MPESA"));
    }

    @Test
    public void emptyInputGivesEmptyResult() {
        assertTrue(SmsParts.groupBySender(
                Collections.<String>emptyList(), Collections.<String>emptyList()).isEmpty());
    }
}
