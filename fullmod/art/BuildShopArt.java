import dev.mobarena.fullmod.match.MatchItems;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Draws the original 64-slot illustrated equipment atlas in catalogue order.
 * Run from fullmod after compileJava with JDK 21:
 * java -cp build/classes/java/main art/BuildShopArt.java
 */
public class BuildShopArt {
    static final int[] COLORS = {
        0xff3063,0xea6450,0x88e9ca,0xc26df3,0xff3249,0x9cbbd6,0x838bef,0x31f7a0,
        0xffaa24,0xff5e2e,0xffba38,0xff7b65,0xf33246,0x9962ff,0xff9b22,0xcd3197,
        0xff7922,0x35d9c0,0xff2148,0x849afa,0x45cde9,0xff8540,0x23daae,0xa454f0,
        0x3ddaff,0xf753ce,0x326dff,0xff5242,0xae47fc,0x228dff,0xbd69f9,0x4ce3ea,
        0xe84387,0x5f9cff,0x41e9dd,0xfbbc46,0x6dc673,0x3898e5,0x84dc57,0x56efff,
        0xfb6625,0xc46dff,0xfc4355,0xffcab7,0x26e79a,0xd98d4b,0xff78a4,0x44ebc0,
        0x4ce8ff,0xf9ad33,0x65a8fe,0x6cdd59,0x4797ff,0x6ff3c3,0xc0855c,0x72f4b9,
        0xe5a451,0x46c5ff,0xad76ff,0xffab27,0x26e1e4,0x55dcff,0x54ef87,0xff6d29
    };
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
    void emblem(String id, int index) {
        switch (id) {
            case "control_ward","night","falcon" -> {
                if(index==0) {
                    line(GOLD,6,50,87,50,58);
                    line(GOLD,3,15,15,50,39,85,15);
                } else mirror(()->metal(5,15,44,35,33,77,10,59,26,57,5,39,23,40));
                facet(gradient(WHITE,BRONZE),6,49,29,31,50,24,72,30,94,49,74,66,51,74,27,68);
                ball(50,49,22);
                fill(BLACK,50,32,56,50,50,66,44,50);
                flash(56,40,8,WHITE);
            }
            case "shard","spark","amber" -> {
                g.rotate(index==1?.54:index==3?-.25:0,50,50);
                gem(50,50,index==1?20:index==3?29:37,42);
            }
            case "spindle" -> wing();
            case "heart","heal" -> {
                facet(gradient(light,mid),50,87,10,43,14,22,30,14,50,29,70,14,86,22,90,43);
                fill(color,50,83,49,34,74,19,85,41);
                line(WHITE,3,15,39,20,25,32,20);
                if(index==62){line(WHITE,9,30,46,70,46);line(WHITE,9,50,29,50,66);}
                else fill(light,18,38,37,28,42,69);
            }
            case "plate" -> {g.rotate(.40,50,50);shield();}
            case "veil","mist","mantle" -> {cape(); if(index!=6)flash(46,59,16,WHITE);}
            case "spring" -> {
                g.rotate(.32,50,50);
                facet(gradient(light,dark),37,19,63,19,63,36,84,53,78,82,50,92,22,82,16,53,37,36);
                metal(31,12,69,12,65,26,35,26);
                fill(color,20,61,45,51,79,59,72,79,50,87,27,78);
                flash(42,66,16,WHITE);
            }
            case "dial" -> dial(true);
            case "lens","prism" -> {
                if(index==9){line(BLACK,13,14,86,41,59);line(GOLD,8,13,86,41,58);g.translate(8,-8);}
                else star(3,45);
                ellipse(gradient(GOLD,BRONZE),BLACK,3,50,50,33,33);
                ball(50,50,26);
                if(index==25)gem(50,50,15,20);else line(light,3,57,26,44,54,64,45,51,74);
            }
            case "fang" -> {
                facet(gradient(WHITE,color),19,84,41,51,43,20,85,23,70,51,52,73);
                metal(38,12,90,16,83,37,37,32);gem(62,25,9,11);
            }
            case "rally" -> {
                line(BLACK,11,22,91,33,12);line(GOLD,5,22,91,33,12);
                facet(gradient(color,mid),33,14,64,25,94,21,76,43,88,69,57,69,25,56);
                line(GOLD,2,29,53,59,66,83,66);flash(54,42,18,WHITE);
            }
            case "sunwing","crosswind","rime","bloom","bramble" -> {
                if(index==17)g.rotate(.40,50,50);
                star(index==46?5:index==17?4:index==24?6:index==51?7:8,44);
                if(index==14||index==51)ellipse(null,GOLD,3,50,50,29,29);
            }
            case "harvest","bloodmoon","eclipse" -> {
                if(index!=28){line(BLACK,11,22,86,56,20);line(GOLD,5,22,86,56,20);}
                facet(gradient(light,color),10,32,38,11,72,9,89,29,90,55,76,78,51,91,71,62,70,40,52,23);
                fill(mid,52,23,78,23,85,40,83,58,67,79,74,55,70,36);
                line(WHITE,2,17,29,39,15,70,12);
                if(index==28)ball(38,54,25);else gem(52,23,9,15);
            }
            case "quiver" -> bow();
            case "duelist" -> mirror(()->blade(0));
            case "siege" -> blade(1);
            case "tempest","hound","thorn" -> blade(index==22?0:2);
            case "river","orbit","meteor" -> {
                if(index==34){dial(false);gem(50,50,11,38);break;}
                ball(50,50,29);
                g.rotate(-.5,50,50);
                ellipse(null,GOLD,3,50,50,46,15);
                if(index==26)ellipse(null,light,2,50,50,15,44);
                else gem(50,50,14,22);
            }
            case "ink" -> book();
            case "comet","smite" -> {
                line(BLACK,11,14,88,66,35);line(GOLD,6,14,88,66,35);
                metal(34,20,58,52,91,46,78,62,53,68,34,49);
                gem(64,35,18,26);
                flash(65,32,13,WHITE);
                if(index==63)fill(WHITE,85,8,38,40,54,43,21,80,71,39,54,36);
            }
            case "moonpool" -> {
                metal(15,15,85,15,75,47,55,62,56,76,75,86,25,86,44,76,45,62,25,47);
                ellipse(color,WHITE,2,50,17,31,9);gem(50,44,10,16);
            }
            case "bastion","frostguard","quartz","palisade" -> {
                if(index==45)mirror(()->metal(7,12,24,20,38,10,40,75,13,67));
                shield();
                if(index==39){g.translate(18,17);g.scale(.64,.64);star(6,45);}
                if(index==43)mirror(()->line(WHITE,3,20,46,27,62,41,74));
            }
            case "oak","scale","anvil","thornmail" -> armor(index==42?1:index==40?2:0);
            case "root" -> {
                for(int i=0;i<5;i++) ellipse(gradient(color,mid),BLACK,3,50+Math.cos(i*1.25)*22,42+Math.sin(i*1.25)*20,22,20);
                metal(13,84,40,66,39,47,20,28,45,39,57,17,55,46,80,32,61,55,61,68,86,84,53,77,44,92,39,77);
            }
            case "haven" -> {
                line(GOLD,4,10,9,50,53,90,9);
                ellipse(gradient(GOLD,BRONZE),BLACK,3,50,56,30,36);
                gem(50,56,20,31);
            }
            case "waystone","lantern" -> lantern();
            case "shell" -> {
                for(int i=-3;i<=3;i++) {
                    g.rotate(i*.31,50,81);
                    facet(gradient(light,mid),50,83,37,28,43,17,57,17,63,28);
                    g.rotate(-i*.31,50,81);
                }
                ball(50,66,17);
            }
            case "drums" -> {
                g.rotate(.36,50,50);
                facet(gradient(color,mid),11,35,89,35,83,75,50,90,17,75);
                line(GOLD,3,15,47,32,76,50,51,68,76,85,47);
                ellipse(gradient(WHITE,STEEL),BLACK,4,50,34,40,18);
                line(BRONZE,5,25,36,75,5);line(GOLD,3,27,34,78,4);
            }
            case "beacon","altar" -> {
                metal(31,88,42,47,58,47,69,88);
                metal(12,34,43,47,50,39,57,47,88,34,75,60,50,69,25,60);
                gem(50,32,18,24);flash(50,26,14,WHITE);
            }
            case "blink" -> {
                g.rotate(.65,50,50);
                ellipse(null,WHITE,4,50,50,26,44);
                ellipse(null,color,5,50,50,31,40);
                fill(WHITE,50,5,25,56,45,56,43,95,75,38,55,38);
            }
            default -> {
                if (index < 54 || index > 60) throw new IllegalArgumentException(id);
                boot(index-54);
            }
        }
    }

