import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import javax.sound.sampled.*;
import java.util.Random;

/** Generate atlas, launcher icon and short original synth effects in a clean checkout. */
public class Assets {
    static File out=new File("assets");
    public static void main(String[] args) throws Exception {
        out.mkdirs();
        String chars="";
        for(int i=32;i<127;i++)chars+=(char)i;
        for(int i=1040;i<=1103;i++)chars+=(char)i;
        chars+="Ёё×←→−↑↓•—«»";
        Font face=new Font("DejaVu Sans",Font.BOLD,38);
        BufferedImage img=new BufferedImage(1024,512,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);g.setFont(face);
        FontMetrics fm=g.getFontMetrics();
        try(PrintWriter f=new PrintWriter(new File(out,"road.fnt"),StandardCharsets.UTF_8)) {
            f.println("info face=\"Road\" size=38 bold=1 italic=0 charset=\"\" unicode=1 stretchH=100 smooth=1 aa=1 padding=0,0,0,0 spacing=1,1");
            f.println("common lineHeight=48 base=38 scaleW=1024 scaleH=512 pages=1 packed=0");
            f.println("page id=0 file=\"road.png\"");
            f.println("chars count="+chars.length());
            for(int i=0;i<chars.length();i++) {
                int x=i%20*51,y=i/20*52;
                char c=chars.charAt(i);
                g.drawString(""+c,x+2,y+39);
                f.printf("char id=%d x=%d y=%d width=51 height=50 xoffset=-2 yoffset=0 xadvance=%d page=0 chnl=15%n",(int)c,x,y,fm.charWidth(c));
            }
        }
        g.dispose();
        ImageIO.write(img,"png",new File(out,"road.png"));
        BufferedImage icon=new BufferedImage(256,256,BufferedImage.TYPE_INT_ARGB);
        g=icon.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x171528));g.fillRect(0,0,256,256);
        g.setColor(new Color(0xffbf42));g.setStroke(new BasicStroke(28));
        g.drawArc(59,83,116,116,170,220);g.drawLine(168,118,210,37);
        g.fillPolygon(new int[]{27,121,40},new int[]{90,117,160},3);
        g.setColor(new Color(0x41f5ea));
        g.fillPolygon(new int[]{52,151,140,41},new int[]{46,46,68,68},4);
        g.dispose();ImageIO.write(icon,"png",new File(out,"icon.png"));
        String[] sounds={"hook","boost","bang","hit","coin","upgrade","jump","end"};
        for(int j=0;j<sounds.length;j++){
            Random noise=new Random(j);
            int samples=j==7?18000:j==1||j==5?10240:5200;
            byte[] wave=new byte[samples*2];
            double phase=0;
            for(int i=0;i<samples;i++){
                double t=i/(double)samples,f=100,hiss=0;
                switch(j) {
                    case 0: f=1150-920*t;hiss=.24;break;
                    case 1: f=92+520*t;hiss=.45;break;
                    case 2: f=50+145*Math.exp(-t*15);hiss=.72;break;
                    case 3: f=67+35*t;hiss=.65;break;
                    case 4: f=t<.34?880:1320;break;
                    case 5: f=t<.22?523:t<.44?660:t<.67?784:1046;break;
                    case 6: f=215+360*t;hiss=.16;break;
                    case 7: f=244-175*t;break;
                }
                phase+=2*Math.PI*f/22050;
                int sample=(int)(20000*Math.min(1,i/40.)*Math.pow(1-t,1.45)*
                    ((1-hiss)*(.7*Math.sin(phase)+.3*Math.sin(phase*2))+hiss*(noise.nextDouble()*2-1)));
                wave[2*i]=(byte)sample;wave[2*i+1]=(byte)(sample>>8);
            }
            AudioFormat fmt=new AudioFormat(22050,16,1,true,false);
            AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(wave),fmt,samples),AudioFileFormat.Type.WAVE,new File(out,sounds[j]+".wav"));
        }
    }
}
