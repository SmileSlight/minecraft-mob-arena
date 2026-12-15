import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Original astronomical inlay for the two rune editors. Run from fullmod with
 * Java 21: java art/BuildRuneObservatory.java. The upper 768 x 460 logical
 * units are the shared background. The bottom strip contains tintable pieces.
 */
public final class BuildRuneObservatory {
    private static final Random rng = new Random(73);
    private static final BufferedImage image = new BufferedImage(1536, 1280, BufferedImage.TYPE_INT_ARGB);
    private static final Graphics2D g = image.createGraphics();
    private static final Color WHITE = Color.WHITE;
    private static final Paint BRASS = new LinearGradientPaint(0, 56, 0, 404,
            new float[]{0,.12f,.33f,.60f,.80f,1}, new Color[]{rgb(0xffe0a2),rgb(0x7e6032),
            rgb(0xa58c5d),rgb(0x302b27),rgb(0x9c7441),rgb(0xffdf97)});

    public static void main(String[] args) throws Exception {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(2, 2);
        sky();
        starChart(355, 265, 117, 0xffd89a);
        starChart(625, 207, 109, 0x9bcaff);
        horizon();
        columns();
        // White, premultiplied-looking masks. The GUI pipeline supplies the path accent.
        mask(56, 536, 0);
        mask(168, 536, 1);
        mask(280, 536, 2);
        mask(392, 536, 3);
        buttons();
        g.dispose();
        var dir = Path.of("src/main/resources/assets/mobarena/textures/gui/match");
        Files.createDirectories(dir);
        ImageIO.write(image, "png", dir.resolve("rune_sky.png").toFile());
    }

