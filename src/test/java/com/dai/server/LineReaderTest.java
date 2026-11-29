package com.dai.server;

import com.dai.protocol.ErrorCode;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LineReaderTest {

    private static LineReader reader(byte[] bytes, int maxBytes) {
        return new LineReader(new ByteArrayInputStream(bytes), maxBytes);
    }

    private static LineReader reader(String text, int maxBytes) {
        return reader(text.getBytes(StandardCharsets.UTF_8), maxBytes);
    }

    @Test
    void readsLinesSeparatedByNewline() throws IOException {
        LineReader in = reader("JOIN Alice\nSTART\n", 1024);
        assertEquals("JOIN Alice", in.readLine().getText());
        assertEquals("START", in.readLine().getText());
        assertNull(in.readLine());
    }

    @Test
    void keepsCarriageReturnForTheParser() throws IOException {
        assertEquals("QUIT\r", reader("QUIT\r\n", 1024).readLine().getText());
    }

    @Test
    void decodesUtf8() throws IOException {
        assertEquals("THEMES géo", reader("THEMES géo\n", 1024).readLine().getText());
    }

    @Test
    void ignoresIncompleteLastLine() throws IOException {
        LineReader in = reader("JOIN Alice\nSTA", 1024);
        assertEquals("JOIN Alice", in.readLine().getText());
        assertNull(in.readLine());
    }

    @Test
    void reportsTooLongLineThenSkipsItsRest() throws IOException {
        LineReader in = reader("ABCDEFGHIJ\nQUIT\n", 5);
        assertEquals(ErrorCode.LINE_TOO_LONG, in.readLine().getError());
        assertEquals("QUIT", in.readLine().getText());
        assertNull(in.readLine());
    }

    @Test
    void acceptsLineOfMaximumSizeIncludingNewline() throws IOException {
        assertEquals("ABCD", reader("ABCD\n", 5).readLine().getText());
        assertEquals(ErrorCode.LINE_TOO_LONG, reader("ABCDE\n", 5).readLine().getError());
    }

    @Test
    void reportsInvalidUtf8AndContinues() throws IOException {
        byte[] bytes = {'J', 'O', (byte) 0xC3, (byte) 0x28, '\n', 'Q', 'U', 'I', 'T', '\n'};
        LineReader in = reader(bytes, 1024);
        assertEquals(ErrorCode.INVALID_UTF8, in.readLine().getError());
        assertEquals("QUIT", in.readLine().getText());
    }
}
