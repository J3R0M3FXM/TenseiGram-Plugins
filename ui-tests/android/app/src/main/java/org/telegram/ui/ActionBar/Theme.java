package org.telegram.ui.ActionBar;

// Palette fixture for the isolated layout app. Production uses Telegram Theme.
public final class Theme {
    public static boolean night;
    public static int accent = 0xff3390ec;
    public static final int key_windowBackgroundGray=1, key_windowBackgroundWhite=2,
            key_windowBackgroundWhiteBlackText=3, key_windowBackgroundWhiteGrayText=4,
            key_windowBackgroundWhiteBlueText=5, key_listSelector=6,
            key_windowBackgroundWhiteGreenText=7, key_divider=8, key_actionBarDefault=9,
            key_actionBarDefaultTitle=10, key_actionBarDefaultIcon=11,
            key_featuredStickers_buttonText=12, key_text_RedRegular=13,
            key_windowBackgroundWhiteBlueButton=14;
    public static int getColor(int key) {
        switch(key) {
            case 1:return night?0xff17212b:0xfff0f0f0;
            case 2:return night?0xff212d3b:0xffffffff;
            case 3:return night?0xffeeeeee:0xff222222;
            case 4:return night?0xff8d9ba8:0xff888888;
            case 5:case 14:return accent;
            case 6:return night?0xff2b4055:0xffe8f1fa;
            case 7:return 0xff4fae4e;
            case 8:return night?0xff304050:0xffe0e0e0;
            case 9:return night?0xff212d3b:0xff527da3;
            case 10:case 11:case 12:return 0xffffffff;
            case 13:return 0xffe56555;
            default:throw new AssertionError("Unmapped palette key "+key);
        }
    }
}