    private static Color rgb(int hex) { return new Color(hex); }
    private static Color alpha(int hex, int a) { return new Color((hex & 0xffffff) | a << 24, true); }
    private static void paint(Paint color, Shape shape) { g.setPaint(color); g.fill(shape); }
    private static void pen(Paint color, double size, Shape shape) {
        g.setStroke(new BasicStroke((float)size, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setPaint(color);
        g.draw(shape);
    }
    private static void line(Paint color, double size, double x1, double y1, double x2, double y2) {
        pen(color, size, new Line2D.Double(x1,y1,x2,y2));
    }
    private static Shape polygon(double... p) {
        Path2D path = new Path2D.Double();
        path.moveTo(p[0],p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i],p[i+1]);
        path.closePath();
        return path;
    }
    private static Shape circle(double x, double y, double radius) {
        return new Ellipse2D.Double(x-radius, y-radius, 2*radius, 2*radius);
    }
    private static void haze(double x, double y, double width, double height, int hue, int opacity) {
        var transform = g.getTransform();
        g.translate(x, y);
        g.scale(width, height);
        paint(new RadialGradientPaint(0,0,1, new float[]{0,.35f,.65f,1},
                new Color[]{alpha(hue,opacity),alpha(hue,opacity*2/3),alpha(hue,opacity/4),alpha(hue,0)}),
                circle(0,0,1));
        g.setTransform(transform);
    }
    private static void gleam(double x, double y, double w, double h, int hue, int a) {
        paint(alpha(hue,a), polygon(x-w,y,x-w*.16,y-h*.13,x,y-h,x+w*.16,y-h*.13,
                x+w,y,x+w*.16,y+h*.13,x,y+h,x-w*.16,y+h*.13));
    }
    private static void gem(double x, double y, double w, double h) {
        paint(rgb(0xe9c689),polygon(x-w,y,x,y-h,x+w,y,x,y+h));
        paint(rgb(0x785231),polygon(x-w,y,x,y+h,x+w,y,x,y+h*.35));
        paint(rgb(0xfff0c5),polygon(x-w,y,x,y-h,x,y));
        paint(rgb(0x132539),polygon(x-w*.45,y,x,y-h*.5,x+w*.45,y,x,y+h*.5));
    }
    private static void sky() {
        paint(new LinearGradientPaint(0,0,0,460, new float[]{0,.35f,.70f,.84f,1},
                new Color[]{rgb(0x040815),rgb(0x061224),rgb(0x12334a),rgb(0x245372),rgb(0x071426)}),
                new Rectangle(0,0,768,460));
        haze(274,252,118,214,0x4b68a0,63);
        haze(585,190,156,171,0x355c99,92);
        haze(401,186,129,164,0x855b5e,74);
        haze(172,203,128,132,0x1e639a,107);
        haze(371,349,214,100,0x39788e,93);
        for (int i=0; i<2600; i++) {
            double x = 220 + rng.nextDouble()*552;
            double y = 316-(x-220)*.28 + 24*Math.sin(x*.047) + rng.nextGaussian()*25;
            haze(x,y,5+rng.nextDouble()*28,3+rng.nextDouble()*17, i%2==0?0xc3a5f8:0x7bb8df,2+rng.nextInt(5));
        }
        for (int i=0; i<1550; i++) {
            double x=rng.nextDouble()*768, y=rng.nextDouble()*391+10;
            double r=.15+.48*rng.nextDouble();
            int hue=i%3==0?0xffd89b:0x9cd8ff;
            paint(alpha(hue,40+rng.nextInt(125)),circle(x,y,r));
            if (i%50==0) {
                haze(x,y,6,6,hue,67);
                gleam(x,y,1.5,3,hue,183);
            }
        }
        for (int i=0; i<11; i++) {
            double x=230+rng.nextDouble()*495,y=95+rng.nextDouble()*218;
            for (int j=0; j<4; j++) {
                double xx=x+rng.nextDouble()*27-10, yy=y+rng.nextDouble()*24-6;
                line(alpha(0xbdd8ff,43),.45,x,y,xx,yy);
                paint(alpha(0xc9deff,120),circle(x,y,.83));
                x=xx;y=yy;
            }
        }
    }

    private static void starChart(int x, int y, int radius, int hue) {
        var transform=g.getTransform();
        g.translate(x,y);
        for (double factor:new double[]{.49,.72,.94,.965,1}) {
            pen(alpha(hue,factor==1?68:41),factor==1?.64:.45,circle(0,0,radius*factor));
        }
        for (int i=0;i<120;i++) {
            line(alpha(hue,i%5==0?102:66),i%5==0?.68:.38,0,radius-3,0,radius-(i%5==0?8:5));
            if (i%15==0) {
                line(alpha(hue,31),.5,0,-radius,0,radius);
                gleam(0,radius-2,2.2,5,hue,158);
            }
            g.rotate(Math.PI/60);
        }
        for (int i=0;i<3;i++) {
            g.rotate(Math.PI/3);
            pen(alpha(hue,40),.48,new Ellipse2D.Double(-radius,-42,radius*2,84));
        }
        g.setTransform(transform);
    }

    private static void horizon() {
        for (int layer=0;layer<4;layer++) {
            int base=324+layer*22;
            Path2D ridge=new Path2D.Double();
            ridge.moveTo(0,460);
            for(int x=0;x<776;x+=5) {
                double height=base+Math.sin(x*.036 + layer*5)*13+Math.cos(x*.086+layer)*9;
                height-=Math.max(0,60-Math.abs(x-489))*(.95-layer*.07);
                height-=Math.max(0,x-720)*1.4;
                ridge.lineTo(x,height+rng.nextGaussian()*4);
            }
            ridge.lineTo(776,460);ridge.closePath();
            paint(new GradientPaint(0,base-28,alpha(0x041329,112+30*layer),0,base+32,
                    alpha(0x153146,130+18*layer)),ridge);
        }
        for (var t : new int[][]{{231,348,48},{242,355,40},{458,341,43},{477,322,75},
                {494,330,131},{508,325,68},{527,358,61},{725,361,43},{752,375,89},{766,338,91}}) {
            int x=t[0], y=t[1], h=t[2], w=h/13+1;
            paint(new GradientPaint(0,y-h,rgb(0x0b1c32),0,y,rgb(0x061321)),
                polygon(x-w,y,x-w*.7,y-h*.58,x-w,y-h*.62,x-w*.55,y-h*.62,
                        x-w*.55,y-h*.71,x,y-h,x+w*.55,y-h*.71,x+w*.55,y-h*.62,x+w,y-h*.62,
                        x+w*.7,y-h*.58,x+w,y));
            for(int i=0;i<h/12;i++) {
                int l=y-h*6/10+6+i*5;
                paint(alpha(0xdab482,96),new Rectangle(x-1,l,1,3));
            }
        }
        paint(new GradientPaint(0,280,alpha(0x051120,0),0,405,alpha(0x020d18,218)),
                new Rectangle(0,280,768,125));
    }

    private static void columns() {
        paint(new GradientPaint(0,0,alpha(0x050e1e,220),218,0,alpha(0x091426,168)),new Rectangle(5,55,213,349));
        paint(new GradientPaint(0,55,alpha(0x020b18,181),0,149,alpha(0x020b18,110)),new Rectangle(218,55,545,349));
        for (int x:new int[]{218,491}) {
            line(BRASS,.8,x,55,x,404);
            for (int sign:new int[]{-1,1}) {
                pen(BRASS,.62,polygon(x,55,x+sign*16,55,x+sign*3,71,x,95));
                pen(BRASS,.62,polygon(x,404,x+sign*16,404,x+sign*3,388,x,364));
            }
            for (int y:new int[]{77,382}) gem(x,y,3,7);
            gem(x,218,4.5,10);
        }
        for(int x:new int[]{355,625}) {
            for(int sign:new int[]{-1,1}) {
                int end=x+sign*116;
                line(alpha(0xc1aa80,120),.63,x+sign*57,74,end,74);
                gleam(x+sign*57,74,4,3,0xffd18c,198);
                line(alpha(0xb6d7df,89),.55,x,141,end,141);
            }
            gem(x,141,3,3);
        }
        for(int y:new int[]{235,295,329,363,397}) {
            line(alpha(0xb6d7df,65),.66,22,y,200,y);
        }
        line(alpha(0xd9bc8d,135),.72,35,194,192,194);
        gem(113,194,3,3);
        for(int sign:new int[]{-1,1}) {
            line(alpha(0xe4bf85,154),.6,625+sign*51,279,625+sign*111,279);
            gem(625+sign*111,279,2,2);
        }
        for (int y:new int[]{54,404}) {
            line(alpha(0xd4b47c,160),.8,7,y,761,y);
            gem(384,y,5,5);
        }
        pen(BRASS,1.2,new Rectangle(1,1,766,458));
        pen(alpha(0xffcc7b,90),.65,new Rectangle(4,4,760,452));
        for (int x:new int[]{7,761}) for (int y:new int[]{7,453}) gem(x,y,4,4);
    }

    private static void mask(int x,int y,int type) {
        var transform=g.getTransform();
        g.translate(x,y);
        int w=0xffffff;
        if (type==0) {
            haze(0,0,56,56,w,224);
            haze(0,0,33,33,w,200);
        } else if (type==1 || type==2) {
            boolean key=type==2;
            if (key) pen(alpha(w,113),.8,circle(0,0,46));
            pen(alpha(w,179),1.1,circle(0,0,40));
            for (int a=0;a<4;a++) {
                pen(alpha(w,231),2.6,new Arc2D.Double(-43,-43,86,86,21,48,Arc2D.OPEN));
                paint(WHITE,polygon(-7,42,0,54,7,42,0,46));
                paint(WHITE,polygon(-3,41,0,45,3,41,0,38));
                if(key) {
                    for (int n=0;n<5;n++) {
                        double t=Math.toRadians(25+n*10);
                        double r=n==2?53:49;
                        line(alpha(w,191),1.2,46*Math.cos(t),46*Math.sin(t),r*Math.cos(t),r*Math.sin(t));
                    }
                }
                g.rotate(Math.PI/2);
            }
        } else {
            haze(0,0,52,52,w,131);
            gleam(0,0,44,54,w,247);
            g.rotate(Math.PI/4);
            gleam(0,0,21,24,w,161);
        }
        g.setTransform(transform);
    }

    private static void buttons() {
        g.translate(456,480);
        var outer=polygon(2,26,18,2,202,2,218,26,202,50,18,50);
        var inner=polygon(8,26,21,6,199,6,212,26,199,46,21,46);
        paint(new LinearGradientPaint(0,2,0,50,new float[]{0,.15f,.55f,.8f,1},
            new Color[]{rgb(0xffe3a7),rgb(0x8d602e),rgb(0xb69053),rgb(0x825320),rgb(0xe9bb70)}),outer);
        paint(rgb(0x08182a),polygon(4,26,19,4,201,4,216,26,201,48,19,48));
        paint(new GradientPaint(0,4,rgb(0x206981),0,48,rgb(0x08243e)),inner);
        pen(rgb(0x51a6b2),.8,inner);
        haze(110,42,85,9,0x4ccef1,98);
        for(int x:new int[]{19,201}) gem(x,26,5,8);
        g.translate(0,64);
        var stripe=new LinearGradientPaint(0,0,260,0,new float[]{0,.035f,.16f,.75f,1},
                new Color[]{alpha(0xffffff,0),alpha(0xffffff,205),alpha(0xffffff,151),alpha(0xffffff,62),alpha(0xffffff,0)});
        paint(stripe,polygon(2,24,12,2,258,2,258,46,12,46));
        line(WHITE,2.1,9,23,14,8);line(WHITE,2.1,9,25,14,40);
        g.translate(-456,-544);
    }
}
