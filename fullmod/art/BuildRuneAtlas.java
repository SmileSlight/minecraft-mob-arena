import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.*;
import javax.imageio.metadata.IIOMetadataNode;

/**
 * Original stained-glass rune medallions. Run from fullmod with JDK 21:
 * java art/BuildRuneAtlas.java [output.png]
 * The PNG contains its own order manifest. RuneAtlasTest compares it with RuneBook.
 */
public final class BuildRuneAtlas {
    static final String[] SYMBOLS = ("""
        pta tempo fleet conqueror absorb triumph presence alacrity bloodline legend_haste coup cut_down last_stand
        electrocute harvest hail cheap_shot taste sudden zombie_ward ghost_poro eyeball treasure relentless ultimate_hunter
        aery comet phase null_orb axiom manaflow nimbus transcendence celerity focus scorch waterwalking gathering
        grasp aftershock guardian demolish font shield_bash conditioning second_wind bone_plating overgrowth revitalize unflinching
        glacial spellbook first_strike hexflash footwear cashback tonic timewarp biscuit cosmic approach jack
        adaptive1 attack_speed haste adaptive2 move_speed scaling2 health tenacity scaling3
        precision domination sorcery resolve inspiration favorite empty
        """).trim().split("\\s+");
    static final int[] HUES = {0xffb121, 0xff4156, 0xa678ff, 0x45eb91, 0x37d9ff};
    static final int[] ACCENT = {0xff5830, 0xffad40, 0x42f4ff, 0xc7ff52, 0xffdf75};
    static final int[] SHARDS = {0xf77dff,0xffbf3b,0x50ddff,0xde8aff,0x52dbff,
            0x45ed8b,0xff5675,0xffae4c,0xb1eb50};
    static final int[] OFFSETS = {0,13,25,38,50};
    static final int WIDTH = 1024;
    static final int[] BANDS = {128, 64, 32, 16};
    static final Color INK = new Color(0x070d1c), ICE = new Color(0xfffff0), GOLD = new Color(0xffcc67);
    static final double TAU = 2 * Math.PI;

