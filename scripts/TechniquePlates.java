import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import static java.lang.Math.*;

/**
 * Original technique plates. Build in the project root with JDK 17:
 * java -Djava.awt.headless=true scripts/TechniquePlates.java
 * Logical canvas 240 square. Each plate has two fixed poses drawn from the
 * documented exercise, not interpolated frames. Points are joint centres.
 */
public class TechniquePlates {
    static final String[] keys = ("machine_press db_press bar_press wall_press shoulder_press db_overhead row db_row pulldown lever_pull "+
        "leg_press squat goblet hip_hinge rdl db_curl cable_curl pushdown triceps dead_bug bird_dog hold squeeze bike walk circles slides ankle ankle_circles warm cool").split(" ");
    static final int ink=0x14162b, teal=0x4ce9ce, peach=0xff976c, chrome=0xc4d8ec, steel=0x7087a6, dark=0x344263,
        gold=0xffc276, skin=0xe68c62, shadow=0x9b4838, light=0xffc68c, hair=0x281e2d;
    Graphics2D g;
    boolean b;
    Deque<AffineTransform> stack = new ArrayDeque<>();
    Color c(int hex) {return new Color(hex);}
    Paint grad(double x,double y,double X,double Y,int... colors) {
        float[] stops=new float[colors.length]; Color[] tones=new Color[colors.length];
        for(int i=0;i<colors.length;i++){stops[i]=i/(float)(colors.length-1);tones[i]=c(colors[i]);}
        return new LinearGradientPaint((float)x,(float)y,(float)X,(float)Y,stops,tones);
    }
    void at(double x,double y,double degrees) {stack.push(g.getTransform());g.translate(x,y);g.rotate(toRadians(degrees));}
    void back(){g.setTransform(stack.pop());}
    void mirror(){g.scale(-1,1);}
    void path(Shape p,Paint fill,int border,double width) {
        if(fill!=null){g.setPaint(fill);g.fill(p);}
        if(width>0){g.setPaint(c(border)); g.setStroke(new BasicStroke((float)width,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.draw(p);}
    }
    Path2D curve(String desc) {
        Path2D p=new Path2D.Double();String[] a=desc.split(" ");int i=0;
        while(i<a.length){
            String cmd=a[i++];int n=switch(cmd){case "M","L"->2;case "C"->6;case "Q"->4;case "Z"->0;default->throw new IllegalArgumentException(cmd);};
            double[] v=new double[6]; for(int j=0;j<n;j++)v[j]=Double.parseDouble(a[i++]);
            switch(cmd){
                case "M" -> p.moveTo(v[0],v[1]);case "L"->p.lineTo(v[0],v[1]);
                case "C"->p.curveTo(v[0],v[1],v[2],v[3],v[4],v[5]);
                case "Q"->p.quadTo(v[0],v[1],v[2],v[3]); case "Z"->p.closePath();
            }
        }
        return p;
    }
    void paint(String d,Paint p){path(curve(d),p,ink,1.15);}
    void fill(String d,int color){path(curve(d),c(color),0,0);}
    void line(String d,int color,double w){path(curve(d),null,color,w);}
    void stroke(double x,double y,double X,double Y,int color,double w){path(new Line2D.Double(x,y,X,Y),null,color,w);}
    void oval(double x,double y,double w,double h,int col){path(new Ellipse2D.Double(x-w,y-h,w*2,h*2),c(col),0,0);}
    void box(double x,double y,double w,double h,double r,Paint fill){path(new RoundRectangle2D.Double(x,y,w,h,r,r),fill,ink,1.25);}
    void beam(double x,double y,double X,double Y,double w){
        stroke(x,y,X,Y,ink,w+1.6);stroke(x,y,X,Y,steel,w);stroke(x-1,y-1,X-1,Y-1,chrome,w*.36);
    }
    void bolt(double x,double y){oval(x,y,5,5,ink);oval(x,y,3.8,3.8,steel);oval(x,y,1.9,1.9,chrome);}
    void pad(double x,double y,double X,double Y,double w){
        stroke(x,y,X,Y,ink,w+2); stroke(x,y,X,Y,dark,w);stroke(x-1,y-1,X-1,Y-1,0x59709c,w*.54);
    }
    void base(double x,double X,double y){beam(x,y,X,y,7);for(double t:new double[]{x,X})pad(t-4,y+3,t+4,y+3,4);}
    void ground(double y){
        oval(120,y+1,106,4,0x0d1528);
        stroke(15,y,225,y,0x596687,1.4);
    }
    void arrow(double x,double y,double X,double Y,double bend){
        double u=(x+X)/2 - (Y-y)*bend, v=(y+Y)/2 + (X-x)*bend;
        QuadCurve2D q=new QuadCurve2D.Double(x,y,u,v,X,Y);
        path(q,null,ink,6);path(q,null,gold,3.4);
        at(X,Y,toDegrees(atan2(Y-v,X-u)));paint("M 4 0 L -9 -7 L -7 0 L -9 7 Z",c(gold));back();
    }
    void turn(double x,double y,int sign){
        at(x,y,0);if(sign<0)mirror();
        String a="M 0 15 C -20 16 -21 -16 0 -16 C 9 -16 16 -12 16 -4";
        line(a,ink,6);line(a,gold,3.5);paint("M 16 4 L 9 -8 L 23 -8 Z",c(gold));back();
    }
    void seat(double x,double y,boolean support){
        base(x-25,x+32,221);beam(x,y,x,219,8);pad(x-13,y,x+19,y,12);
        if(support){beam(x-6,y-2,x-21,y-67,6);pad(x-14,y-13,x-19,y-80,12);}
    }
    void tower(double x){
        base(x-14,x+15,221);beam(x-10,219,x-10,34,6);beam(x+10,219,x+10,34,6);beam(x-10,34,x+10,34,6);
        for(int i=0;i<8;i++){double y=206-8*i;box(x-13,y,26,7,3,grad(x-13,y,x+13,y,dark,steel,dark));}
        oval(x,186,3,3,peach);
    }
    void grip(double x,double y,double angle){
        at(x,y,angle);pad(-9,0,9,0,5);back();
    }
    void db(double x,double y,double r,double angle){
        at(x,y,angle);g.scale(r,r);
        beam(-13,0,13,0,4);
        for(int i:new int[]{-1,1}){at(11*i,0,0);
            box(-4,-10,8,20,3,grad(-4,0,4,0,steel,chrome,dark));stroke(0,-8,0,8,teal,1.4);back();}
        back();
    }
    void disc(double x,double y,double r){
        path(new Ellipse2D.Double(x-r,y-r,2*r,2*r),grad(x-r,y-r,x+r,y+r,chrome,steel,dark,ink),ink,1.4);
        oval(x,y,r*.76,r*.76,ink);oval(x,y,r*.61,r*.61,dark);oval(x,y,r*.3,r*.3,teal);oval(x,y,r*.18,r*.18,ink);
    }
    // A three-quarter side profile. Local origin is the base of the neck.
    void head(boolean front){
        paint("M -6 3 L -4 -16 L 6 -14 L 6 3 Q 0 8 -6 3 Z",grad(-5,0,6,0,shadow,skin,light));
        if(front){
            for(int i:new int[]{-1,1})oval(9*i,-18,2,4,skin);
            paint("M -9 -24 C -9 -37 9 -37 9 -24 L 8 -14 Q 0 -1 -8 -14 Z",grad(-9,-25,9,-21,shadow,skin,light,skin));
            fill("M -10 -18 Q -14 -31 -7 -32 L -8 -35 Q 0 -32 7 -36 L 6 -33 Q 14 -33 9 -18 L 6 -27 Q 0 -24 -6 -27 Z",hair);
            for(int i:new int[]{-1,1}){stroke(i*2,-20,i*6,-21,hair,1.2);oval(i*4,-18.5,1.2,.7,hair);}
            line("M 0 -18 L -1 -15 L 1 -15 M -2 -12 L 2 -12",shadow,1);return;
        }
        paint("M -7 -17 Q -11 -34 4 -31 Q 12 -30 11 -22 L 14 -17 L 11 -16 L 10 -11 Q 9 -8 3 -10 L -4 -15 Z",grad(-4,-18,11,-22,shadow,skin,light));
        paint("M -7 -13 C -14 -19 -13 -30 -7 -32 L -9 -34 Q -4 -33 1 -36 L 0 -34 Q 14 -38 13 -31 Q 13 -26 3 -27 L 1 -20 L -2 -21 L -3 -15 Z",grad(-8,-28,3,-15,0x493249,hair,ink));
        line("M -7 -29 Q -3 -32 3 -32 M -10 -23 L -6 -25",0x745064,1);
        oval(-2,-18,2.4,3.3,skin);oval(-2,-18,1,1.8,shadow);
        fill("M 1 -17 L 5 -13 L 10 -13 L 10 -10 Q 9 -7 4 -9 L 0 -13 Z",0x623936);
        line("M 5 -22 L 10 -22 M 8 -20 L 9 -20",hair,1.25);
        line("M 8 -14 L 11 -14",shadow,.9);
    }
    double axis(double x,double y,double X,double Y) {return toDegrees(atan2(Y-y,X-x))+90;}
    void torso(double x,double y,double sx,double sy,boolean front){
        at(x,y,axis(x,y,sx,sy));g.scale(front?1.50:1,hypot(sx-x,sy-y)/54);
        paint("M -12 6 Q -10 -13 -14 -29 C -22 -56 -10 -61 -4 -59 Q 9 -61 14 -45 Q 17 -38 12 -30 L 12 -4 L 14 4 Z",
            grad(-15,-32,15,-42,0x075667,0x0f9292,teal,0x90f3d9));
        fill("M -10 -8 L -13 -36 Q -8 -19 6 -17 L -7 -17 L 8 -8 L -3 -10 L 4 -4 Z",0x087477);
        line("M -10 -10 L -12 -32 M 9 -33 L 12 -37",0x8cffe8,1.3);
        fill("M -15 -45 C -18 -54 -10 -61 -4 -58 L 6 -58 Q 4 -45 -15 -45 Z",0x123852);
        if(front)fill("M -6 -56 Q 0 -40 6 -56 Z",skin);
        line("M 3 -40 L 6 -35 L 10 -41",0xfff1bc,1.5);
        paint("M -13 -3 L 12 -3 Q 18 7 11 13 L -8 13 Q -18 13 -13 -3 Z",grad(-12,0,14,0,ink,dark,steel));
        line("M -12 0 L 12 0",0x93d8e6,1);back();
        at(sx,sy,axis(x,y,sx,sy));head(front);back();
    }
    // Tapered limbs. Local +y follows the bone.
    void bone(double x,double y,double X,double Y,String kind,boolean far){
        at(x,y,axis(x,y,X,Y)-180);
        boolean thigh=kind.equals("thigh"),shin=kind.equals("shin"),upper=kind.equals("upper");
        double r=thigh?12:shin?8:upper?8.2:6.1;
        double len=hypot(X-x,Y-y);g.scale(r/10,len/40);
        Paint p=far?grad(-10,6,8,6,0x6d3741,0xb95f46,0xd58455):grad(-10,8,10,8,shadow,skin,light,0xf5a26c);
        String profile=thigh?"M -10 3 Q -10 -9 2 -8 C 14 -7 10 18 6 34 Q 8 46 0 46 Q -7 46 -6 36 Q -12 16 -10 3 Z":
            shin?"M -8 4 Q -7 -6 1 -6 Q 11 -7 8 7 L 5 41 L -5 41 Q -4 33 -9 22 Q -12 16 -8 4 Z":
            upper?"M -9 6 Q -12 -6 -2 -9 Q 10 -11 10 5 L 8 16 Q 10 25 6 33 Q 7 46 0 46 Q -7 46 -6 36 L -10 22 Z":
            "M -9 2 Q -9 -7 0 -7 Q 10 -7 10 5 C 13 16 7 25 6 40 L -6 40 C -7 27 -12 14 -9 2 Z";
        paint(profile,p);
        if(!far){line("M -6 6 Q -9 18 -4 29",0xc46b4f,1.2);line("M 6 4 Q 8 11 5 19",0xffdb9c,1.1);}
        if(thigh){
            paint("M -11 0 Q -11 -11 1 -10 Q 12 -9 11 5 L 10 24 L -10 26 Z",grad(-9,8,11,8,ink,dark,far?dark:0x51618a));
            line("M -8 21 L 9 19",far?steel:teal,1.8);
            line("M -6 3 L -6 15",0x7488ae,1.2);
        }
        if(shin){
            fill("M -6 30 L 6 30 L 6 42 L -6 42 Z",far?steel:chrome);
            line("M -6 34 L 6 34",dark,2);
        }
        back();
    }
    void shoe(double x,double y,double angle,boolean far){
        at(x,y,angle);
        paint("M -6 -2 L 0 0 L 6 -3 Q 10 3 19 4 Q 24 6 21 10 L -6 10 Q -9 7 -6 -2 Z",grad(-5,-2,18,8,dark,0x344a6e,far?steel:0x0d8885));
        line("M -6 9 Q 14 11 21 8",far?steel:0xe8f7f0,2.7);line("M 0 3 L 5 6 L 11 3",far?steel:teal,1.8);back();
    }
    void leg(double x,double y,double kx,double ky,double fx,double fy,double angle,boolean far){
        bone(kx,ky,fx,fy,"shin",far);bone(x,y,kx,ky,"thigh",far);shoe(fx,fy,angle,far);
    }
    void arm(double x,double y,double ex,double ey,double hx,double hy,boolean far){
        reach(x,y,ex,ey,hx,hy,far,true);
    }
    void reach(double x,double y,double ex,double ey,double hx,double hy,boolean far,boolean fist){
        bone(x,y,ex,ey,"upper",far);bone(ex,ey,hx,hy,"fore",far);
        if(!fist)return;
        at(hx,hy,axis(ex,ey,hx,hy)-180);
        stroke(-3.6,-4,3.6,-4,ink,3);stroke(-3,-5,2,-5,teal,.8);
        paint("M -4 -1 L 4 -1 Q 8 4 4 9 L -2 9 Q -6 7 -4 -1 Z",c(far?0xad5643:skin));
        line("M -2 1 L 3 4 M -1 6 L 3 7",shadow,1);back();
    }
    void palm(double x,double y,double angle){
        at(x,y,angle);paint("M -5 2 L -4 -4 L -1 -13 Q 0 -16 3 -13 L 4 4 Q 2 7 -5 2 Z",grad(-4,0,4,0,skin,light));back();
    }

    void lower(boolean squat,boolean weight){
        int x=b?(squat?85:98):118,y=b?(squat?157:128):119;
        int sx=b?(squat?117:145):119, sy=b?(squat?112:100):64;
        int k=b?(squat?135:129):121;
        leg(x+3,y-3,k+12,b&&squat?159:160,132,205,0,true);
        torso(x,y,sx,sy,false);
        leg(x,y,k-5,b&&squat?163:165,115,214,0,false);
        if(squat&&weight){
            int dx=b?30:24,dy=b?10:4;
            arm(sx+4,sy,sx+21,sy+31,sx+dx+3,sy+dy,true);
            db(sx+dx,sy+dy+9,1,90);
            arm(sx-4,sy,sx+7,sy+32,sx+dx-7,sy+dy,false);
        }else if(squat){
            arm(sx,sy,sx+31,sy-7,sx+60,sy-8,true);
            arm(sx-4,sy+2,sx+28,sy+4,sx+58,sy+4,false);
        }else{
            int h=b?161:126;
            arm(sx+4,sy,b?149:134,sy+29,147,h-3,true);
            if(weight)disc(149,h,9);
            arm(sx-3,sy,b?136:120,sy+30,132,h,false);
            if(weight)disc(132,h+4,10);
        }
        if(b){
            if(squat)arrow(80,87,53,153,.22);else arrow(103,112,54,112,-.1);
        }
    }
    void bench(boolean bar){
        if(bar){base(17,55,221);beam(26,220,26,74,7);beam(26,90,42,90,4);beam(42,90,42,84,4);}
        beam(53,172,46,220,8);beam(137,172,144,220,8);pad(19,171,150,171,12);
        base(33,62,220);base(126,161,220);
        leg(122,148,171,154,183,209,0,true);
        int h=b?130:88,x=b?87:69;
        arm(69,145,x+5,b?158:116,x+6,h-4,true);
        if(!bar)disc(x+6,h-8,9);
        torso(122,151,66,151,false);
        leg(122,151,167,161,168,214,0,false);
        arm(66,152,x,b?166:119,x,h,false);
        if(bar)disc(x,h-2,16);else disc(x,h-3,11);
        if(b)arrow(108,86,111,125,-.16);
    }
    void wall(boolean slide){
        pad(187,222,187,17,8);beam(196,221,196,16,5);
        for(int i=30;i<225;i+=16)stroke(197,i,208,i-10,steel,2);
        if(slide){
            // Back view. Both forearms and palms against the wall.
            at(222,0,0);g.scale(.83,1);
            for(int i=0;i<5;i++)stroke(-217,33+i*39,-14,33+i*39,0x354460,1.7);
            back();
            for(int i:new int[]{1,-1}){
                at(119,0,0);if(i==-1)mirror();leg(11,122,16,166,18,214,0,false);back();
            }
            torso(119,123,119,70,true);
            at(119,70,0);
            fill("M -12 -26 Q -12 -37 2 -34 Q 14 -35 11 -22 L 6 -13 L -6 -13 Z",hair);
            fill("M -7 -14 L 6 -14 L 7 0 L -7 0 Z",skin);
            paint("M -20 1 L -8 -5 Q 0 0 8 -5 L 20 1 L 14 48 L -14 48 Z",grad(-18,1,18,1,0x05677c,teal,0x159c98));
            line("M -6 15 L 0 23 L 6 15",0xfff1bc,2);
            for(int side:new int[]{1,-1}){
                if(side<0)mirror();
                int u=b?43:29,v=b?-17:18,X=b?52:29,Y=b?-46:-13;
                arm(19,4,u,v,X,Y,false);palm(X,Y,0);
                if(b)arrow(69,8,79,-39,-.08);
            }back();return;
        }
        int x=b?125:108,y=b?131:122,sx=b?147:119,sy=b?80:68;
        leg(x,y,b?113:104,b?166:163,91,209,2,true);
        reach(sx,sy,b?143:151,b?110:74,179,88,true,false);palm(178,88,0);
        torso(x,y,sx,sy,false);
        leg(x,y,b?109:100,b?171:168,86,214,0,false);
        reach(sx-4,sy+2,b?145:146,b?116:84,179,99,false,false);
        palm(178,99,0);
        if(b)arrow(102,39,144,53,-.2);
    }
    void seated(String key){
        boolean row=key.equals("row"),chest=key.equals("machine_press"),legpress=key.equals("leg_press"),tri=key.equals("triceps");
        int x=row?76:legpress?79:101,y=row?170:legpress?141:162;
        int sx=x-(legpress?21:row?0:4),sy=y-54;
        seat(x,y+14,chest);
        if(row||tri||chest)tower(row?207:tri?193:44);
        if(legpress){
            pad(69,141,37,65,13);beam(78,185,203,185,10);
            int plate=b?186:159;
            beam(plate,185,plate,99,9);pad(plate-3,160,plate-3,86,11);
            int kx=b?126:109,ky=b?132:108;
            leg(x,y,kx+3,ky-4,plate-20,131,-90,true);
            torso(x,y,sx,sy,false);
            leg(x,y,kx,ky,plate-19,137,-90,false);
            arm(sx-4,sy,48,119,79,141,false);grip(82,145,0);bolt(79,145);
            if(b)arrow(136,70,184,70,0);
            return;
        }
        if(row){
            pad(163,202,178,168,9);bolt(196,172);
            leg(x,y,119,160,161,190,-69,true);
        }else leg(x+6,y-4,x+53,157,x+55,207,0,true);
        int ex,ey,hx,hy;
        if(chest){
            ex=b?127:80;ey=b?112:131;hx=b?156:113;hy=b?116:118;
            beam(45,34,hx,hy,6);bolt(45,34);
        }else if(row){
            ex=b?54:108;ey=b?138:127;hx=b?100:138;hy=b?144:142;
            stroke(hx,hy,196,172,chrome,2);
        }else{
            ex=125;ey=130;hx=b?148:115;hy=b?151:103;
            beam(173,220,136,142,8);pad(109,131,129,142,11);
            beam(ex,ey,hx,hy,6);
        }
        arm(sx+5,sy-2,ex+6,ey-5,hx+1,hy-3,true);
        torso(x,y,sx,sy,false);
        if(row)leg(x,y,120,165,155,196,-69,false);
        else leg(x,y,x+44,165,x+44,214,0,false);
        arm(sx-4,sy,ex,ey,hx,hy,false);grip(hx+1,hy,chest?90:-60);oval(hx+2,hy,4.4,4,skin);
        if(tri)bolt(ex,ey);
        if(b){
            if(row)arrow(144,110,108,121,.15);
            else if(tri)arrow(145,87,169,143,-.32);
            else arrow(124,92,170,92,0);
        }
    }
    void overhead(String key){
        boolean pull=key.equals("pulldown"),lever=key.equals("lever_pull"),db=key.equals("db_overhead");
        boolean up=pull||lever?!b:b;
        if(!db){
            if(pull){beam(30,217,30,17,6);beam(30,17,125,17,6);bolt(120,17);}
            else{beam(120,220,120,31,9);beam(91,31,149,31,8);}
        }
        seat(120,173,false);if(!pull&&!lever)pad(120,160,120,72,37);
        torso(120,157,120,101,true);
        int hx=up?(pull?51:31):(pull?52:46),hy=up?(pull?47:38):(pull?109:90);
        for(int i:new int[]{1,-1}){
            at(120,0,0);if(i==-1)mirror();
            leg(11,158,24,176,26,214,0,false);
            if(!db&&!pull){beam(31,32,hx,hy,6);bolt(31,32);}
            int ex=up?(pull?36:28):(pull?47:46);
            int ey=up?73:(pull?140:121);
            if(lever&&!up){ex=30;ey=127;}
            arm(19,104,ex,ey,hx,hy,false);
            if(db)db(hx,hy,1.04,0);else if(!pull)grip(hx,hy,0);
            if(!pull)oval(hx,hy,4.7,4.4,skin);
            if(b)arrow(84,up?92:53,84,up?41:105,.06);
            back();
        }
        if(pull||lever)pad(87,151,153,151,10);
        if(pull){
            stroke(120,18,120,hy-2,chrome,2.1);
            beam(80,hy-1,160,hy-1,4);beam(80,hy-1,59,hy+5,5);beam(160,hy-1,181,hy+5,5);
            for(int i:new int[]{-1,1})oval(120+i*hx,hy,5,4.3,skin);
        }
    }
    void dbrow(){
        base(87,122,221);base(172,206,221);beam(105,220,105,159,9);beam(187,220,187,159,9);pad(57,158,205,158,12);
        leg(97,100,112,148,66,143,180,true);
        reach(154,100,166,124,170,149,true,false);palm(172,148,96);
        torso(96,99,153,101,false);leg(96,99,80,156,71,214,0,false);
        arm(151,104,b?121:151,b?89:135,b?122:151,b?116:166,false);
        db(b?122:151,b?120:169,1,0);if(b)arrow(147,170,130,135,0);
    }
    void curl(String key){
        boolean db=key.equals("db_curl"),down=key.equals("pushdown");
        int hx=down?(b?117:137):(b?119:112),hy=down?(b?126:96):(b?67:128);
        if(!db){
            tower(192);int ty=down?31:204;beam(192,ty,164,ty,7);bolt(164,ty);
            stroke(164,ty,hx+5,hy,chrome,2.4);
        }
        leg(107,120,115,163,111,207,0,true);
        arm(111,63,113,94,hx+10,hy-3,true); if(db)disc(hx+10,hy-3,9);
        torso(99,119,100,63,false);leg(99,119,97,166,90,214,0,false);
        arm(96,64,100,97,hx,hy,false);if(db)disc(hx,hy,10);else grip(hx+4,hy,-31);
        if(b){if(down)arrow(154,99,138,139,-.29);else arrow(141,122,142,65,.4);}
    }

    void floor(boolean dead){
        pad(16,177,224,177,7);
        if(dead){
            // Far left arm reaches overhead. Right leg extends while the other knee stays stacked.
            arm(86,154,b?58:83,b?150:123,b?28:83,b?149:92,true);
            leg(148,154,149,109,194,109,-82,true);
            torso(143,158,91,158,false);
            leg(143,158,b?181:138,b?154:114,b?216:181,b?149:114,b?-50:-90,false);
            arm(92,159,93,128,95,98,false);
            if(b){arrow(68,96,23,126,.36);arrow(199,83,222,119,-.24);}
        }else{
            // Left leg behind body, right arm reaches forwards.
            leg(98,104,b?60:108,b?100:161,b?24:66,b?98:165,b?177:162,true);
            reach(151,102,152,134,154,168,true,false);palm(155,169,90);
            torso(98,108,151,108,false);
            leg(99,109,98,165,52,166,168,false);
            reach(152,110,b?184:146,b?105:140,b?214:145,b?104:168,false,b);
            if(!b)palm(148,169,90);
            if(b){arrow(196,156,217,126,.13);arrow(42,143,23,115,-.25);}
        }
    }
    void hold(){
        torso(120,119,120,64,true);
        for(int i:new int[]{1,-1}){
            at(120,0,0);if(i==-1)mirror();
            leg(10,120,16,167,18,214,0,false);
            arm(19,66,28,97,32,129,false);disc(32,132,11);back();
        }
        if(b){
            oval(188,71,21,21,ink);oval(188,71,19,19,gold);oval(188,71,16,16,dark);
            stroke(188,71,188,60,gold,3);stroke(188,71,195,77,gold,3);
            stroke(184,47,192,47,gold,3);oval(188,71,2.4,2.4,gold);
            // Magnified neutral grip.
            stroke(79,142,58,163,chrome,1.8);
            at(46,179,0);
            oval(0,0,29,29,chrome);oval(0,0,27,27,ink);
            pad(-20,1,20,1,7);
            paint("M -11 0 Q -10 -10 -5 -12 L 7 -12 Q 13 -9 12 -1 L 10 8 Q 0 14 -11 8 Z",grad(-9,0,10,0,skin,light));
            for(int i=0;i<3;i++)stroke(-5+i*5,-1,-5+i*5,9,shadow,1.3);
            stroke(-9,-7,4,-3,shadow,6);stroke(-10,-8,4,-4,light,4.7);
            back();
        }
    }
    void squeeze(){
        at(10,2,-4);
        paint("M 16 117 L 80 114 Q 107 108 126 78 L 151 43 Q 167 28 178 47 Q 184 54 178 70 L 173 156 Q 167 193 110 182 L 16 181 Z",grad(113,108,108,186,light,skin,shadow));
        int x=b?145:148,y=104,rx=b?22:47;
        path(new Ellipse2D.Double(x-rx,y-53,2*rx,106),null,ink,23);
        path(new Ellipse2D.Double(x-rx,y-53,2*rx,106),null,0x08767a,20);
        path(new Ellipse2D.Double(x-rx-1,y-55,2*rx,106),null,teal,14);
        path(new Ellipse2D.Double(x-rx-2,y-57,2*rx,106),null,0xb3ffe2,3);
        for(int i=0;i<4;i++){
            int u=x+rx-(i==0||i==3?8:0),v=68+i*24;
            at(u,v,i*5-9);
            paint("M -3 -12 Q 18 -15 17 2 Q 14 14 -8 12 L -19 11 Q -34 4 -23 -9 Z",grad(0,-10,0,13,light,skin,shadow));
            line("M -8 -7 L -9 5 M -4 -6 L -5 3",0xc47555,1.4);
            back();
        }
        at(x-rx,104,b?10:0);
        paint("M -35 15 Q -33 -9 -6 -37 L 9 -52 C 27 -66 38 -43 23 -27 L 6 -4 Q 9 23 -18 33",grad(-24,0,16,0,skin,light,skin));
        fill("M 11 -45 Q 24 -57 27 -45 L 24 -37 L 14 -34 Z",0xffd5a5);back();
        line("M 59 123 Q 68 139 60 167",shadow,2);
        if(b){arrow(64,58,98,58,0);arrow(218,105,194,105,0);}back();
    }
    void bike(){
        base(53,187,220);beam(103,201,87,126,9);beam(112,201,157,126,10);beam(157,126,179,73,9);
        beam(161,82,178,66,9);pad(153,81,179,71,6);pad(65,125,101,125,10);
        oval(148,183,31,31,ink);disc(148,183,27);beam(89,217,105,179,9);
        int px=b?108:127,py=b?210:191,qx=b?108:89,qy=b?172:191;
        leg(90,112,b?134:126,b?121:139,qx-10,qy-10,0,true);
        pad(qx-12,qy,qx+9,qy,4);
        arm(111,63,131,84,157,76,true);torso(87,110,110,63,false);
        disc(108,191,14);beam(108,191,px,py,5);pad(px-13,py,px+9,py,4);
        leg(86,111,b?108:133,b?154:137,px-11,py-10,0,false);
        arm(107,62,129,85,157,79,false);
        if(b)arrow(193,138,178,194,-.4);
    }
    void walk(boolean machine,boolean easy){
        if(machine){
            base(37,194,221);beam(192,214,187,83,8);pad(173,78,201,64,10);pad(156,100,196,100,6);
            oval(186,86,4,4,peach);
            pad(29,217,200,217,13);
        }
        int fy=machine?200:214,hip=fy-89,sy=hip-54;
        int n=easy?17:31;
        int hx=b?76:151;
        int fx=b?111+n:111-n,gx=b?111-n:111+n;
        leg(114,hip,b?102:135,hip+42,gx,b?fy-12:fy,b?28:-12,true);
        arm(115,sy,b?99:128,sy+31,hx,b?sy+54:sy+47,true);
        torso(111,hip,113,sy,false);
        leg(110,hip,b?135:102,hip+44,fx,b?fy:fy-12,b?-12:28,false);
        arm(110,sy,b?123:94,sy+32,b?152:77,b?sy+50:sy+57,false);
        if(machine){line("M 126 108 Q 160 130 186 86",peach,2);oval(126,108,4,4,peach);}
        if(b)arrow(148,150,185,150,0);
    }
    void circles(){
        torso(120,120,120,65,true);
        for(int i:new int[]{1,-1}){
            at(120,0,0);if(i==-1)mirror();
            leg(10,120,16,167,18,214,0,false);
            arm(b?15:19,b?56:67,25,b?87:98,28,b?120:131,false);
            if(b){turn(53,54,1);arrow(40,108,40,81,0);}
            back();
        }
    }
    void ankles(boolean circle){
        seat(78,176,false);
        leg(81,163,116,164,113,circle?213:b?201:212,circle?0:b?30:-23,true);
        torso(78,162,78,107,false);
        int h=circle?190:b?204:212;
        leg(77,162,123,circle?156:163,circle?147:131,h,b?28:-24,false);
        arm(75,107,81,138,104,151,false);
        if(circle)turn(188,180,b?1:-1);
        else if(b){arrow(167,190,167,217,0);arrow(98,205,98,184,0);}
        else arrow(165,214,165,189,0);
    }
    void draw(String key){
        if(!key.equals("squeeze")&&!key.equals("dead_bug")&&!key.equals("bird_dog"))ground(224);
        switch(key){
            case "goblet","squat","hip_hinge","rdl"-> lower(key.equals("goblet")||key.equals("squat"), key.equals("goblet")||key.equals("rdl"));
            case "bar_press","db_press"->bench(key.equals("bar_press"));
            case "wall_press","slides"->wall(key.equals("slides"));
            case "machine_press","row","leg_press","triceps"->seated(key);
            case "pulldown","lever_pull","shoulder_press","db_overhead"->overhead(key);
            case "db_row"->dbrow();
            case "db_curl","cable_curl","pushdown"->curl(key);
            case "dead_bug","bird_dog"->floor(key.equals("dead_bug"));
            case "hold"->hold();
            case "squeeze"->squeeze();
            case "bike"->bike();
            case "circles"->circles();
            case "ankle","ankle_circles"->ankles(key.equals("ankle_circles"));
            case "walk","warm","cool"->walk(key.equals("walk"),key.equals("cool")==b);
            default->throw new IllegalArgumentException(key);
        }
    }
    BufferedImage render(String key,boolean finish,int edge){
        BufferedImage im=new BufferedImage(edge,edge,BufferedImage.TYPE_INT_ARGB);
        g=im.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
        g.scale(edge/240.,edge/240.); b=finish;draw(key);g.dispose();
        if(!stack.isEmpty())throw new AssertionError(key);
        return im;
    }
    public static void main(String[] args)throws Exception{
        Path shared=Path.of("shared/src/main");
        Path root=Files.createDirectories(shared.resolve("res/drawable-nodpi"));
        StringBuilder kotlin=new StringBuilder("package fitness.vibe\n\nimport fitness.vibe.shared.R\n\n// Generated by scripts/TechniquePlates.java\nfun guideFrame(key: String, finish: Boolean): Int = when (key) {\n");
        Path qa=Files.createDirectories(Path.of("build/guides"));
        BufferedImage sheet=null; Graphics2D g=null;
        for(int i=0;i<keys.length;i++){
            String key=keys[i];
            if(i%12==0){
                sheet=new BufferedImage(1260,920,BufferedImage.TYPE_INT_RGB);
                g=sheet.createGraphics();g.setColor(new Color(0x191932));g.fillRect(0,0,1260,920);
                g.setFont(new Font(Font.SANS_SERIF,Font.BOLD,15));
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            }
            int x=(i%3)*420,y=(i%12/3)*230;
            g.setColor(Color.white);g.drawString(key,x+10,y+18);
            kotlin.append("    \""+key+"\" -> if (finish) R.drawable.guide_"+key+"_b else R.drawable.guide_"+key+"_a\n");
            for(int j=0;j<2;j++){
                BufferedImage img=new TechniquePlates().render(key,j==1,600);
                ImageIO.write(img,"png",root.resolve("guide_"+key+(j==1?"_b":"_a")+".png").toFile());
                g.drawImage(img,x+j*205,y+20,205,205,null);
            }
            if(i%12==11||i==keys.length-1){g.dispose();ImageIO.write(sheet,"png",qa.resolve("overview"+(i/12)+".png").toFile());}
        }
        Files.writeString(shared.resolve("kotlin/fitness/vibe/GuideFrames.kt"),kotlin.append("    else -> error(\"Missing technique drawing: $key\")\n}\n"));
    }
}
