package com.khalafsaad.stickers;

import java.util.ArrayList;
import java.util.List;

public class Sticker {
    public String fileName = "";
    public String accessibilityText = "";
    public String soundFile = "";
    public final List<String> emojis = new ArrayList<String>();

    public boolean hasSound() {
        return soundFile != null && soundFile.length() > 0;
    }
}
