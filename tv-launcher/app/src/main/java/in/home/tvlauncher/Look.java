package in.home.tvlauncher;

/**
 * A theme: a set of colours and a style of shapes. In each one all buttons look the same, and only
 * the selected one has the selected colour and the frame.
 */
enum Look {
    ART_DECO("Art Deco, green and gold", Style.DECO,
            0xFF0B3B3C, 0xFF155354, 0xFFFFF6DF, 0xFFB8964A,
            0xFFFFC22E, 0xFF1E1400, 0xFF7B1126, 0xFFFFF6DF),
    KOLAM("Kolam, red earth and white", Style.KOLAM,
            0xFF4E1D14, 0xFF713020, 0xFFFFF8EE, 0xFFE0B9A2,
            0xFFFFFFFF, 0xFF3A120A, 0xFF1F6B3A, 0xFFFFC93C),
    CINEMA("Cinema, black and red", Style.TICKET,
            0xFF000000, 0xFF2A2A30, 0xFFF7F7F7, 0xFF74747E,
            0xFFFFE9A8, 0xFF1A1200, 0xFFC4161C, 0xFFFFFFFF),
    DAYLIGHT("Daylight, white and blue", Style.PLAIN,
            0xFFDCE6F0, 0xFFFFFFFF, 0xFF12233D, 0xFF9DB1C7,
            0xFF0B4FA8, 0xFFFFFFFF, 0xFFF28C00, 0xFF12233D);

    enum Style { DECO, KOLAM, TICKET, PLAIN }

    final String title;
    final Style style;
    final int background;
    final int panel;
    final int text;
    final int line;
    final int selected;
    final int selectedText;
    final int frame;
    final int edge;

    Look(String title, Style style, int background, int panel, int text, int line, int selected,
            int selectedText, int frame, int edge) {
        this.title = title;
        this.style = style;
        this.background = background;
        this.panel = panel;
        this.text = text;
        this.line = line;
        this.selected = selected;
        this.selectedText = selectedText;
        this.frame = frame;
        this.edge = edge;
    }

    static Look named(String name) {
        for (Look look : values()) if (look.name().equals(name)) return look;
        return ART_DECO;
    }
}