    public static void main(String[] args) throws IOException {
        var file = args.length > 0 ? Path.of(args[0]) :
                Path.of("src/main/resources/assets/mobarena/textures/gui/match/runes.png");
        Files.createDirectories(file.toAbsolutePath().getParent());
        int height = 0;
        for (int size : BANDS) height += size * Math.ceilDiv(SYMBOLS.length, WIDTH / size);
        var atlas = new BufferedImage(WIDTH, height, BufferedImage.TYPE_INT_ARGB);
        var target = atlas.createGraphics();
        for (int i = 0; i < SYMBOLS.length; i++) {
            BufferedImage symbol = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D g = symbol.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.scale(5.12, 5.12);
            new BuildRuneAtlas(g, i).paint(i);
            g.dispose();
            int y = 0;
            for (int size = 256; size >= 16; size /= 2) {
                var scaled = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE);
                var layer = scaled.createGraphics();
                layer.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                layer.drawImage(symbol, 0, 0, size, size, null);
                layer.dispose();
                symbol = scaled;
                if (size == 256) continue;
                int columns = WIDTH / size;
                target.drawImage(symbol, i % columns * size, y + i / columns * size, null);
                y += size * Math.ceilDiv(SYMBOLS.length, columns);
            }
        }
        target.dispose();
        var writer = ImageIO.getImageWritersByFormatName("png").next();
        try (var output = ImageIO.createImageOutputStream(file.toFile())) {
            writer.setOutput(output);
            var settings = writer.getDefaultWriteParam();
            var meta = writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(atlas), settings);
            var root = new IIOMetadataNode("javax_imageio_png_1.0");
            var text = new IIOMetadataNode("tEXt");
            var ids = new IIOMetadataNode("tEXtEntry");
            ids.setAttribute("keyword", "MobArenaRunes");
            ids.setAttribute("value", String.join(",", SYMBOLS));
            text.appendChild(ids);
            root.appendChild(text);
            meta.mergeTree(root.getNodeName(), root);
            writer.write(null, new IIOImage(atlas, null, meta), settings);
        } finally { writer.dispose(); }
        System.out.println(SYMBOLS.length + " rune seals, " + WIDTH + " x " + height + " px");
    }

    private final Graphics2D g;
    private final Color hue, hot, light, deep;
    private final boolean crest, shard, key;
    BuildRuneAtlas(Graphics2D g, int i) {
        this.g = g;
        crest = i >= 71 && i < 76;
        shard = i >= 62 && i < 71;
        int path = crest ? i - 71 : i >= 62 ? 0 : i >= 50 ? 4 : i >= 38 ? 3 : i >= 25 ? 2 : i >= 13 ? 1 : 0;
        key = i < 62 && i - OFFSETS[path] < (path == 0 ? 4 : 3);
        hue = new Color(shard ? SHARDS[i - 62] : HUES[path]);
        hot = shard ? ICE : new Color(ACCENT[path]);
        light = mix(hue, ICE, .76);
        deep = mix(hue, INK, .76);
    }

    private static Color mix(Color a, Color b, double t) {
        return new Color((int)(a.getRed()*(1-t)+b.getRed()*t), (int)(a.getGreen()*(1-t)+b.getGreen()*t),
                (int)(a.getBlue()*(1-t)+b.getBlue()*t));
    }
    private static Color alpha(Color c, int a) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), a); }
    private static Shape oval(double x, double y, double rx, double ry) {
        return new Ellipse2D.Double(x-rx,y-ry,rx*2,ry*2);
    }
    private static Shape poly(double... points) {
        var p = new Path2D.Double();
        p.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i+=2) p.lineTo(points[i], points[i+1]);
        p.closePath();
        return p;
    }
    private static Shape star(double x, double y, double r, double inner, int n) {
        var p = new double[n*4];
        for (int i = 0; i < 2*n; i++) {
            double radius = i % 2 == 0 ? r : inner;
            p[2*i] = x + radius*Math.sin(i*Math.PI/n);
            p[2*i+1] = y - radius*Math.cos(i*Math.PI/n);
        }
        return poly(p);
    }
    private static Shape shape(String s) {
        var p = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        var data = s.split(" ");
        int k = 0;
        while (k < data.length) {
            String field = data[k++];
            switch (field) {
                case "M" -> p.moveTo(num(data[k++]),num(data[k++]));
                case "Q" -> p.quadTo(num(data[k++]),num(data[k++]),num(data[k++]),num(data[k++]));
                case "C" -> p.curveTo(num(data[k++]),num(data[k++]),num(data[k++]),num(data[k++]),num(data[k++]),num(data[k++]));
                case "Z" -> p.closePath();
                default -> p.lineTo(num(field),num(data[k++]));
            }
        }
        return p;
    }
    private static int num(String s) { return Integer.parseInt(s); }
    private void fill(Paint color, Shape path) { g.setPaint(color); g.fill(path); }
    private void fill(Paint color, double... points) { fill(color, poly(points)); }
    private void line(Paint color, double width, Shape p) {
        g.setPaint(color);
        g.setStroke(new BasicStroke((float)width,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.draw(p);
    }
    private void line(Paint color, double width, String s) { line(color,width,shape(s)); }
    private Paint enamel(Color c) {
        return new LinearGradientPaint(38,15,58,83,new float[]{0,.26f,.46f,.8f,1},
                new Color[]{ICE,mix(c,ICE,.58),c,mix(c,deep,.32),mix(c,ICE,.48)});
    }
    private void jewel(Color c, Shape form) {
        line(INK,5,form);
        fill(enamel(c),form);
        line(mix(ICE,c,.48),.95,form);
    }
    private void gem(Color c, double x, double y, double rx, double ry) {
        jewel(c,poly(x,y-ry,x+rx,y,x,y+ry,x-rx,y));
        fill(mix(c,INK,.38),x,y-ry,x+rx,y,x,y+ry);
        fill(ICE,x,y-ry,x,y-.15*ry,x-rx,y);
        fill(mix(c,ICE,.46), x,y-.15*ry,x+rx,y,x-rx,y);
    }
    private void halo(double x, double y, double radius, Color c) {
        fill(new RadialGradientPaint((float)x,(float)y,(float)radius,new float[]{0,1},new Color[]{c,alpha(c,0)}),
                oval(x,y,radius,radius));
    }
    private void gleam(double x,double y,double radius) {
        halo(x,y,radius*2,alpha(ICE,120));
        fill(ICE,star(x,y,radius,radius*.26,4));
    }
    private void seal(double... points) { jewel(hue,poly(points)); }
    private void seal(String path) { jewel(hue, shape(path)); }
    private void accent(double... points) { jewel(hot,poly(points)); }
    private void repeat(int count,Runnable draw) {
        var old = g.getTransform();
        for (int j=0;j<count;j++) { draw.run(); g.rotate(TAU/count,50,50); }
        g.setTransform(old);
    }
    private void mirror(Runnable draw) {
        var old = g.getTransform();
        draw.run();
        g.translate(100,0);
        g.scale(-1,1);
        draw.run();
        g.setTransform(old);
    }
    private void place(double x,double y,double scale,double degrees,Runnable draw) {
        var old = g.getTransform();
        g.translate(x,y);
        g.rotate(Math.toRadians(degrees));
        g.scale(scale,scale);
        g.translate(-50,-50);
        draw.run();
        g.setTransform(old);
    }

    private void paint(int i) {
        if (i >= 76) {
            var star = star(50,50,44,21,5);
            if (i == 76) {
                jewel(GOLD,star);
                repeat(5,()->fill(new Color(0xc76518),50,6,62,33,50,50));
                gleam(47,29,7);
            } else {
                fill(deep,star);
                line(new Color(0xb5c2d6),4,star);
            }
            return;
        }
        Color trim = key ? GOLD : crest ? mix(hue,GOLD,.18) : hue;
        Shape rim = shard ? star(50,50,48,41.57,6) : crest ? star(50,50,48,44.35,8) : oval(50,50,46,46);
        fill(INK,rim);
        Shape clip = g.getClip();
        g.clip(rim);
        halo(46,60,46,alpha(hue,140));
        halo(64,19,39,alpha(hot,80));
        var random = new Random(1977L+i);
        var old = g.getTransform();
        for (int j=0;j<21;j++) {
            g.rotate(random.nextDouble()*TAU,50,50);
            double h = random.nextDouble()*26;
            fill(alpha(hue,36),50,6,54,7,43,16+h,36,30+h);
            fill(alpha(light,140),oval(47,10+h,.83,.83));
        }
        g.setTransform(old);
        g.setClip(clip);
        line(INK,5.2,rim);
        var metal = new LinearGradientPaint(26,6,73,93,new float[]{0,.26f,.44f,.68f,.85f,1},
                new Color[]{ICE,trim,mix(trim,INK,.7),mix(trim,INK,.58),trim,light});
        line(metal,key||crest ? 3.8 : 2.45,rim);
        if (!shard) {
            repeat(4,()->{
                line(metal,1.1,new Arc2D.Double(8,8,84,84,9,72,Arc2D.OPEN));
                if (key || crest) {
                    fill(trim, 41,7,50,0,59,7,50,14);
                    fill(ICE,41,7,50,0,50,6);
                    fill(deep,46,6,50,4,54,6,50,10);
                }
            });
        }
        draw(SYMBOLS[i]);
        if (key || crest) gleam(27,17,3.8);
    }

    private void sword() {
        accent(45,60,45,80,50,86,55,80,55,60);
        seal(50,12,62,36,55,63,45,63,38,36);
        fill(ICE,50,12,49,56,40,36);
        fill(deep,51,32,58,38,52,55);
        accent(25,48,50,57,75,48,67,63,50,67,33,63);
        gem(hue,50,61,7,10);
    }
    private void heart() {
        seal("M 50 33 C 21 5 3 51 50 79 C 97 51 79 5 50 33 Z");
        fill(alpha(INK,90),shape("M 50 37 Q 78 18 74 48 50 78 58 54 Z"));
        line(ICE,3,"M 28 42 Q 31 27 42 34");
    }
    private void droplet() {
        seal("M 52 15 C 45 37 17 51 36 72 C 54 88 86 63 63 39 Q 52 26 52 15 Z");
        fill(ICE,shape("M 48 36 Q 20 58 45 70 Q 35 58 48 36"));
        fill(deep,shape("M 65 53 Q 68 70 51 72 Q 60 67 65 53"));
    }
    private void flame() {
        seal("M 53 13 Q 50 37 63 41 70 30 C 98 81 43 89 28 68 Q 14 50 32 32 Q 31 52 40 47 Q 35 28 53 13 Z");
        jewel(hot,shape("M 38 64 50 39 64 62 Q 58 80 48 78 Q 38 76 38 64 Z"));
        gleam(49,64,10);
    }
    private void shield() {
        seal("M 50 17 Q 62 26 78 26 74 57 Q 67 74 50 83 Q 33 74 26 57 22 26 Q 38 26 50 17 Z");
        fill(INK,shape("M 50 26 70 33 66 54 Q 63 66 50 74 33 56 30 33 Z"));
        fill(deep,50,26,68,34,64,54,50,71);
        line(ICE,2.2,"M 25 30 29 55 39 69");
    }
    private void wing() {
        seal("M 20 28 Q 43 32 74 17 65 31 34 42 72 34 62 47 37 53 59 52 27 78 34 57 Z");
        fill(ICE,21,29,61,24,35,37);
        fill(deep,31,49,33,69,45,57,34,57);
    }
    private void eye() {
        seal("M 15 51 Q 49 8 85 51 Q 49 90 15 51 Z");
        fill(deep,shape("M 19 51 Q 43 27 79 51 Q 52 72 19 51 Z"));
        jewel(hot,oval(50,50,14,17));
        fill(INK,50,35,55,50,50,65,45,50);
        gleam(43,42,7);
    }
    private void plus() {
        jewel(hot,poly(42,22,58,22,58,42,78,42,78,58,58,58,58,78,42,78,42,58,22,58,22,42,42,42));
    }
    private void dial() {
        jewel(hue,oval(50,50,28,28));
        fill(INK,oval(50,50,22,22));
        repeat(12,()->fill(light,49,29,51,29,50,34));
        line(hot,5,"M 50 35 50 51 63 58");
        gem(ICE,50,50,5,5);
    }
    private void swirl() {
        repeat(3,()->{
            seal("M 23 29 C 46 5 85 20 80 52 Q 68 21 23 29 Z");
            fill(ICE,shape("M 23 29 Q 44 10 68 26 Q 51 20 23 29 Z"));
        });
    }
    private void draw(String id) {
        switch (id) {
            // Precision
            case "pta" -> {
                repeat(3,()->{
                    seal(50,15,66,25,60,50,50,39,40,50,34,25);
                    fill(ICE,35,26,50,15,50,35);
                    fill(deep,56,26,64,26,61,41);
                });
                gem(hot,50,51,11,13);
                gleam(50,46,5);
            }
            case "tempo" -> {
                line(hot,4,"M 16 51 82 51");
                seal(16,51,34,44,45,18,54,60,62,34,69,48,85,51,66,56,63,51,50,82,43,43,37,55);
                fill(ICE,32,50,45,18,44,42);
                gleam(45,26,10);
            }
            case "fleet" -> {
                place(52,53,.9,0,()->{
                    seal(44,34,62,28,60,50,77,60,81,71,43,72,30,63);
                    fill(hot,32,59,51,67,78,66,80,71,42,72);
                    fill(INK,45,49,61,46,62,50,48,55);
                });
                place(38,43,.71,-19,this::wing);
                gleam(67,59,6);
            }
            case "conqueror" -> {
                mirror(()->{
                    seal("M 47 78 Q 13 69 23 39 30 51 32 35 38 52 34 63 47 78 Z");
                    fill(hot,24,28,36,19,32,34,23,40);
                });
                place(50,48,.91,0,this::sword);
                gleam(50,21,10);
            }
            case "absorb" -> {
                place(48,47,.9,-10,this::droplet);
                mirror(()->seal("M 16 47 Q 30 68 48 67 47 79 Q 26 75 16 47 Z"));
                place(52,54,.47,0,this::plus);
            }
            case "triumph" -> {
                mirror(()->line(hot,5,"M 31 32 19 34 Q 20 53 39 54"));
                seal("M 28 23 72 23 Q 71 49 56 58 56 68 69 72 71 78 29 78 31 72 44 68 44 58 Q 29 49 28 23 Z");
                fill(ICE,31,27,40,27,42,49,36,44);
                fill(deep,54,55,62,30,69,28,63,46);
                jewel(hot,star(51,39,13,6,5));
            }
            case "presence" -> {
                seal("M 35 76 34 62 Q 13 34 44 21 Q 70 14 71 40 80 52 70 54 68 67 55 67 55 77 Z");
                fill(INK,oval(47,40,16,16));
                jewel(hot,star(47,40,12,5,6)); gleam(47,40,8);
            }
            case "alacrity" -> {
                repeat(3,()->{
                    seal(48,16,64,24,49,54,47,39,30,30);
                    fill(ICE,31,30,48,16,48,38);
                });
                gem(hot,50,50,9,14);
            }
            case "bloodline" -> {
                mirror(()->place(30,43,.48,0,this::droplet));
                place(50,57,.85,0,this::droplet);
                jewel(hot,shape("M 50 48 Q 35 62 50 72 Q 65 62 50 48 Z"));
            }
            case "legend_haste" -> {
                place(46,52,.92,0,this::dial);
                accent(58,20,42,50,56,49,46,75,79,36,63,38,74,19);
            }
            case "coup" -> {
                place(47,48,1,-137,this::sword);
                accent(27,53,32,68,48,71,33,77,19,72);
                gleam(28,68,10);
            }
            case "cut_down" -> {
                place(48,50,.87,0,this::shield);
                line(INK,12,"M 22 75 75 21");
                accent(18,80,39,48,81,17,51,58);
                fill(ICE,19,78,44,46,81,17);
            }
            case "last_stand" -> {
                place(50,45,.93,0,this::heart);
                fill(INK,56,26,43,49,54,55,45,69,62,52,51,46);
                accent(26,71,38,68,50,75,62,68,74,71,50,83);
                gleam(51,45,8);
            }
            // Domination
            case "electrocute" -> {
                mirror(()->fill(hot,20,36,41,48,21,50,35,52,16,65,25,51,18,45));
                seal(51,15,26,56,46,54,36,86,79,37,55,43,70,17);
                fill(ICE,51,15,28,54,45,47);
                fill(hot,37,85,53,49,76,40);
                gleam(54,43,13);
            }
            case "harvest" -> {
                seal("M 24 51 Q 17 25 49 20 70 28 77 47 68 59 63 64 59 78 43 78 38 64 27 60 Z");
                mirror(()->fill(INK,28,39,47,47,41,56,31,53));
                mirror(()->fill(hot,32,45,42,48,38,52));
                fill(INK,50,52,56,64,45,64);
                line(deep,2,"M 47 69 47 79 M 53 69 53 79");
                gleam(63,47,9);
            }
            case "hail" -> {
                mirror(()->place(29,47,.63,-15,this::sword));
                place(50,50,1,0,this::sword);
            }
            case "cheap_shot" -> {
                line(hue,5,oval(47,53,24,24));
                place(47,53,1,0,()->repeat(4,()->line(light,3,"M 50 17 50 34")));
                accent(41,59,55,28,80,17,74,42);
                fill(ICE,41,59,55,28,80,17);
                gleam(43,57,11);
            }
            case "taste" -> {
                mirror(()->seal("M 22 31 42 27 Q 30 50 39 68 Q 18 51 22 31 Z"));
                place(50,56,.68,0,this::droplet);
                gleam(48,59,7);
            }
            case "sudden" -> {
                fill(hot,star(51,49,37,14,9));
                seal(17,73,35,40,83,23,56,47,69,43,39,74,40,56);
                fill(ICE,19,71,35,40,81,23,44,48);
            }
            case "zombie_ward" -> {
                seal(34,34,31,20,46,33,54,33,69,20,66,34,81,42,60,59,50,84,40,59,19,42);
                place(50,46,.82,0,this::eye);
                fill(hot,50,78,46,65,54,65);
            }
            case "ghost_poro" -> {
                mirror(()->accent(23,49,18,23,34,38,41,34,31,55));
                seal("M 22 62 Q 18 41 36 33 46 18 50 28 63 22 62 32 Q 82 40 79 61 71 72 57 67 43 80 33 70 18 73 Z");
                mirror(()->fill(INK,oval(37,49,5,6)));
                fill(INK,43,57,57,57,50,66);
                fill(light,oval(50,67,6,7));
            }
            case "eyeball" -> {
                eye();
                mirror(()->fill(hot,26,33,26,21,35,29));
                fill(hot,50,14,57,24,43,24);
            }
            case "treasure" -> {
                seal("M 22 41 Q 23 26 36 26 64 26 Q 76 26 78 41 75 73 25 73 Z");
                line(INK,6,"M 23 44 76 44");
                line(hot,4,"M 35 27 35 71 M 65 27 65 71 M 22 46 78 46");
                gem(hot,50,49,10,13);
            }
            case "relentless" -> {
                jewel(hue,oval(50,61,18,13));
                mirror(()->{
                    place(28,43,1,-27,()->jewel(hot,oval(50,50,5,10)));
                    jewel(light,oval(42,32,5,12));
                });
                fill(deep,41,67,50,50,59,67,50,63);
            }
            case "ultimate_hunter" -> {
                seal(20,31,37,54,50,18,63,54,80,31,67,66,33,66);
                accent(32,71,68,71,63,78,37,78);
                gem(hot,50,51,8,13);
                gleam(51,20,7);
            }

            // Sorcery
            case "aery" -> {
                jewel(hot,shape("M 28 64 Q 49 84 75 51 Q 82 69 63 74 Q 44 82 28 64 Z"));
                seal("M 20 29 Q 40 30 46 39 Q 61 39 75 17 Q 82 43 66 56 Q 47 77 27 58 Z");
                fill(ICE,shape("M 46 44 Q 62 40 74 19 Q 69 45 52 52 Z"));
                fill(INK,oval(37,49,4,5)); fill(INK,oval(54,46,4,5));
                gleam(69,60,8);
            }
            case "comet" -> {
                seal("M 31 46 Q 54 34 67 14 61 38 83 24 Q 79 45 50 71 Z");
                fill(hot,75,34,48,65,42,56);
                jewel(hot,oval(38,60,18,18));
                fill(hue,oval(37,60,12,12));
                gleam(36,57,13);
            }
            case "phase" -> {
                place(50,50,.98,18,this::swirl);
                accent(40,32,68,50,40,68,50,50);
                gleam(62,49,6);
            }
            case "null_orb" -> {
                jewel(hue,oval(50,50,26,26));
                fill(deep,oval(50,50,20,20));
                halo(43,44,17,hue);
                place(50,50,1,-32,()->{
                    line(INK,9,"M 22 44 Q -3 68 49 63 Q 96 63 78 44");
                    line(hot,4,"M 22 44 Q -3 68 49 63 Q 96 63 78 44");
                });
                gleam(44,39,9);
            }
            case "axiom" -> {
                repeat(3,()->{
                    seal(50,16,69,36,58,35,50,28,42,35,31,36);
                    fill(ICE,50,16,50,28,31,36);
                });
                gem(hot,50,49,13,19);
            }
            case "manaflow" -> {
                droplet();
                line(hot,4,"M 23 45 C 1 69 80 76 82 54 Q 83 48 76 46");
                gleam(68,62,6);
            }
            case "nimbus" -> {
                seal("M 27 55 C 7 46 26 27 34 35 C 38 12 69 17 67 34 C 84 25 91 51 74 55 Z");
                fill(ICE,shape("M 35 39 Q 46 9 62 34 Q 46 24 35 39"));
                accent(36,46,62,46,50,58,64,58,41,84,47,65,32,65);
            }
            case "transcendence" -> {
                mirror(()->seal(20,42,37,52,45,77,26,66));
                seal(50,15,72,43,55,38,50,76,45,38,28,43);
                fill(ICE,50,15,50,58,45,38,28,43);
                line(hot,3,oval(50,62,28,10));
            }
            case "celerity" -> {
                place(47,43,.84,-10,this::wing);
                accent(23,72,63,55,52,49,81,48,58,73,61,64);
            }
            case "focus" -> {
                repeat(4,()->seal(33,21,50,15,67,21,50,25));
                jewel(hot,star(50,50,27,10,4));
                gleam(50,50,16);
            }
            case "scorch" -> flame();
            case "waterwalking" -> {
                repeat(2,()->seal("M 17 46 Q 26 22 45 31 Q 71 48 79 32 Q 71 58 50 44 Q 28 32 17 46 Z"));
                gleam(34,31,8);
            }
            case "gathering" -> {
                swirl(); jewel(hot,star(50,50,16,6,5));
                gleam(49,48,9);
            }
            // Resolve
            case "grasp" -> {
                seal("M 22 42 24 27 31 29 34 44 39 43 36 21 44 18 48 43 52 42 52 19 60 20 61 44 66 43 69 27 77 31 75 53 64 64 61 78 37 77 29 63 17 52 Z");
                fill(deep,27,51,53,49,69,43,50,67,40,69);
                gem(hot,48,54,10,15); gleam(48,50,7);
            }
            case "aftershock" -> {
                jewel(hot,star(50,59,32,13,9));
                seal(16,39,41,56,51,38,67,54,84,32,72,62,29,63);
                seal(39,18,62,21,58,38,50,50,42,37);
                fill(ICE,39,18,49,24,50,50,42,37);
                gleam(51,58,10);
            }
            case "guardian" -> {
                mirror(()->{
                    seal(40,38,16,22,19,37,31,43,18,43,24,55,38,62);
                    fill(ICE,18,25,27,36,36,40);
                });
                place(50,51,.84,0,this::shield);
                jewel(hot,star(50,51,15,6,4));
            }
            case "demolish" -> {
                seal(26,27,37,27,37,36,44,36,44,24,56,24,56,36,63,36,63,27,74,27,72,43,65,51,71,74,29,74,35,51,28,43);
                fill(INK,29,46,71,46,67,51,32,51);
                fill(INK,39,74,46,60,54,60,61,74);
                accent(68,16,41,51,53,51,36,82,72,42,58,42);
            }
            case "font" -> {
                place(50,43,.82,0,this::droplet);
                mirror(()->seal("M 20 42 Q 23 64 47 69 43 81 Q 16 69 20 42 Z"));
                place(50,49,.43,0,this::plus);
            }
            case "shield_bash" -> {
                place(42,49,.84,-18,this::shield);
                accent(56,24,62,40,81,33,72,49,83,59,64,58,58,75,51,57,34,49,51,44);
                gleam(60,48,8);
            }
            case "conditioning" -> {
                repeat(3,()->seal(50,15,75,34,50,44,25,34));
                gem(hot,50,49,11,15);
                fill(light,29,33,49,17,44,37);
            }
            case "second_wind" -> {
                line(INK,10,"M 17 43 57 43 C 77 40 56 10 46 29 M 29 55 70 55 Q 85 56 75 70 M 18 64 45 64 Q 56 75 40 78");
                line(hue,6,"M 17 43 57 43 C 77 40 56 10 46 29 M 29 55 70 55 Q 85 56 75 70 M 18 64 45 64 Q 56 75 40 78");
                gleam(60,30,8);
            }
            case "bone_plating" -> {
                mirror(()->{
                    seal("M 47 20 Q 18 22 23 53 33 39 46 34 Z");
                    seal("M 45 40 Q 23 44 29 64 36 54 45 53 Z");
                    seal("M 45 59 Q 33 60 34 71 46 79 Z");
                });
                fill(light,50,23,54,45,50,75,46,45);
            }
            case "overgrowth" -> {
                seal("M 50 49 Q 27 25 50 13 Q 72 33 50 49 Z");
                mirror(()->seal("M 47 62 Q 26 64 18 33 Q 41 31 47 62 Z"));
                line(hot,4,"M 50 37 50 69 M 30 43 50 65 70 43 M 31 79 50 65 69 79");
            }
            case "revitalize" -> {
                heart(); place(50,49,.53,0,this::plus);
                gleam(65,33,7);
            }
            case "unflinching" -> {
                seal("M 23 48 Q 23 19 50 20 Q 76 18 78 46 72 70 54 79 54 56 67 41 50 48 33 41 46 56 46 79 27 71 Z");
                fill(deep,27,51,41,60,41,70,28,61);
                fill(deep,73,51,59,60,59,70,72,61);
                gem(hot,50,33,7,15);
            }

            // Inspiration
            case "glacial" -> {
                repeat(6,()->{
                    fill(ICE,47,48,48,17,50,12,52,17,53,48);
                    line(hue,4,"M 40 26 50 35 60 26");
                });
                jewel(hue,star(50,50,15,9,6));
                gleam(50,50,11);
            }
            case "spellbook" -> {
                mirror(()->{
                    seal("M 19 28 Q 34 24 49 36 49 77 Q 34 68 19 72 Z");
                    fill(light,26,27,46,34,46,64,26,58);
                    line(deep,2,"M 30 40 42 44 M 30 49 43 53");
                });
                gem(hot,50,50,10,17);
                gleam(50,30,8);
            }
            case "first_strike" -> {
                jewel(hot,oval(47,52,25,25)); fill(deep,oval(47,52,20,20));
                seal(15,75,38,41,81,19,66,54,20,80,44,50);
                fill(ICE,39,42,81,19,44,50);
                gleam(73,25,9);
            }
            case "hexflash" -> {
                line(hue,5,star(50,50,30,26,6));
                accent(55,16,27,55,47,55,40,83,73,43,53,43,67,16);
                gleam(52,46,7);
            }
            case "footwear" -> {
                seal("M 33 22 66 22 52 52 79 62 Q 82 74 71 74 26 74 24 63 38 34 Z");
                fill(ICE,39,31,50,31,39,56,33,55);
                line(deep,4,"M 38 36 57 42 M 34 46 53 51 M 26 66 77 66");
                accent(26,24,69,18,71,28,30,35);
            }
            case "cashback" -> {
                jewel(hot,oval(55,51,22,22)); fill(new Color(0xb56c25),oval(55,51,16,16));
                gem(hot,55,51,8,13);
                line(hue,6,"M 59 19 Q 18 16 24 58 Q 34 83 65 79");
                seal(46,33,57,20,46,12,74,21);
            }
            case "tonic" -> {
                mirror(()->{
                    seal("M 22 33 36 33 34 52 Q 47 71 29 71 Q 13 71 24 52 Z");
                    fill(hot,oval(29,62,6,6));
                });
                seal("M 40 23 60 23 57 47 Q 86 75 50 80 Q 14 75 43 47 Z");
                fill(deep,oval(50,63,13,12)); place(50,62,.36,0,this::plus);
                accent(38,19,62,19,62,30,38,30);
            }
            case "timewarp" -> {
                seal("M 29 22 71 22 Q 72 41 55 50 Q 71 62 71 76 29 76 Q 28 60 45 50 Q 29 41 29 22 Z");
                fill(deep,34,30,66,30,50,51);
                fill(hot,37,34,61,34,50,48);
                fill(hot,31,70,50,54,69,70);
                line(ICE,3,"M 29 23 71 23 M 29 76 71 76");
                gleam(51,50,8);
            }
            case "biscuit" -> {
                jewel(hot,shape("M 49 20 Q 53 31 63 31 Q 64 45 80 43 C 87 74 43 96 25 65 Q 8 32 49 20 Z"));
                var brown = new Color(0x703321);
                for (int[] p : new int[][]{{40,36},{56,47},{35,53},{47,66},{66,60}})
                    fill(brown,oval(p[0],p[1],4,4));
                fill(hot,oval(71,21,4,4)); fill(ICE,oval(79,30,3,3));
            }
            case "cosmic" -> {
                repeat(3,()->{
                    line(hue,3.5,oval(50,50,14,33));
                    fill(ICE,oval(50,17,4,4));
                });
                gem(hot,50,50,11,15);
                gleam(50,45,7);
            }
            case "approach" -> {
                repeat(4,()->seal(39,19,61,19,50,36));
                line(ICE,2,oval(50,50,24,24));
                gem(hot,50,50,10,13);
            }
            case "jack" -> {
                place(42,48,1,39,()->{
                    seal(29,16,71,21,66,43,55,43,55,82,45,82,45,43,32,43);
                    fill(ICE,31,19,44,21,44,40,35,40);
                    fill(deep,53,23,67,25,64,39,51,38);
                });
                gem(hot,66,61,15,19);
            }
            // Fragments
            case "adaptive1" -> {
                jewel(hue,star(50,50,28,13,5));
                gem(hot,50,50,7,14);
            }
            case "attack_speed" -> {
                seal(24,25,50,40,74,25,67,43,50,52,33,43);
                seal(24,48,50,61,74,48,67,66,50,75,33,66);
            }
            case "haste" -> place(50,50,.94,0,this::dial);
            case "adaptive2" -> {
                jewel(hue,star(50,50,29,12,6));
                gem(hot,50,50,8,12);
            }
            case "move_speed" -> place(52,50,.9,5,this::wing);
            case "scaling2" -> {
                place(50,50,.86,0,this::heart);
                accent(50,30,68,49,56,49,56,63,44,63,44,49,32,49);
            }
            case "health" -> place(50,50,.89,0,this::heart);
            case "tenacity" -> {
                place(50,50,.89,0,this::shield);
                gem(hot,50,48,9,16);
            }
            case "scaling3" -> {
                place(50,50,.86,0,this::heart);
                place(50,49,.5,0,this::plus);
            }
            // Five path insignia
            case "precision" -> {
                mirror(()->seal(15,33,42,43,47,69,27,59,37,55,22,47,33,44));
                place(50,50,.91,0,this::sword);
            }
            case "domination" -> {
                seal(20,24,41,37,50,26,59,37,80,24,72,58,50,81,28,58);
                mirror(()->fill(INK,26,39,46,48,42,59,33,53));
                mirror(()->fill(hot,31,45,44,50,40,54));
                gem(hot,50,39,6,15);
            }
            case "sorcery" -> {
                jewel(hue,star(50,50,33,13,4));
                mirror(()->jewel(hot,star(30,30,9,4,4)));
                gem(ICE,50,50,7,16);
            }
            case "resolve" -> {
                mirror(()->seal(49,74,21,60,18,36,26,48,35,47,29,23,44,35,44,53,48,59));
                fill(hot,31,79,50,56,69,79,50,71);
                gem(hot,50,33,9,17);
            }
            case "inspiration" -> {
                line(hue,5,oval(50,50,28,28));
                repeat(4,()->seal(50,14,57,43,50,50,43,43));
                gem(hot,50,50,13,13);
            }
            default -> throw new IllegalArgumentException(id);
        }
    }
}
