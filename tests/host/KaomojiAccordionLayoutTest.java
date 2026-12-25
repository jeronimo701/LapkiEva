package ru.govorun.keyboard.ui;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
public class KaomojiAccordionLayoutTest {
    public static void main(String[] args) throws Exception {
        List<String> rows = Files.readAllLines(Path.of(args[0]), StandardCharsets.UTF_8);
        int[] sizes = new int[14]; Arrays.fill(sizes,16);
        if(rows.size()!=224 || new HashSet<>(rows).size()!=224) throw new AssertionError("catalog");
        int layouts=0, fitted=0; float minScale=1; String worst="";
        for(float w:new float[]{260,320,360,400,560,720}) for(float h:new float[]{90,180,260})
        for(int n=0;n<3;n++) {
            float row=new float[]{43,46,54}[n], font=new float[]{14,17,20}[n], header=30;
            Set<Integer> hidden=new HashSet<>();
            var first=KaomojiAccordionLayout.layout(sizes,hidden,w,h,header,row,0);
            if(first.limit!=14*(header+4*row)-h) throw new AssertionError("height");
            Set<String> seen=new HashSet<>(); Set<Integer> labels=new HashSet<>();
            for(float off=0;off<=first.limit+h;off+=h/2) {
                var result=KaomojiAccordionLayout.layout(sizes,hidden,w,h,header,row,off);
                if(result.offset<0 || result.offset>result.limit) throw new AssertionError("offset");
                for(var c:result.cells) {
                    if(!(c.bottom>0 && c.top<h && c.left>=0 && c.right<=w+.001f)) throw new AssertionError("clip bounds");
                    if(c.item<0) { labels.add(c.group); continue; }
                    seen.add(c.group+":"+c.item);
                    if(Math.abs(c.left-c.item%4*w/4)>.001f || Math.abs(c.right-c.left-w/4)>.001f) throw new AssertionError("4 cols");
                }
            }
            if(seen.size()!=224 || labels.size()!=14) throw new AssertionError("scroll reachability "+seen.size());
            hidden.add(2); hidden.add(8);
            var collapsed=KaomojiAccordionLayout.layout(sizes,hidden,w,99999,header,row,100);
            if(collapsed.cells.stream().anyMatch(c->c.item>=0 && hidden.contains(c.group)) || collapsed.cells.size()!=14+12*16)
                throw new AssertionError("collapsed");
            for(String text:rows) {
                String value=text.split("\\t",2)[1];
                // Desktop Java font metrics proxy, not Android actual typeface.
                Font f=new Font("Dialog",Font.PLAIN,1).deriveFont(font);
                FontRenderContext frc=new FontRenderContext(new AffineTransform(),true,true);
                KaomojiAccordionLayout.Measure measure=s->(float)f.getStringBounds(s,frc).getWidth();
                float room=w/4-4, height=row-4, lineHeight=font*1.25f;
                var fit=KaomojiAccordionLayout.fit(value,room,height,lineHeight,measure);
                if(fit.lines.length<1 || fit.lines.length>2 || fit.scale<=0 || fit.scale>1 ||
                    fit.lines.length*lineHeight*fit.scale>height+.001f) throw new AssertionError("fit vertical");
                for(String line:fit.lines) if(measure.width(line)*fit.scale>room+.001f) throw new AssertionError("fit horizontal");
                if(fit.scale<minScale) { minScale=fit.scale; worst=value; }
                fitted++;
            }
            layouts++;
        }
        System.out.println("PASS layouts="+layouts+" fits="+fitted+" minScale="+minScale+" (desktop proxy only)");
    }
}
