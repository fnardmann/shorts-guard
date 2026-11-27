import com.felix.shortsguard.VisualMatcher;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

public final class VisualTest {
    private static int checks;
    private static final VisualMatcher matcher = new VisualMatcher();
    static void check(String name, boolean pass) { checks++; if (!pass) throw new AssertionError(name); }
    static int[] load(String path) throws Exception { return pixels(ImageIO.read(new File(path))); }
    static int[] pixels(BufferedImage input) {
        BufferedImage output = new BufferedImage(960,540,BufferedImage.TYPE_INT_RGB);
        Graphics2D g = output.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(input,0,0,960,540,null);g.dispose();
        return output.getRGB(0,0,960,540,null,0,960);
    }
    static VisualMatcher.Result detect(int[] p) { return matcher.detect(p,960,540); }
    static void row(int[] target, int[] source) {
        for(int y=450;y<500;y++) for(int x=625;x<835;x++) target[y*960+x]=source[y*960+x];
    }
    public static void main(String[] args) throws Exception {
        int[] shorts=load(args[0]), normal=load(args[1]);
        System.out.println("Real Shorts sample: "+detect(shorts).summary());
        System.out.println("Real normal sample: "+detect(normal).summary());
        check("supplied Shorts",detect(shorts).matched);
        check("supplied normal",!detect(normal).matched);
        if(args.length>2 && !args[2].isEmpty()) {
            VisualMatcher.Result reported=detect(load(args[2]));
            System.out.println("Live reported Short: "+reported.summary());
            check("reported card-free Short is recognized",reported.matched);
            check("reported near-exact icons qualify for first-frame action",reported.strong);
        }
        int[] changed=normal.clone();row(changed,shorts);
        VisualMatcher.Result pasted=detect(changed);
        check("adversarial normal has all four icons",pasted.icons);
        check("icons alone cannot block a normal frame",!pasted.matched && !pasted.strong);
        changed=new int[960*540];java.util.Arrays.fill(changed,0xff261c14);row(changed,shorts);
        VisualMatcher.Result noPanels=detect(changed);
        check("card-free viewer with four icons and background matches",noPanels.icons && noPanels.background && noPanels.matched);
        changed=shorts.clone();
        for(int y=350;y<445;y++) for(int x=790;x<930;x++) changed[y*960+x]=0xff261c14;
        check("removing cards does not suppress a matching Shorts viewer",detect(changed).matched);
        changed=shorts.clone();
        for(int y=354;y<399;y++) for(int x=627;x<933;x++) {
            if ((changed[y*960+x]&0xffffff)==0x3c332c) changed[y*960+x]=0xfff1f1f1;
        }
        check("focused channel card may differ from subscribe card",detect(changed).matched);
        changed=shorts.clone();
        for(int y=365;y<390;y++)for(int x=800;x<916;x++) {
            if(y%9<3)changed[y*960+x]=0xffeeeeee;
        }
        check("channel text can cross the old fixed sample area",detect(changed).matched);
        changed=shorts.clone();
        for(int y=350;y<400;y++)for(int x=627;x<933;x++)changed[y*960+x]=0xff261c14;
        check("two remaining separated cards still match",detect(changed).matched);
        changed=shorts.clone();
        Random random=new Random(9);
        for(int y=30;y<510;y++) for(int x=30;x<270;x++) changed[y*960+x]=random.nextInt();
        check("textured left area rejects",!detect(changed).matched);
        changed=shorts.clone();
        for(int y=30;y<230;y++) for(int x=640;x<930;x++) changed[y*960+x]=random.nextInt();
        check("missing upper-right layout rejects",!detect(changed).matched);
        changed=shorts.clone();
        for(int y=0;y<540;y++) for(int x=296;x<600;x++) changed[y*960+x]=normal[y*960+x];
        check("content replacement still matches",detect(changed).matched);
        changed=shorts.clone();
        for(int i=0;i<changed.length;i++) {
            int p=changed[i],r=(int)(((p>>16)&255)*.8+8),g=(int)(((p>>8)&255)*.8+8),b=(int)((p&255)*.8+8);
            changed[i]=0xff000000|r<<16|g<<8|b;
        }
        check("brightness variation",detect(changed).matched);
        changed=shorts.clone();for(int y=453;y<495;y++)for(int x=631;x<818;x++)changed[y*960+x]^=0xffffff;
        check("focus inversion",detect(changed).matched);
        changed=new int[shorts.length];java.util.Arrays.fill(changed,0xff261c14);
        for(int y=0;y<532;y++)for(int x=0;x<952;x++)changed[(y+8)*960+x+8]=shorts[y*960+x];
        check("small layout translation",detect(changed).matched);
        changed=shorts.clone();for(int y=450;y<500;y++)for(int x=625;x<835;x++)changed[y*960+x]=0xff261c14;
        check("hidden controls reject",!detect(changed).matched);
        changed=shorts.clone();for(int y=458;y<491;y++)for(int x=733;x<764;x++)changed[y*960+x]=0xff261c14;
        check("missing remix rejects",!detect(changed).matched);
        check("blank image rejects",!detect(new int[960*540]).matched);
        for(int i=0;i<changed.length;i++)changed[i]=random.nextInt();
        check("noise rejects",!detect(changed).matched);
        check("unsupported size fails open",!matcher.detect(shorts,1920,1080).matched);
        BufferedImage jpeg=new BufferedImage(960,540,BufferedImage.TYPE_INT_RGB);
        jpeg.setRGB(0,0,960,540,shorts,0,960);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();ImageIO.write(jpeg,"jpg",bytes);
        check("JPEG variation",detect(pixels(ImageIO.read(new ByteArrayInputStream(bytes.toByteArray())))).matched);
        System.out.println(checks+" visual checks passed; real fixtures: "
            +(args.length>2 && !args[2].isEmpty() ? "two Shorts (including live report)" : "one Short")
            +" and one normal video. No real advert or older false-positive fixture available.");
    }
}
