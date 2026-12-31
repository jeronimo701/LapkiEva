// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui;

/** Pure WCAG contrast and state policy for review actions in all keyboard palettes. */
final class ReviewActionColors {
    static final double MIN = 4.5;
    static final int BLACK = 0xff000000, WHITE = 0xffffffff;
    record Style(int fill, int ink, int disabledFill, int disabledInk, int outline, int ripple) {}
    private static int opaque(int c) { return c | BLACK; }
    private static int channel(int c,int shift){return (c>>shift)&255;}
    private static double linear(int v){
        double s=v/255.0;return s<=0.04045?s/12.92:Math.pow((s+0.055)/1.055,2.4);
    }
    private static double luminance(int c){return .2126*linear(channel(c,16))+.7152*linear(channel(c,8))+.0722*linear(channel(c,0));}
    static double contrast(int a,int b) {
        double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);
    }
    /** Integer rounded alpha composite, equivalent to drawing an opaque background and translucent state layer. */
    static int blend(int fg,int bg,int alpha) {
        int out=BLACK;
        for(int shift : new int[]{16,8,0})out|=((channel(fg,shift)*alpha + channel(bg,shift)*(255-alpha)+127)/255)<<shift;
        return out;
    }
    static int opaqueOver(int fg,int bg){return blend(fg,opaque(bg),channel(fg,24));}
    static int legible(int preferred,int fill) {
        preferred=opaque(preferred);
        if(contrast(preferred,fill)>=MIN) return preferred;
        return contrast(BLACK,fill)>=contrast(WHITE,fill)?BLACK:WHITE;
    }
    static Style choose(int surface,int special,int accent,int text,int onAccent,int muted,boolean apply){
        surface=opaque(surface);
        int fill=opaqueOver(apply?accent:special,surface);
        int ink=legible(apply?onAccent:text,fill);
        int disabledFill=blend(surface,fill,102);
        int disabledInk=legible(muted,disabledFill);
        int outline=contrast(fill,surface)<1.4?legible(muted,surface):0;
        // A visible pressed-state layer. Reduce opacity if necessary to preserve text contrast.
        int rippleRgb=ink;
        int alpha=28;
        while(alpha>=8 && contrast(ink,blend(rippleRgb,fill,alpha))<MIN) alpha--;
        if(alpha<8) {
            rippleRgb=contrast(ink,BLACK)>=contrast(ink,WHITE)?BLACK:WHITE;
            alpha=28;
            // Rounding can result in a channel changing by one; verify every realized integer step.
            while(alpha>0 && contrast(ink,blend(rippleRgb,fill,alpha))<MIN) alpha--;
        }
        // Guard all intermediate animation opacities, not merely the peak.
        for(int a=1;a<=alpha;a++)if(contrast(ink,blend(rippleRgb,fill,a))<MIN){alpha=a-1;break;}
        int ripple=(alpha<<24)|(rippleRgb&0xffffff);
        return new Style(fill,ink,disabledFill,disabledInk,outline,ripple);
    }
    static boolean stack(int availableWidthPx,int leftWidthPx,int rightWidthPx,int minimumButtonWidthPx,int gapPx,int horizontalPaddingPx){
        int each=(availableWidthPx-gapPx)/2;
        return each<minimumButtonWidthPx || Math.max(leftWidthPx,rightWidthPx)+2*horizontalPaddingPx>each;
    }
    private ReviewActionColors(){}
}
