package org.springframework.web.servlet;

import org.junit.Test;
import org.springframework.web.util.PathVariableDecoder;
import static org.junit.Assert.*;

public class PathVariableDecoderTest {
    @Test public void preservesUnescapedCharactersAndPlus() {
        for (String value : new String[]{"", "alice", "123", "a+b", "张三"}) {
            assertEquals(value, value, PathVariableDecoder.decode(value));
        }
    }

    @Test public void decodesMultibyteUtf8IncludingSupplementaryCharacters() {
        assertEquals("张三", PathVariableDecoder.decode("%E5%BC%A0%E4%B8%89"));
        assertEquals("😀", PathVariableDecoder.decode("%F0%9F%98%80"));
    }

    @Test public void preservesTextAroundAndBetweenEscapedRuns() {
        assertEquals("hello world!", PathVariableDecoder.decode("hello%20world%21"));
        assertEquals("张-三", PathVariableDecoder.decode("%E5%BC%A0-%E4%B8%89"));
        assertEquals("AB", PathVariableDecoder.decode("%41%42"));
    }

    @Test public void acceptsBothHexCasesAndEncodedPathCharacters() {
        assertEquals("a/b+c", PathVariableDecoder.decode("a%2fb%2Bc"));
    }

    @Test public void decodesExactlyOnce() {
        assertEquals("%2F", PathVariableDecoder.decode("%252F"));
        assertEquals("%", PathVariableDecoder.decode("%25"));
    }

    @Test public void rejectsMalformedPercentEscapes() {
        for (String value : new String[]{"%", "%2", "%GG", "a%", "%41%", "%４１"}) {
            assertRejected(value);
        }
    }

    @Test public void rejectsMalformedUtf8InsteadOfReplacingIt() {
        for (String value : new String[]{"%C3%28", "%E5%BC", "%FF", "%C0%AF", "%ED%A0%80", "%F4%90%80%80"}) {
            assertRejected(value);
        }
    }

    private void assertRejected(String value) {
        try {
            PathVariableDecoder.decode(value);
            fail("Expected invalid encoding to be rejected: " + value);
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }
}