    static BufferedImage tile(String id,int i) {
        var image=new BufferedImage(384,384,BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(3.84,3.84);
        var art=new BuildShopArt(g,new Color(COLORS[i]));
        g.setPaint(art.gradient(art.dark,BLACK));
        g.fillRect(0,0,100,100);
        art.glow(51,53,54,art.color);
        var rand=new Random(43L*i);
        for(int j=0;j<22;j++){
            double x=rand.nextInt(120)-10,y=rand.nextInt(120)-10;
            art.line(art.mid,rand.nextInt(3)+1,x,y,x+18,y-17);
        }
        AffineTransform base=g.getTransform();
        art.emblem(id,i);
        g.setTransform(base);
        for(int j=0;j<7;j++) {
            int x=rand.nextBoolean()?rand.nextInt(24):76+rand.nextInt(24);
            art.flash(x,rand.nextInt(96)+2,rand.nextInt(7)+2,art.light);
        }
        g.dispose();
        return image;
    }
    public static void main(String[] args) throws Exception {
        var all = new java.util.ArrayList<>(MatchItems.ALL);
        all.addAll(List.of(MatchItems.BLINK, MatchItems.HEAL, MatchItems.SMITE));
        if (all.size()!=64) throw new IllegalStateException("Adjust atlas capacity before changing the equipment set");
        var atlas = new BufferedImage(1024,1360,BufferedImage.TYPE_INT_RGB);
        var g = atlas.createGraphics();
        for(int i=0;i<all.size();i++){
            var tile=tile(all.get(i).id(),i);
            int base=0;
            for(int s=128;s>=16;s/=2){
                int columns=1024/s;
                g.drawImage(tile.getScaledInstance(s,s,Image.SCALE_AREA_AVERAGING),i%columns*s,base+i/columns*s,null);
                base += all.size()/columns*s;
            }
        }
        g.dispose();
        ImageIO.write(atlas,"png",new File("src/main/resources/assets/mobarena/textures/gui/match/equipment.png"));
    }
}
