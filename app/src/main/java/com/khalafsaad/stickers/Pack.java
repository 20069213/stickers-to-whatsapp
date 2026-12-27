package com.khalafsaad.stickers;

import java.util.ArrayList;
import java.util.List;

public class Pack {
    public String identifier = "";
    public String name = "";
    public String publisher = "";
    public String publisherEmail = "";
    public String publisherWebsite = "";
    public String privacyPolicyWebsite = "";
    public String licenseAgreementWebsite = "";
    public String androidPlayStoreLink = "";
    public String iosAppStoreLink = "";
    public String imageDataVersion = "1";
    public String trayFile = "";
    public boolean animated = false;
    public final List<Sticker> stickers = new ArrayList<Sticker>();
    public final List<String> warnings = new ArrayList<String>();

    public boolean hasSound() {
        for (Sticker s : stickers) {
            if (s.hasSound()) return true;
        }
        return false;
    }
}
