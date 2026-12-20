import dev.mobarena.fullmod.match.MatchItems;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Paints all shop and summoner tiles in catalogue order. An optional output path supports isolated previews.
 * Run from fullmod after compileJava with JDK 21:
 * java -cp build/classes/java/main art/BuildShopArt.java
 * For just the Cleaver status, append --cleaver-status and an optional textures root.
 */
public class BuildShopArt {
    static final Color BLACK = new Color(0x101324), GOLD = new Color(0xffd780),
            BRONZE = new Color(0x813b22), STEEL = new Color(0x9cafcc), WHITE = new Color(0xffffe8);
    final Graphics2D g;
    final Color color, light, mid, dark;
    BuildShopArt(Graphics2D g, Color color) {
        this.g = g;
        this.color = color;
        light = mix(color, WHITE, .6);
        mid = mix(color, BLACK, .39);
        dark = mix(color, BLACK, .77);
    }
    static Color mix(Color a, Color b, double t) {
        return new Color((int)(a.getRed()*(1-t)+b.getRed()*t), (int)(a.getGreen()*(1-t)+b.getGreen()*t),
                (int)(a.getBlue()*(1-t)+b.getBlue()*t));
    }
    void draw(Paint fill, Color edge, double width, Shape shape) {
        if (fill != null) { g.setPaint(fill); g.fill(shape); }
        if (width > 0) {
            g.setColor(edge);
            g.setStroke(new BasicStroke((float)width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(shape);
        }
    }
    static Shape path(double... xy) {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(xy[0],xy[1]);
        for (int i=2;i<xy.length;i+=2) p.lineTo(xy[i],xy[i+1]);
        return p;
    }
    void fill(Paint c, double... xy) { draw(c,null,0,path(xy)); }
    void line(Color c,double width,double... xy) { draw(null,c,width,path(xy)); }
    void facet(Paint c, double... xy) {
        var shape=(Path2D)path(xy); shape.closePath(); draw(c,BLACK,3.4,shape);
    }
    void ellipse(Paint c,Color rim,double width,double x,double y,double a,double b) {
        draw(c,rim,width,new Ellipse2D.Double(x-a,y-b,2*a,2*b));
    }
    Paint gradient(Color a, Color b) {return new GradientPaint(37,19,a,68,84,b);}
    void metal(double... xy) { facet(gradient(WHITE,BRONZE),xy); }
    void glow(double x,double y,double radius,Color c) {
        var p = new RadialGradientPaint((float)x,(float)y,(float)radius,new float[]{0,1},
                new Color[]{c,new Color(c.getRed(),c.getGreen(),c.getBlue(),0)});
        ellipse(p,null,0,x,y,radius,radius);
    }
    void flash(double x,double y,double r,Color c) {
        fill(c,x-r,y,x-2,y-1.5,x,y-r,x+2,y-1.5,x+r,y,x+2,y+1.5,x,y+r,x-2,y+1.5);
    }
    void gem(double x,double y,double a,double b) {
        facet(dark,x-a,y,x-a*.65,y-b*.71,x,y-b,x+a*.65,y-b*.71,x+a,y,x,y+b);
        fill(mid,x,y-b,x+a*.65,y-b*.71,x+a,y,x,y+b);
        fill(light,x-a,y,x-a*.65,y-b*.71,x,y-b,x,y+b);
        fill(color,x-a*.46,y,x,y-b,x+a*.48,y,x,y+b);
        fill(WHITE,x-a*.65,y-b*.71,x,y-b,x-a*.46,y);
        fill(light,x-a*.46,y,x,y-b,x+.12*a,y-.18*b);
        line(WHITE,1.6,x-a,y,x-a*.65,y-b*.71,x,y-b);
        line(color,1.4,x+a,y,x,y+b);
    }
    void ball(double x,double y,double r) {
        Paint p = new RadialGradientPaint((float)(x-.3*r),(float)(y-.35*r),(float)(1.4*r),
                new float[]{0,.3f,.71f,1},new Color[]{WHITE,color,dark,light});
        ellipse(p,BLACK,3,x,y,r,r);
        ellipse(null,light,1.3,x,y,r-1.6,r-1.6);
        flash(x-r*.35,y-r*.55,r*.45,WHITE);
    }
    void dial(boolean ticks) {
        ellipse(gradient(GOLD,BRONZE),BLACK,4,50,50,38,38);
        ellipse(gradient(mid,dark),GOLD,2,50,50,31,31);
        for(int i=0;i<12;i++) {
            if(ticks || i%3==0) line(i%3==0?WHITE:GOLD,i%3==0?3:1.8,50,21,50,i%3==0?28:24);
            g.rotate(Math.PI/6,50,50);
        }
        line(WHITE,3,50,27,50,50,66,59);
        ball(50,50,6);
    }
    void mirror(Runnable draw) {
        draw.run();
        g.translate(100,0);g.scale(-1,1);draw.run();g.scale(-1,1);g.translate(-100,0);
    }
    void blade(int shape) {
        line(BLACK,12,17,84,53,47);
        line(BRONZE,7,17,84,53,47);
        line(GOLD,2,15,82,50,47);
        if(shape==1) {
            metal(23,40,50,27,58,31,65,16,80,16,96,37,77,54,70,52,59,75);
            facet(gradient(light,mid),34,43,52,33,71,51,60,65);
            line(WHITE,3,28,39,50,28);
            gem(54,48,10,15);
        } else {
            if(shape==2) {
                facet(gradient(light,color),34,55,63,18,92,7,81,38,44,66,59,43);
                fill(mid,38,61,91,8,81,38,43,66);
            } else {
                facet(gradient(light,color),25,51,58,18,90,9,82,40,47,75);
                fill(mid,38,62,90,9,82,40,47,75);
                line(WHITE,2,28,50,59,20,86,12);
            }
            line(light,2,39,61,87,13);
            metal(12,42,35,51,48,65,58,88,39,75,25,61);
            gem(36,64,10,12);
        }
    }
    void bow() {
        line(GOLD,2,15,22,25,75,78,85);
        facet(gradient(light,mid),9,11,37,18,61,29,70,34,82,57,90,92,73,67,61,47,43,33,26,26);
        line(WHITE,2,14,14,40,21,66,33);
        line(BLACK,8,13,87,80,20); line(GOLD,4,13,87,80,20);
        facet(light,63,18,93,6,82,37,78,21);
        line(color,3,19,75,18,82,25,81);
        gem(57,43,8,11);
    }
    void book() {
        facet(gradient(WHITE,BRONZE),12,26,63,8,90,19,92,71,37,94,11,83);
        facet(gradient(light,mid),13,27,64,10,82,24,81,67,29,86);
        line(GOLD,4,14,28,29,38,80,24);line(BLACK,4,28,41,28,84);
        line(WHITE,2,38,88,88,68);
        gem(56,53,16,19);
    }
    void armor(int type) {
        mirror(()->{
            facet(gradient(light,mid),3,50,9,26,31,17,48,43,30,71);
            line(GOLD,3,8,46,21,51,38,43);
            if (type==1) metal(11,40,4,11,22,27,22,8,36,32);
        });
        facet(gradient(color,dark),26,14,50,28,74,14,82,46,71,80,50,91,29,80,18,46);
        mirror(()->{
            fill(gradient(light,mid),26,24,49,39,45,56,24,43);
            line(GOLD,3,27,17,48,29);
            line(light,2,26,54,46,66);
            line(color,2,30,66,46,77);
        });
        if(type==2) metal(19,28,50,14,81,28,76,46,50,68,24,46);
        gem(50,48,12,19);
        line(WHITE,2,9,29,16,25);
    }
    void shield() {
        facet(gradient(WHITE,BRONZE),10,25,50,8,90,25,82,67,50,95,18,67);
        facet(gradient(color,dark),18,30,50,17,82,30,75,63,50,85,25,63);
        mirror(()->{
            line(GOLD,3,24,37,45,49,45,74);
            fill(light,24,31,48,20,39,39);
        });
        gem(50,46,13,22);
    }
    void cape() {
        facet(gradient(light,dark),6,83,26,30,43,9,67,15,73,49,93,75,76,72,50,90,27,72);
        facet(gradient(BLACK,mid),29,47,43,23,56,29,63,47,48,55);
        line(WHITE,2,13,73,29,29,43,12);
        fill(color,26,72,34,52,45,82);
        line(GOLD,3,22,44,46,60,75,43);
        gem(46,59,9,11);
    }
    void wing() {
        facet(gradient(light,mid),13,84,22,44,50,20,94,7,80,36,65,41,81,41,59,61,46,63,57,66,25,79);
        line(WHITE,2,20,75,42,43,86,12);
        line(BLACK,2,38,52,61,50);line(BLACK,2,49,40,69,35);
        fill(light,23,49,42,28,33,50);
        line(GOLD,4,11,87,40,45);
    }
    void boot(int style) {
        if(style%2==1) {
            mirror(()->line(color,3,3,59,31,33));
            g.rotate(.20,50,50);
        }
        facet(gradient(light,dark), 44,14,82,18,72,58,80,73,76,84,54,82,44,88,10,84,8,71,37,54);
        metal(42,8,87,14,85,30,39,25);
        fill(color,41,31,58,34,53,58,23,68,42,53);
        line(WHITE,3,11,73,29,63,47,60,61,70);
        line(GOLD,3,14,81,42,84,52,78,74,81);
        if(style==1||style==5) {
            metal(52,54,95,18,89,39,75,49,89,47,78,60,56,63);
        } else if(style==2||style==6) {
            metal(35,35,57,44,74,38,70,57,47,62,32,52);
        } else if(style==3) {
            fill(GOLD,72,30,49,49,61,49,47,71,79,43,67,43);
        } else if(style==4) {
            ellipse(GOLD,null,0,72,40,16,16);ellipse(mid,null,0,80,33,16,16);
        }
        gem(51,51,8,11);
    }
    void star(int count,double length) {
        for(int i=0;i<count;i++) {
            facet(gradient(light,color),50,50,40,29,50,50-length,60,29);
            fill(mid,50,50-length,60,29,50,50);
            line(WHITE,1.6,42,29,50,52-length);
            g.rotate(Math.PI*2/count,50,50);
        }
        ball(50,50,13);
    }
    void lantern() {
        ellipse(null,GOLD,4,50,20,11,15);
        facet(gradient(WHITE,color),23,32,78,32,67,80,50,93,33,80);
        mirror(()->line(BRONZE,4,34,35,41,77));
        metal(14,36,50,16,86,36,61,42,39,42);
        metal(28,79,50,70,72,79,50,89);
        flash(50,56,19,WHITE);
        glow(50,56,26,light);
    }
    void tree() {
        for(int i=0;i<5;i++) ellipse(gradient(color,mid),BLACK,3,50+Math.cos(i*1.25)*22,42+Math.sin(i*1.25)*20,22,20);
        metal(13,84,40,66,39,47,20,28,45,39,57,17,55,46,80,32,61,55,61,68,86,84,53,77,44,92,39,77);
    }
    void anchor() {
        line(BLACK,15,50,21,50,83);
        line(GOLD,8,50,21,50,83);
        line(GOLD,6,24,40,76,40);
        ellipse(null,BLACK,13,50,20,11,11);
        ellipse(null,GOLD,7,50,20,11,11);
        mirror(()->facet(gradient(light,mid),54,72,25,63,31,52,5,42,10,72,17,66,50,94));
        gem(50,69,11,14);
    }
    void belt() {
        facet(gradient(light,dark),5,39,95,39,92,74,8,74);
        mirror(()->{
            metal(11,28,22,9,33,28,33,66,10,66);
            fill(color,12,70,22,94,32,70);
            fill(WHITE,18,71,22,84,26,71);
        });
        metal(28,34,72,34,72,78,28,78);
        gem(50,56,17,20);
    }
    void banner() {
        line(BLACK,11,22,91,33,12);
        line(GOLD,5,22,91,33,12);
        facet(gradient(color,mid),33,14,64,25,94,21,76,43,88,69,57,69,25,56);
        line(GOLD,2,29,53,59,66,83,66);
        flash(54,42,18,WHITE);
    }
    void flask() {
        facet(gradient(light,dark),37,19,63,19,63,36,84,53,78,82,50,92,22,82,16,53,37,36);
        metal(31,12,69,12,65,26,35,26);
        fill(color,20,61,45,51,79,59,72,79,50,87,27,78);
        flash(42,66,16,WHITE);
    }
    void sleigh() {
        facet(gradient(light,mid),6,18,36,26,42,49,73,48,93,29,89,57,62,70,27,65);
        line(WHITE,4,19,29,34,55,72,56);
        line(GOLD,6,31,64,31,79,70,79,70,63);
        line(WHITE,5,12,83,76,83,92,71);
        gem(54,58,12,14);
    }
    void hat() {
        ellipse(gradient(light,dark),BLACK,3,50,72,45,15);
        facet(gradient(color,dark),19,69,40,19,68,5,88,30,64,22,67,42,81,70,55,78);
        facet(gradient(GOLD,BRONZE),25,51,53,58,73,49,79,65,50,74,19,66);
        gem(49,61,12,15);
    }
    void hourglass() {
        mirror(()->{
            line(BLACK,9,22,14,22,86);
            line(GOLD,4,22,14,22,86);
        });
        facet(gradient(WHITE,mid),26,17,74,17,70,36,56,50,70,66,74,83,26,83,30,66,44,50,30,36);
        fill(color,31,29,69,29,50,50);
        fill(GOLD,35,80,50,62,65,80);
        line(WHITE,2,50,37,50,65);
        metal(15,8,85,8,82,19,18,19);
        metal(18,81,82,81,85,92,15,92);
    }
    void rotate(double angle, Runnable paint) {
        AffineTransform save = g.getTransform();
        g.rotate(angle, 50, 50);
        paint.run();
        g.setTransform(save);
    }
    void inset(double x, double y, double scale, Runnable paint) {
        AffineTransform save = g.getTransform();
        g.translate(x-scale*50, y-scale*50);
        g.scale(scale, scale);
        paint.run();
        g.setTransform(save);
    }
    void eye(boolean onStand) {
        if (onStand) {
            line(GOLD,6,50,87,50,58);
            line(GOLD,3,15,15,50,39,85,15);
        } else mirror(()->metal(5,15,44,35,33,77,10,59,26,57,5,39,23,40));
        metal(6,49,29,31,50,24,72,30,94,49,74,66,51,74,27,68);
        ball(50,49,22);
        fill(BLACK,50,32,56,50,50,66,44,50);
        flash(56,40,8,WHITE);
    }
    void heart() {
        facet(gradient(light,mid),50,87,10,43,14,22,30,14,50,29,70,14,86,22,90,43);
        fill(color,50,83,49,34,74,19,85,41);
        line(WHITE,3,15,39,20,25,32,20);
        fill(light,18,38,37,28,42,69);
    }
    void lens(boolean focus) {
        line(BLACK,13,14,86,41,59);
        line(GOLD,8,13,86,41,58);
        g.translate(8,-8);
        ellipse(gradient(GOLD,BRONZE),BLACK,3,50,50,33,33);
        ball(50,50,26);
        if (focus) {
            ellipse(null,GOLD,2,50,50,17,17);
            line(WHITE,3,50,18,50,82);
            line(WHITE,3,18,50,82,50);
        } else line(light,3,57,26,44,54,64,45,51,74);
    }
    void fang() {
        facet(gradient(WHITE,color),19,84,41,51,43,20,85,23,70,51,52,73);
        metal(38,12,90,16,83,37,37,32);
        gem(62,25,9,11);
    }
    void crescent(boolean handle) {
        if (handle) {
            line(BLACK,11,22,86,56,20);
            line(GOLD,5,22,86,56,20);
        }
        facet(gradient(light,color),10,32,38,11,72,9,89,29,90,55,76,78,51,91,71,62,70,40,52,23);
        fill(mid,52,23,78,23,85,40,83,58,67,79,74,55,70,36);
        line(WHITE,2,17,29,39,15,70,12);
        if (handle) gem(52,23,9,15);
        else ball(38,54,25);
    }
    void pendant() {
        line(GOLD,4,10,9,50,53,90,9);
        ellipse(gradient(GOLD,BRONZE),BLACK,3,50,56,30,36);
        gem(50,56,20,31);
    }
    void chalice() {
        metal(15,15,85,15,75,47,55,62,56,76,75,86,25,86,44,76,45,62,25,47);
        ellipse(color,WHITE,2,50,17,31,9);
        gem(50,44,10,16);
    }
    void ring(boolean cursed) {
        ellipse(null,BLACK,18,49,60,31,29);
        ellipse(null,cursed?mid:GOLD,12,49,60,31,29);
        ellipse(null,light,2,49,60,36,34);
        if (cursed) {
            mirror(()->metal(10,7,50,36,29,45));
            gem(50,32,23,24);
            fill(BLACK,50,17,57,34,50,47,43,34);
        } else {
            mirror(()->metal(17,24,50,36,50,51,26,46));
            gem(50,29,16,22);
        }
    }
    void pet(int style) {
        mirror(()->{
            if (style==0) metal(9,9,31,25,46,4,40,40,17,44);
            if (style==1) facet(gradient(light,color),5,29,37,35,50,4,66,47,28,69,9,54,22,52);
            if (style==2) {
                facet(gradient(color,mid),7,4,41,36,16,59);
                fill(WHITE,14,17,33,33,23,45);
            }
            facet(gradient(light,mid),6,46,30,26,53,28,53,87,31,81,12,67,23,66);
        });
        mirror(()->{
            fill(BLACK,17,40,43,52,40,65,29,62);
            line(WHITE,3,27,50,38,57);
            facet(gradient(WHITE,STEEL),21,71,43,61,53,71,50,90);
        });
        facet(BLACK,41,67,59,67,50,77);
        if (style==0) flash(50,33,13,GOLD);
        if (style==1) gem(50,33,10,16);
        if (style==2) fill(WHITE,41,24,50,44,59,24);
    }
    void map() {
        mirror(()->{
            facet(gradient(WHITE,BRONZE),6,18,26,9,48,22,54,88,27,75,8,86);
            line(GOLD,2,27,13,28,70);
        });
        line(mid,6,15,58,25,50,32,55,50,47,61,49,83,26);
        line(WHITE,2,16,58,25,50,32,55,50,47,61,49,83,26);
        ball(48,48,17);
        flash(48,48,15,WHITE);
    }
    void constellation(int count, double radius) {
        for (int n=0;n<count;n++) {
            double t=n*Math.PI*2/count;
            rotate(t,()->gem(50,50-radius,10,14));
        }
        ball(50,50,15);
    }
    void wings() {
        mirror(()->{
            facet(gradient(light,mid),51,51,6,11,10,39,24,48,9,44,19,63,41,71,22,76,50,88);
            line(WHITE,2,12,23,37,52,50,54);
            line(GOLD,2,18,53,43,65);
        });
    }
    void tear() {
        facet(gradient(light,dark),50,4,75,40,83,62,77,79,50,94,26,80,17,62,24,42);
        ball(50,61,25);
        fill(light,50,12,29,48,45,39);
        line(WHITE,2,49,13,28,44);
    }
    void gauntlet() {
        facet(gradient(color,mid),12,40,76,15,91,37,75,71,83,83,40,95,35,78);
        for (int i=0;i<4;i++) {
            int x=8+16*i, y=30-i*6;
            metal(x,y,x+13,y-5,x+23,y+23,x+10,y+29);
        }
        metal(28,76,78,58,89,77,37,94);
        gem(58,76,10,13);
        facet(gradient(light,color),67,35,80,16,94,21,89,48,61,64,49,49);
    }
    void axe(boolean broad) {
        line(BLACK,13,14,86,80,20);
        line(BRONZE,8,14,86,80,20);
        line(GOLD,2,11,83,75,19);
        if (broad) {
            metal(10,9,33,17,64,32,77,57,88,72,58,92,50,67,29,54,8,51);
            facet(gradient(color,mid),14,13,60,32,77,63,43,55,23,39);
            line(WHITE,3,13,48,37,56,50,68,58,88);
        } else {
            mirror(()->facet(gradient(light,mid),8,11,44,25,58,48,31,72,13,53,30,53,20,37));
            gem(50,38,12,20);
        }
    }
    void spear(boolean fork) {
        line(BLACK,11,10,91,73,29);
        line(GOLD,6,10,91,73,29);
        line(WHITE,2,10,88,73,26);
        if (fork) {
            metal(18,19,40,37,62,42,53,58,26,46);
            metal(80,81,65,58,56,36,41,47,53,71);
        }
        facet(gradient(light,mid),37,42,64,19,95,5,82,36,55,65,55,45);
        fill(light,44,38,94,6,56,42);
        line(WHITE,2,42,40,91,8);
        gem(51,50,8,12);
    }
    void cannon(boolean revolving) {
        facet(BRONZE,8,55,51,47,46,67,15,93);
        metal(10,46,61,8,90,45,42,79);
        facet(gradient(color,dark),8,50,56,18,82,47,38,75);
        ellipse(gradient(GOLD,BRONZE),BLACK,3,71,30,23,23);
        if (revolving) {
            for (int i=0;i<5;i++) ellipse(BLACK,light,1,71+12*Math.cos(i*1.257),30+12*Math.sin(i*1.257),5,5);
            ball(71,30,5);
        } else {
            ellipse(BLACK,GOLD,2,71,30,15,15);
            flash(71,30,13,color);
        }
        gem(33,53,10,14);
    }
    void mask(boolean horns) {
        mirror(()-> {
            if (horns) metal(8,4,37,22,36,50,17,41);
            facet(gradient(light,dark),12,32,34,14,52,27,50,91,25,73);
            fill(mid,13,32,46,36,25,73);
            fill(BLACK,17,37,45,46,41,58,30,55);
            line(WHITE,2,26,44,40,51);
            line(GOLD,2,33,63,43,79);
        });
        gem(50,32,9,14);
    }
    void staff(int style) {
        line(BLACK,12,15,90,67,32);
        line(GOLD,7,15,90,67,32);
        line(WHITE,2,13,88,65,30);
        if (style==0) {
            metal(30,20,36,51,56,67,83,68,81,51,52,43);
            gem(65,31,21,27);
        } else if (style==1) {
            inset(62,35,.69,()->star(6,44));
        } else if (style==2) {
            inset(62,35,.67,()->dial(true));
        } else {
            inset(62,35,.72,()->tear());
        }
    }
    void flames() {
        facet(gradient(color,dark),50,93,17,76,10,41,30,59,31,27,54,4,54,34,74,21,72,51,90,36,84,73);
        fill(light,30,74,44,41,52,56,66,38,64,60,73,54,63,79,50,85);
        flash(51,66,16,WHITE);
    }
    void bolt() {
        facet(gradient(WHITE,color),63,4,14,57,44,57,30,96,87,34,58,34);
        line(WHITE,3,60,11,21,54);
    }
    void arrow() {
        line(BLACK,11,18,82,74,26);
        line(light,6,18,82,74,26);
        facet(gradient(WHITE,color),34,27,94,6,73,66,61,39);
        fill(mid,61,39,93,7,73,61);
        fill(color,9,61,28,51,29,71,51,73,35,93,12,88);
        line(GOLD,2,14,85,86,14);
    }
    void horn() {
        metal(10,55,22,43,43,63,57,53,71,30,94,49,81,77,55,89,28,80);
        facet(gradient(light,color),62,32,76,16,97,12,92,51,80,65);
        line(WHITE,3,68,31,78,20,93,16);
        gem(49,71,10,13);
    }
    // Summoner pictograms use a large light silhouette and a secondary coloured aura.
    // Keep the silhouette readable in the 16px minimised combat bar.
    void streak(Color ink, double x1, double y1, double x2, double y2, double width) {
        double angle = Math.atan2(y2 - y1, x2 - x1);
        double dx = width * Math.sin(angle), dy = width * Math.cos(angle);
        fill(ink,x1,y1,x2+dx,y2-dy,x2-dx,y2+dy);
    }
    void blink(boolean hex) {
        Color core = hex ? new Color(0x6efff5) : new Color(0xffe150);
        Color rim = hex ? new Color(0x3673fd) : new Color(0xf76e05);
        glow(50,45,61,rim);
        for(int i=0;i<7;i++) streak(i%2==1 ? core : light, -5,62+i*6,43+i*8,26+i*4,2);
        if (hex) {
            for(int i=0;i<6;i++) rotate(Math.PI*i/3,()->{
                facet(gradient(GOLD,BRONZE),25,11,43,6,53,10,72,9,66,19,34,19);
                line(core,2,34,21,66,21);
                line(WHITE,1.7,29,12,43,8);
            });
        }
        // Trailing rays, then an airborne runner emerging from the flash.
        fill(core,2,78,43,39,57,35,36,56,48,54,15,95,24,73);
        facet(gradient(BLACK,mid),6,68,42,49,53,34,40,36,21,52,35,28,63,21,
                74,35,70,42,83,42,97,27,88,53,65,57,60,51,54,57,71,61,
                81,89,62,72,37,72,39,63);
        line(WHITE,3,8,67,42,49,52,35);
        fill(core,34,29,60,22,51,30,37,32,23,48);
        fill(core,55,54,72,62,80,86,65,68,39,67);
        ellipse(gradient(light,mid),BLACK,3,78,20,10,12);
        fill(BLACK,69,20,88,14,86,23,79,30,71,28);
        line(WHITE,2,81,22,86,20);
        glow(37,51,21,core);
        flash(37,51,15,WHITE);
    }
    void teleport() {
        Color beam = new Color(0xffc6fa);
        for (int x : new int[]{29,40,60,71}) streak(color, x, -4, 50+(x-50)*.88, 80, 3.7);
        ellipse(gradient(mid,dark),BLACK,4,50,74,44,18);
        ellipse(null,color,4,50,74,42,17);
        ellipse(null,beam,2.5,50,74,31,11);
        fill(gradient(light,color),35,19,65,19,56,77,44,77);
        mirror(()->{
            line(WHITE,2,9,73,14,67,24,63);
            fill(beam,6,32,35,14,21,31,31,27,17,49,20,35);
            line(color,2,30,19,23,28);
        });
        facet(gradient(WHITE,color),50,2,78,34,58,27,50,72,42,27,22,34);
        fill(WHITE,50,3,50,54,42,24,25,32);
        fill(mid,51,11,71,31,55,23,51,47);
        glow(50,75,16,beam);
        flash(50,75,14,WHITE);
    }
    void ignite() {
        Color ember = new Color(0xff9305), sun = new Color(0xffef6d);
        glow(51,49,61,new Color(0xcb1017));
        // Flame tongues lean against the direction of the ascending sparks.
        Path2D.Double plume = new Path2D.Double();
        plume.moveTo(50,95);
        plume.curveTo(29,95,0,70,17,34);
        plume.quadTo(16,52,33,55);
        plume.curveTo(23,21,54,23,42,0);
        plume.quadTo(72,13,63,45);
        plume.quadTo(80,33,78,20);
        plume.curveTo(104,64,74,96,50,95);
        draw(gradient(ember,color),BLACK,3,plume);
        fill(gradient(WHITE,sun),18,48,37,66,36,43,51,22,54,59,80,43,70,75,51,92,30,79);
        glow(49,65,23,WHITE);
        facet(gradient(mid,BLACK),28,60,40,50,64,52,70,65,62,77,59,87,42,87,38,77);
        mirror(()->{
            fill(sun,32,60,47,66,45,73,36,70);
            line(ember,2,45,86,45,81);
        });
        fill(ember,50,69,53,77,47,77);
        fill(ember,16,20,26,25,23,38);
        flash(83,16,7,sun);
    }
    void barrier() {
        Color gold = new Color(0xffb92b);
        ellipse(null,mid,5,50,51,49,47);
        mirror(()->{
            line(light,2,5,64,10,77,21,86);
            fill(color,5,15,18,26,20,42);
        });
        facet(gradient(WHITE,gold),50,4,88,23,86,53,74,73,50,94,26,73,14,53,12,23);
        facet(gradient(mid,BLACK),50,14,80,29,77,51,68,69,50,83,32,69,23,51,20,29);
        fill(gradient(color,BRONZE),28,32,50,20,50,77,35,65,28,50);
        mirror(()->{
            fill(light,16,26,50,9,31,23,23,27,22,50);
            line(color,2,28,38,31,53,40,64);
        });
        glow(50,43,20,color);
        fill(WHITE,50,18,56,38,74,43,56,48,50,70,44,48,26,43,44,38);
        flash(80,21,10,WHITE);
    }
    void heal() {
        glow(50,50,53,new Color(0x03b765));
        mirror(()->{
            facet(gradient(light,mid),48,81,19,67,3,26,28,47,19,38,14,14,43,37,50,74);
            fill(mid,30,56,11,40,26,68,43,74);
            line(WHITE,2,15,16,34,32);
            fill(light,13,69,36,82,50,93,29,88);
        });
        glow(51,43,31,WHITE);
        facet(gradient(WHITE,light),41,13,59,13,59,33,78,33,78,52,59,52,
                59,73,41,73,41,52,22,52,22,33,41,33);
        line(color,3,26,48,45,48,45,68,55,68);
        fill(WHITE,45,17,56,17,56,37,74,37,74,44,45,44);
        flash(50,19,9,WHITE);
    }
    void exhaust() {
        Color amber = new Color(0xffbd30);
        glow(50,50,52,new Color(0xbd4112));
        // Bound, bowed figure under descending pressure.
        fill(amber,9,6,50,17,91,6,77,24,50,34,23,24);
        fill(WHITE,10,7,50,18,89,7,50,24);
        mirror(()->{
            fill(amber,6,28,24,39,29,55,17,47);
            line(color,2,14,52,22,69,30,73);
        });
        facet(gradient(mid,BLACK),47,84,22,74,29,59,45,49,61,51,77,66,87,91,64,79,49,96,58,69,47,62,35,70);
        ellipse(gradient(BLACK,mid),BLACK,3,50,45,12,13);
        line(WHITE,2,40,43,48,47,56,47);
        for (int i=0;i<2;i++) {
            int y=47+i*14;
            var bind = new QuadCurve2D.Double(17,y,50,y+23,83,y);
            draw(null,BLACK,9,bind);
            draw(null,amber,5,bind);
            draw(null,WHITE,1.4,bind);
        }
    }
    void cleanse() {
        Color sky = new Color(0x70eaff);
        glow(49,50,47,new Color(0x4784fc));
        for (int i=0;i<2;i++) rotate(i*Math.PI, ()->{
            // Each side of a snapped chain has one open and one closed link.
            rotate(-.73, ()->{
                var link = new RoundRectangle2D.Double(-10,39,34,22,20,20);
                draw(null,BLACK,12,link);
                draw(null,STEEL,8,link);
                draw(null,WHITE,2,link);
                var broken = new Path2D.Double();
                broken.moveTo(35,38);
                broken.curveTo(3,32,3,68,35,62);
                draw(null,BLACK,12,broken);
                draw(null,light,8,broken);
                draw(null,WHITE,2,broken);
            });
            streak(sky,54,1,51,37,4);
            streak(light,21,3,39,31,3);
            fill(color,6,21,30,26,33,36);
        });
        glow(50,50,28,sky);
        fill(WHITE,50,11,56,39,76,31,61,46,85,50,58,56,50,89,44,61,25,70,38,54,15,50,42,44);
        flash(25,20,9,WHITE);
    }
    void ghost() {
        // The streaming crest and mask form a single profile at small sizes.
        Color ice = new Color(0x74fff4);
        glow(62,39,50,new Color(0x0266ec));
        facet(gradient(light,mid),87,19,69,9,45,11,32,23,6,34,30,34,16,52,37,46,
                24,66,0,80,32,77,17,94,47,86,69,68,88,67,84,54,96,51,88,36);
        fill(ice,8,33,45,12,73,11,86,20,60,18,35,28);
        fill(gradient(mid,BLACK),35,46,55,28,79,27,85,37,74,45,77,57,64,61,48,80,29,88,50,65,57,49,27,68);
        fill(ice,47,35,69,38,81,35,70,46,60,45);
        line(WHITE,2,55,38,68,41,75,39);
        fill(WHITE,69,25,77,17,84,22,90,38,86,41);
        streak(ice,3,58,44,39,3);
        streak(WHITE,6,78,45,61,2);
        flash(77,35,8,WHITE);
    }
    void smite() {
        Color sun = new Color(0xffdf52);
        glow(50,76,47,new Color(0xff6408));
        mirror(()->{
            facet(gradient(BRONZE,BLACK),5,66,29,77,41,71,50,86,30,96,11,84);
            fill(sun,7,67,30,77,40,73,28,83);
            streak(light,5,31,42,72,3);
            fill(color,4,47,16,51,23,64,10,58);
        });
        facet(gradient(WHITE,sun),44,3,87,3,59,30,78,28,43,77,47,49,27,52);
        fill(WHITE,45,5,77,5,42,36,34,47);
        fill(color,46,74,58,35,73,31);
        glow(46,75,21,sun);
        flash(46,75,19,WHITE);
    }
    void potion(boolean refillable) {
        if (refillable) {
            ellipse(null,BLACK,9,77,46,15,19);
            ellipse(null,GOLD,5,77,46,15,19);
            facet(gradient(light,dark),38,14,62,14,62,34,80,49,77,81,63,91,37,91,23,81,20,49,38,34);
            facet(gradient(color,mid),23,49,77,49,74,80,63,86,37,86,26,80);
            line(GOLD,3,26,78,39,84,61,84,73,78);
            // A turning arrow stamped into the front of the reusable bottle.
            draw(null, WHITE,4,new Arc2D.Double(38,54,24,24,55,270,Arc2D.OPEN));
            fill(WHITE,49,50,65,54,55,65);
        } else {
            facet(gradient(light,dark),38,10,62,10,62,29,38,29);
            ellipse(gradient(light,dark),BLACK,4,50,60,36,35);
            var fluid = new Path2D.Double();
            fluid.moveTo(19,51);
            fluid.curveTo(29,63,59,39,81,51);
            fluid.curveTo(92,101,9,102,19,51);
            draw(gradient(color,mid),BLACK,2,fluid);
            line(light,2,21,53,35,54,57,49,77,51);
            ellipse(light,null,0,35,70,4,4);
            ellipse(light,null,0,58,60,2,2);
            flash(53,66,16,WHITE);
        }
        mirror(()->line(WHITE,3,26,46,31,39,39,35));
        facet(gradient(GOLD,BRONZE),35,7,65,7,61,22,39,22);
        metal(30,19,70,19,67,29,33,29);
        line(WHITE,2,36,22,60,22);
    }
    void biscuit() {
        var cookie = new Area(new Ellipse2D.Double(9,10,80,78));
        for(int[] bite : new int[][]{{64,9},{78,24},{90,40}})
            cookie.subtract(new Area(new Ellipse2D.Double(bite[0]-13,bite[1]-13,26,26)));
        var crust = AffineTransform.getTranslateInstance(1,5).createTransformedShape(cookie);
        draw(BRONZE,BLACK,4,crust);
        draw(gradient(WHITE,color),BLACK,3,cookie);
        draw(null,GOLD,2,cookie);
        for (int[] spot : new int[][]{{31,32},{46,48},{27,61},{57,72},{73,53},{52,29}}) {
            int x=spot[0], y=spot[1];
            facet(gradient(BRONZE,BLACK),x-6,y-1,x,y-6,x+5,y,x+2,y+5,x-4,y+4);
            line(BRONZE,2,x-3,y,x,y-3);
        }
        for (int[] crumb : new int[][]{{70,11},{91,26},{74,33},{47,61},{18,46}})
            ellipse(GOLD,BRONZE,1.5,crumb[0],crumb[1],3,3);
    }
    // Item IDs are stable even when a season reorders the catalogue. Deliberately
    // fail on additions instead of silently reusing an unrelated item's art.
    record Design(int rgb, java.util.function.Consumer<BuildShopArt> paint) {}
    static Design design(String id) {
        return switch (id) {
            case "control_ward" -> new Design(0xff3063, p -> p.eye(true));
            case "shard" -> new Design(0xea6450, p -> p.rotate(.54,()->p.gem(50,50,20,42)));
            case "spindle" -> new Design(0x88e9ca, p -> p.wing());
            case "spark" -> new Design(0xc26df3, p -> p.rotate(-.25,()->p.gem(50,50,29,42)));
            case "heart" -> new Design(0xff3249, BuildShopArt::heart);
            case "plate" -> new Design(0x9cbbd6, p -> p.rotate(.40,p::shield));
            case "veil" -> new Design(0x838bef, p -> p.cape());
            case "spring" -> new Design(0x31f7a0, p -> p.rotate(.32,p::flask));
            case "dial" -> new Design(0xffaa24, p -> p.dial(true));
            case "lens" -> new Design(0xff5e2e, p -> p.lens(false));
            case "amber" -> new Design(0xffba38, p -> p.gem(50,50,37,42));
            case "fang" -> new Design(0xff7b65, p -> p.fang());

            case "doran_blade" -> new Design(0xe9895b, p -> p.blade(0));
            case "doran_ring" -> new Design(0x687bff, p -> p.ring(false));
            case "doran_shield" -> new Design(0xe4bd70, p -> p.shield());
            case "cull" -> new Design(0x7fe3a3, p -> p.crescent(true));
            case "dark_seal" -> new Design(0xc13ddd, p -> p.ring(true));
            case "tear" -> new Design(0x25cfff, p -> p.tear());

            case "pet_red" -> new Design(0xff5219, p -> p.pet(0));
            case "pet_green" -> new Design(0x5eed3f, p -> p.pet(1));
            case "pet_blue" -> new Design(0x24b8ff, p -> p.pet(2));

            case "atlas" -> new Design(0x5ca9ff, p -> p.book());
            case "compass" -> new Design(0xff8c20, p -> { p.dial(false); p.gem(50,50,10,34); });
            case "bounty_world" -> new Design(0x43dbac, p -> p.map());
            case "celestial" -> new Design(0xe8aeff, p -> { p.star(7,46); p.inset(50,50,.64,p::shield); });
            case "bloodsong" -> new Design(0xff154c, p -> { p.wings(); p.inset(50,57,.66,p::tear); });
            case "sleigh" -> new Design(0x75d9ff, p -> p.sleigh());
            case "dreammaker" -> new Design(0xff89c5, p -> { p.wings(); p.ball(50,39,20); p.flash(50,35,16,WHITE); });
            case "zaz" -> new Design(0xbe42f8, p -> p.eye(false));

            case "boots" -> new Design(0xb37d51, p -> p.boot(0));
            case "berserker" -> new Design(0xfd9e18, p -> p.boot(1));
            case "sorcerer" -> new Design(0xb944fa, p -> p.boot(4));
            case "steelcaps" -> new Design(0xe36149, p -> p.boot(2));
            case "mercury" -> new Design(0x45c4ee, p -> { p.boot(6); p.ball(68,28,10); });
            case "lucidity" -> new Design(0xfd4d8a, p -> p.boot(3));
            case "swift" -> new Design(0xc3faff, p -> { p.boot(5); p.line(WHITE,4,5,34,31,45); });
            case "symbiotic" -> new Design(0x31df93, p -> { p.ellipse(null,p.light,4,50,52,42,39); p.inset(50,53,.75,()->p.boot(0)); });

            case "trinity" -> new Design(0xffc82c, p -> { p.facet(p.gradient(p.light,p.mid),50,9,90,77,10,77); p.constellation(3,32); });
            case "cleaver" -> new Design(0xef2c45, p -> p.axe(true));
            case "sundered" -> new Design(0xff8c06, p -> { p.star(9,45); p.inset(50,51,.77,()->p.blade(1)); });
            case "sterak" -> new Design(0xf5521e, p -> p.gauntlet());
            case "dance" -> new Design(0xf23960, p -> p.mirror(()->p.blade(2)));
            case "maw" -> new Design(0x48b7fc, p -> { p.fang(); p.inset(44,48,.85,()->p.blade(2)); });
            case "ravenous" -> new Design(0xf32823, p -> { p.axe(false); p.inset(50,49,.62,()->p.mask(true)); });
            case "titanic" -> new Design(0x36dfca, p -> { p.axe(true); p.inset(53,52,.53,()->p.mask(true)); });
            case "stride" -> new Design(0xf8993a, p -> p.blade(1));
            case "shojin" -> new Design(0x31e18b, p -> p.spear(false));
            case "hullbreaker" -> new Design(0xed8f42, p -> p.anchor());
            case "hexplate" -> new Design(0x61a9ff, p -> { p.facet(p.gradient(p.light,p.mid),50,5,88,29,88,71,50,94,12,71,12,29); p.constellation(6,30); });
            case "scimitar" -> new Design(0x72d7ff, p -> p.rotate(.62,()->p.crescent(true)));
            case "guardian_angel" -> new Design(0xffd87e, p -> { p.wings(); p.ellipse(null,WHITE,4,50,21,21,8); p.gem(50,54,12,26); });
            case "wits_end" -> new Design(0x42ebe4, p -> { p.blade(2); p.inset(64,37,.42,()->p.eye(false)); });

            case "infinity" -> new Design(0xffd322, p -> {
                p.mirror(()->p.metal(7,26,44,46,44,59,17,51));
                p.blade(0);
                p.flash(72,21,17,WHITE);
            });
            case "kraken" -> new Design(0x44bea4, p -> p.spear(true));
            case "dominik" -> new Design(0xbfa3ee, p -> p.bow());
            case "mortal" -> new Design(0x42e465, p -> p.arrow());
            case "bloodthirster" -> new Design(0xef1a29, p -> { p.wings(); p.rotate(-.77,()->p.blade(0)); });
            case "collector" -> new Design(0xd8a963, p -> p.cannon(true));
            case "essence" -> new Design(0x8987ff, p -> p.rotate(-.37,()->p.crescent(true)));
            case "phantom_dancer" -> new Design(0x1fe7e4, p -> { p.mirror(()->p.blade(0)); p.gem(50,51,12,25); });
            case "hurricane" -> new Design(0xff4134, p -> { p.inset(50,46,.83,p::arrow); p.inset(27,60,.6,()->p.rotate(-.74,p::arrow)); p.inset(68,67,.57,()->p.rotate(.72,p::arrow)); });
            case "rapidfire" -> new Design(0xff7621, p -> p.cannon(false));
            case "statikk" -> new Design(0x30c7fa, p -> { p.bolt(); p.inset(49,49,.89,()->p.blade(2)); });
            case "ruined_king" -> new Design(0x18d492, p -> { p.rotate(-.76,()->p.blade(2)); p.inset(50,41,.52,()->p.mask(false)); });
            case "guinsoo" -> new Design(0xff4d13, p -> { p.flames(); p.inset(50,49,.79,()->p.blade(0)); });
            case "nashor" -> new Design(0xc157eb, p -> { p.mirror(()->p.inset(35,56,.69,p::fang)); p.ball(50,29,17); });
            case "terminus" -> new Design(0xbb87ff, p -> { p.rotate(-.7,p::bow); p.gem(50,50,10,14); });

            case "youmuu" -> new Design(0xf05cf7, p -> { p.wing(); p.rotate(-.27,()->p.blade(2)); });
            case "eclipse" -> new Design(0x5451eb, p -> p.crescent(false));
            case "profane" -> new Design(0xbd47fb, p -> { p.wings(); p.inset(50,53,.72,()->p.mask(true)); });
            case "axiom" -> new Design(0xfd4c75, p -> { p.ellipse(null,GOLD,5,50,50,30,30); p.rotate(.45,()->p.star(3,45)); });
            case "serylda" -> new Design(0x51e3ff, p -> { p.star(6,46); p.inset(47,50,.78,()->p.spear(false)); });
            case "edge_night" -> new Design(0x9142ed, p -> { p.cape(); p.inset(67,64,.64,()->p.blade(2)); });
            case "serpent" -> new Design(0x5af88f, p -> { p.fang(); p.inset(54,38,.57,()->p.eye(false)); });
            case "umbral" -> new Design(0x5646d3, p -> { p.blade(0); p.inset(37,66,.46,()->p.eye(false)); });
            case "opportunity" -> new Design(0xf0b254, p -> { p.wings(); p.rotate(-.78,p::arrow); });
            case "hubris" -> new Design(0xe32949, p -> { p.mask(true); p.inset(50,33,.42,p::flames); });
            case "voltaic" -> new Design(0xffc61c, p -> { p.rotate(.68,()->p.star(4,44)); p.inset(50,53,.63,p::bolt); });

            case "luden" -> new Design(0x9b62ff, p -> { p.cannon(true); p.inset(33,56,.56,p::bolt); });
            case "deathcap" -> new Design(0xf62a51, p -> p.hat());
            case "zhonya" -> new Design(0xf3b227, p -> p.hourglass());
            case "shadowflame" -> new Design(0xe84aab, p -> p.flames());
            case "void_staff" -> new Design(0xb742f8, p -> p.staff(0));
            case "liandry" -> new Design(0xff7342, p -> { p.mask(false); p.line(p.light,3,33,58,32,74); });
            case "rylai" -> new Design(0x30cafa, p -> p.staff(1));
            case "morello" -> new Design(0x44e87d, p -> { p.book(); p.inset(55,53,.46,()->p.mask(true)); });
            case "lich_bane" -> new Design(0xfc6428, p -> { p.blade(2); p.flash(52,50,17,WHITE); });
            case "stormsurge" -> new Design(0x6273ff, p -> { p.wings(); p.bolt(); });
            case "horizon" -> new Design(0x30ccf3, p -> p.lens(true));
            case "banshee" -> new Design(0x976dee, p -> { p.cape(); p.inset(48,37,.42,()->p.mask(false)); });
            case "roa" -> new Design(0x965df0, p -> p.staff(2));
            case "seraph" -> new Design(0x5ec9fc, p -> { p.wings(); p.inset(50,55,.66,p::tear); });
            case "rocketbelt" -> new Design(0xed5c36, p -> p.belt());
            case "cosmic" -> new Design(0x358afa, p -> { p.ball(50,50,25); p.rotate(.48,()->p.ellipse(null,GOLD,4,50,50,14,45)); p.rotate(-.75,()->p.ellipse(null,WHITE,3,50,50,13,45)); });
            case "riftmaker" -> new Design(0xc03afa, p -> { p.star(5,46); p.inset(50,50,.61,()->p.eye(false)); });
            case "blackfire" -> new Design(0xc46df3, p -> { p.staff(0); p.inset(64,34,.73,p::flames); });

            case "heartsteel" -> new Design(0xed3e2f, p -> { p.armor(2); p.inset(50,50,.6,p::heart); });
            case "sunfire" -> new Design(0xff7220, p -> { p.shield(); p.inset(50,48,.57,p::flames); });
            case "radiance" -> new Design(0xffbc46, p -> { p.star(8,45); p.ellipse(null,GOLD,4,50,50,31,31); });
            case "thornmail" -> new Design(0xe92b4c, p -> p.armor(1));
            case "randuin" -> new Design(0x729db8, p -> { p.mirror(()->p.metal(7,12,24,20,38,10,40,75,13,67)); p.shield(); p.inset(50,49,.48,()->p.dial(false)); });
            case "frozen_heart" -> new Design(0x25caff, p -> { p.heart(); p.inset(50,45,.58,()->p.star(6,46)); });
            case "force_nature" -> new Design(0x31d775, p -> { p.shield(); p.inset(50,47,.65,p::tree); });
            case "visage" -> new Design(0x54d1a8, p -> { p.armor(0); p.inset(50,51,.61,()->p.mask(false)); });
            case "kaenic" -> new Design(0xb858f1, p -> { p.armor(2); p.inset(50,45,.61,()->p.star(4,43)); });
            case "despair" -> new Design(0x7487ff, p -> { p.armor(0); p.mirror(()->p.line(GOLD,5,14,26,46,66)); });
            case "jaksho" -> new Design(0xc63acc, p -> { p.mask(true); p.inset(49,46,.66,()->p.eye(false)); });
            case "warmog" -> new Design(0x8edf30, p -> { p.armor(0); p.inset(50,47,.75,p::tree); });
            case "deadman" -> new Design(0xc14f33, p -> { p.armor(2); p.inset(50,48,.58,p::anchor); });
            case "abyssal" -> new Design(0x20d6dc, p -> p.mask(true));
            case "fimbulwinter" -> new Design(0x50afff, p -> { p.armor(1); p.inset(50,46,.58,p::tear); });

            case "redemption" -> new Design(0x81efac, p -> { p.chalice(); p.line(WHITE,7,50,28,50,58); p.line(WHITE,7,34,42,66,42); });
            case "locket" -> new Design(0xed9934, p -> { p.pendant(); p.inset(50,56,.61,()->p.star(8,46)); });
            case "moonstone" -> new Design(0xa1affe, p -> { p.rotate(1.05,()->p.crescent(false)); p.gem(55,47,10,17); });
            case "ardent" -> new Design(0xff712f, p -> p.lantern());
            case "flowing" -> new Design(0x21cec2, p -> p.staff(3));
            case "mikael" -> new Design(0x50ef85, p -> { p.chalice(); p.ball(50,25,14); });
            case "shurelya" -> new Design(0xfbd331, p -> p.horn());
            case "vow" -> new Design(0xffb655, p -> { p.armor(0); p.inset(50,46,.63,p::shield); });
            case "zeke" -> new Design(0x3fc7fa, p -> { p.lantern(); p.inset(50,51,.52,p::flames); });
            case "dawncore" -> new Design(0xf98649, p -> { p.constellation(7,32); p.flash(50,50,16,WHITE); });
            case "mandate" -> new Design(0x8357ff, p -> p.banner());

            case "potion" -> new Design(0xff234e, p -> p.rotate(.19, () -> p.potion(false)));
            case "refillable" -> new Design(0x26dfad, p -> p.potion(true));
            case "biscuit" -> new Design(0xef9339, BuildShopArt::biscuit);
            case "blink" -> new Design(0xffb71c, p -> p.blink(false));
            case "teleport" -> new Design(0xce5bff, BuildShopArt::teleport);
            case "ignite" -> new Design(0xff3300, BuildShopArt::ignite);
            case "barrier" -> new Design(0xffd32c, BuildShopArt::barrier);
            case "heal" -> new Design(0x43f089, BuildShopArt::heal);
            case "exhaust" -> new Design(0xf47916, BuildShopArt::exhaust);
            case "cleanse" -> new Design(0x6edbff, BuildShopArt::cleanse);
            case "ghost" -> new Design(0x25b4ff, BuildShopArt::ghost);
            case "smite" -> new Design(0xf96b11, BuildShopArt::smite);
            case "hexflash" -> new Design(0x3ed6fb, p -> p.blink(true));
            default -> throw new IllegalArgumentException("Missing shop artwork for " + id);
        };
    }

    static BufferedImage tile(String id) {
        var image = new BufferedImage(384,384,BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(3.84,3.84);
        var design = design(id);
        var art = new BuildShopArt(g,new Color(design.rgb()));
        g.setPaint(art.gradient(art.dark,BLACK));
        g.fillRect(0,0,100,100);
        art.glow(51,53,54,art.color);
        var rand = new Random(design.rgb());
        for(int j=0;j<22;j++){
            double x=rand.nextInt(120)-10,y=rand.nextInt(120)-10;
            art.line(art.mid,rand.nextInt(3)+1,x,y,x+18,y-17);
        }
        AffineTransform base = g.getTransform();
        art.inset(50,50,.92,()->design.paint().accept(art));
        g.setTransform(base);
        for(int j=0;j<7;j++) {
            int x=rand.nextBoolean()?rand.nextInt(24):76+rand.nextInt(24);
            art.flash(x,rand.nextInt(96)+2,rand.nextInt(7)+2,art.light);
        }
        g.dispose();
        return image;
    }

    static final int WIDTH = 1024;
    static int rows(int count, int size) {
        return Math.ceilDiv(count, WIDTH / size) * size;
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--cleaver-status")) {
            var root = new File(args.length > 1 ? args[1] : "src/main/resources/assets/mobarena/textures");
            var sprite = new BufferedImage(128, 128, BufferedImage.TYPE_INT_RGB);
            var graphics = sprite.createGraphics();
            graphics.drawImage(tile("cleaver").getScaledInstance(128,128,Image.SCALE_AREA_AVERAGING),0,0,null);
            graphics.dispose();
            // GUI sprites and generated item models live on separate Minecraft atlases.
            for (String path : List.of("gui/sprites/status", "item/status_icon")) {
                var directory = new File(root, path);
                java.nio.file.Files.createDirectories(directory.toPath());
                ImageIO.write(sprite, "png", new File(directory, "gear_cleaver.png"));
            }
            return;
        }
        var all = new java.util.ArrayList<>(MatchItems.ALL);
        all.addAll(MatchItems.SPELLS);
        int height = 0;
        for (int s=128; s>=16; s/=2) height += rows(all.size(),s);
        var atlas = new BufferedImage(WIDTH,height,BufferedImage.TYPE_INT_RGB);
        var g = atlas.createGraphics();
        for (int i=0; i<all.size(); i++) {
            var tile = tile(all.get(i).id());
            int base = 0;
            for (int s=128; s>=16; s/=2) {
                int columns = WIDTH/s;
                g.drawImage(tile.getScaledInstance(s,s,Image.SCALE_AREA_AVERAGING),i%columns*s,base+i/columns*s,null);
                base += rows(all.size(),s);
            }
        }
        g.dispose();
        var target = new File(args.length == 1 ? args[0] :
                "src/main/resources/assets/mobarena/textures/gui/match/equipment.png");
        // Preserve the exact identity of each tile so a catalogue reorder fails tests.
        var writer = ImageIO.getImageWritersByFormatName("png").next();
        try (var out = ImageIO.createImageOutputStream(target)) {
            writer.setOutput(out);
            var metadata = writer.getDefaultImageMetadata(new javax.imageio.ImageTypeSpecifier(atlas), null);
            var root = new javax.imageio.metadata.IIOMetadataNode("javax_imageio_png_1.0");
            var entry = new javax.imageio.metadata.IIOMetadataNode("tEXtEntry");
            entry.setAttribute("keyword", "MobArenaItems");
            entry.setAttribute("value", String.join(",", all.stream().map(MatchItems.Item::id).toList()));
            root.appendChild(new javax.imageio.metadata.IIOMetadataNode("tEXt")).appendChild(entry);
            metadata.mergeTree("javax_imageio_png_1.0", root);
            writer.write(new javax.imageio.IIOImage(atlas,null,metadata));
        } finally {
            writer.dispose();
        }
        System.out.println(all.size() + " icons, " + WIDTH + " x " + height + " -> " + target);
    }
}
