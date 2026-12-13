import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.PathIterator;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

class InterOutlines {
    public static void main(String[] args) throws Exception {
        Font font = Font.createFont(Font.TRUETYPE_FONT, Path.of(args[0]).toFile())
            .deriveFont(Map.of(TextAttribute.SIZE, 100f, TextAttribute.TRACKING, -.023f,
                TextAttribute.KERNING, TextAttribute.KERNING_ON));
        FontRenderContext metrics = new FontRenderContext(null, true, true);
        try (var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            for (String text; (text = input.readLine()) != null;) {
                var layout = new TextLayout(text, font, metrics);
                var segments = layout.getOutline(null).getPathIterator(null);
                var svg = new StringBuilder();
                double[] points = new double[6];
                while (!segments.isDone()) {
                    switch (segments.currentSegment(points)) {
                        case PathIterator.SEG_MOVETO -> append(svg, 'M', points, 2);
                        case PathIterator.SEG_LINETO -> append(svg, 'L', points, 2);
                        case PathIterator.SEG_QUADTO -> append(svg, 'Q', points, 4);
                        case PathIterator.SEG_CUBICTO -> append(svg, 'C', points, 6);
                        case PathIterator.SEG_CLOSE -> svg.append('Z');
                    }
                    segments.next();
                }
                System.out.println(layout.getAdvance() + "\t" + svg);
            }
        }
    }

    private static void append(StringBuilder svg, char operation, double[] points, int count) {
        svg.append(operation);
        for (int i = 0; i < count; i++) {
            if (i != 0) svg.append(' ');
            svg.append(String.format(Locale.ROOT, "%.1f", points[i]));
        }
    }
}
