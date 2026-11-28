package com.dai.protocol;

import java.util.regex.Pattern;

public final class ProtocolConstants {

    public static final int DEFAULT_PORT = 6655;
    public static final int QUESTION_TIMEOUT_SECONDS = 20;
    public static final int QUESTIONS_PER_GAME = 5;
    public static final int MAX_LINE_BYTES = 1024;
    public static final int MIN_CHOICE = 1;
    public static final int MAX_CHOICE = 4;

    public static final Pattern USERNAME_PATTERN = Pattern.compile("[A-Za-z0-9]{3,12}");
    public static final Pattern THEME_PATTERN = Pattern.compile("[a-z0-9_-]{2,20}");

    private ProtocolConstants() {
    }
}
