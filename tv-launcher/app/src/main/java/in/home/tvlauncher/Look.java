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
    // Its background and selected colours stand for gradients, see PanelDrawable.
    SUNSET("Sunset, purple to orange", Style.GRADIENT,
            0xFF4A1A66, 0x4D12062E, 0xFFFFFFFF, 0x66FFFFFF,
            0xFFFFD25A, 0xFF2B0A33, 0xFFFFFFFF, 0xFF2B0A33),
    MODERN("Modern, slate and aqua", Style.MODERN,
            0xFF22304F, 0xFF354669, 0xFFFFFFFF, 0xFF5BE0D0,
            0xFF5BE0D0, 0xFF082B33, 0xFF22304F, 0xFFFFFFFF);

    enum Style { DECO, KOLAM, GRADIENT, MODERN }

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
