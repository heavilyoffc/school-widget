package com.vibe.schoolwidget;

/** Цветовые темы виджетов. */
final class Theme {
    final String id, name;
    final int bg;          // фон виджета
    final boolean light;   // светлая тема → тёмный текст и тёмные подложки
    final int text, caps, muted, accent;

    private Theme(String id, String name, int bg, boolean light, int text, int caps, int muted, int accent) {
        this.id = id; this.name = name; this.bg = bg; this.light = light;
        this.text = text; this.caps = caps; this.muted = muted; this.accent = accent;
    }

    static final Theme[] ALL = {
            new Theme("gold", "Золотая", R.drawable.bg_gold, false,
                    0xFFFFFFFF, 0xB3FFFFFF, 0xCCFFFFFF, 0xFFFFD58A),
            new Theme("black", "Чёрная", R.drawable.bg_black, false,
                    0xFFFFFFFF, 0x99FFFFFF, 0xB3FFFFFF, 0xFFFF4D4D),
            new Theme("white", "Белая", R.drawable.bg_white, true,
                    0xFF111111, 0x99000000, 0xB3000000, 0xFFD71921),
            new Theme("glass", "Стекло", R.drawable.bg_glass, false,
                    0xFFFFFFFF, 0xB3FFFFFF, 0xCCFFFFFF, 0xFF9AD8FF),
            new Theme("blue", "Синяя", R.drawable.bg_blue, false,
                    0xFFFFFFFF, 0xB3FFFFFF, 0xCCFFFFFF, 0xFF9AD8FF),
            new Theme("purple", "Фиолетовая", R.drawable.bg_purple, false,
                    0xFFFFFFFF, 0xB3FFFFFF, 0xCCFFFFFF, 0xFFF3B6FF),
            new Theme("green", "Зелёная", R.drawable.bg_green, false,
                    0xFFFFFFFF, 0xB3FFFFFF, 0xCCFFFFFF, 0xFFD8F5A0),
    };

    static Theme get(String id) {
        for (Theme t : ALL) if (t.id.equals(id)) return t;
        return ALL[0];
    }

    int panel() { return light ? R.drawable.bg_panel_light : R.drawable.bg_panel; }
    int icon() { return light ? R.drawable.bg_icon_light : R.drawable.bg_icon; }
    int pill() { return light ? R.drawable.bg_pill_light : R.drawable.bg_pill; }
    int pillText() { return light ? 0xFF111111 : 0xF2FFFFFF; }

    /** Цвет цифры оценки в полоске: на светлом фоне — тёмные оттенки. */
    int markColor(String v) {
        switch (v.trim()) {
            case "5": return light ? 0xFF1E8A4C : 0xFF9BF0B5;
            case "4": return light ? 0xFF5E8F17 : 0xFFDDF59A;
            case "3": return light ? 0xFFC0700A : 0xFFFFD98A;
            case "2": case "1": return light ? 0xFFC0362A : 0xFFFF9C8F;
            default: return text;
        }
    }
}
