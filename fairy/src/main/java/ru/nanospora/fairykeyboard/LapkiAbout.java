package ru.nanospora.fairykeyboard;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.Collections;

/** Compact, accessible About with the same transparent NanoSpora portrait as SPhoto. */
final class LapkiAbout {
 private LapkiAbout(){}
 private static final String[] LINES={
  "Я не подслушиваю. Но три тапа считаю безошибочно. Почти.",
  "Магия локальная. Феечкины крылышки в облако не летают.",
  "Лапки печатают быстро. Носки под диваном всё ещё не находят.",
  "Ты диктуешь — я печатаю. Ты молчишь — я не додумываю за тебя.",
  "Убрать «э-э-э» из диктовки легко. Из разговоров с понедельником сложнее.",
  "Если потеряла курсор, не гадаю. У хорошей феи есть запасной карман для текста.",
  "Офлайн — это когда даже в лифте у феечки есть работа.",
  "Проверка пройдена: три тапа, одна улыбка. Всё по спецификации.",
  "Сначала скачай модель. Крылья — бесплатные, магия весит побольше.",
  "Сложишь телефон пополам? Ладно. Только мои крылья не прищеми."
 };
 private static final int[] MOOD={1,2,1,2,0,0,1,2,1,0};
 static final class EasterDeck {
  private final ArrayList<Integer> deck=new ArrayList<>();
  private int count=0,last=-1;
  int tap(){
   if(++count<3)return -1;
   count=0;
   if(deck.isEmpty()){
    for(int i=0;i<LINES.length;i++)deck.add(i);
    Collections.shuffle(deck);
    if(deck.get(0)==last)Collections.swap(deck,0,1);
   }
   return last=deck.remove(0);
  }
 }
 static int dp(Context c,int n){return Math.round(c.getResources().getDisplayMetrics().density*n);}
 private static GradientDrawable background(int color,int radius,Context c){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));return d;}
 private static TextView label(Context c,String value,int size,int color){
  TextView v=new TextView(c);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setGravity(Gravity.CENTER);return v;
 }
 static void show(Activity a,int surface,int ink,int muted,int accent,int noteSurface,int radius){
  show(a,null,surface,ink,muted,accent,noteSurface,radius);
 }
 private static void show(Activity a,View pane,int surface,int ink,int muted,int accent,int noteSurface,int radius){
  Dialog d=new Dialog(a);d.requestWindowFeature(Window.FEATURE_NO_TITLE);
  boolean shortScreen=a.getResources().getConfiguration().screenHeightDp<480;
  Rect bounds=a.getWindowManager().getCurrentWindowMetrics().getBounds();
  boolean anchored=pane!=null&&pane.getWidth()>dp(a,160)&&pane.getHeight()>dp(a,140)
    &&(pane.getWidth()<bounds.width()*.8f||pane.getHeight()<bounds.height()*.64f);
  int limit=anchored?pane.getHeight()-dp(a,12):Integer.MAX_VALUE;
  ScrollView scroll=new ScrollView(a){
   @Override protected void onMeasure(int x,int y){
    if(anchored){
     int size=View.MeasureSpec.getMode(y)==View.MeasureSpec.UNSPECIFIED?limit:Math.min(limit,View.MeasureSpec.getSize(y));
     y=View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.AT_MOST);
    }
    super.onMeasure(x,y);
   }
  };scroll.setFillViewport(false);scroll.setClipToPadding(false);
  scroll.setBackground(background(surface,radius,a));
  LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setGravity(Gravity.CENTER_HORIZONTAL);
  box.setPadding(dp(a,16),dp(a,9),dp(a,16),dp(a,20));
  scroll.addView(box,new ScrollView.LayoutParams(-1,-2));
  FrameLayout head=new FrameLayout(a);
  box.addView(head,new LinearLayout.LayoutParams(-1,dp(a,50)));
  TextView title=label(a,"О приложении",20,ink);title.setTypeface(null,Typeface.BOLD);
  FrameLayout.LayoutParams titlePos=new FrameLayout.LayoutParams(-1,-1);
  titlePos.setMarginStart(dp(a,48));titlePos.setMarginEnd(dp(a,48));head.addView(title,titlePos);
  TextView close=label(a,"×",28,accent);close.setContentDescription("Закрыть");close.setOnClickListener(v->d.dismiss());close.setFocusable(true);
  head.addView(close,new FrameLayout.LayoutParams(dp(a,48),dp(a,48),Gravity.END|Gravity.CENTER_VERTICAL));

  Portrait portrait=new Portrait(a);portrait.setContentDescription("Портрет Евы");portrait.setFocusable(true);
  int portraitWidth=shortScreen?110:130;
  box.addView(portrait,new LinearLayout.LayoutParams(dp(a,portraitWidth),dp(a,portraitWidth+14)));
  String version="";
  try{version=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}catch(PackageManager.NameNotFoundException ignored){}
  TextView name=label(a,"Лапки Евы  ·  "+version,20,ink);name.setTypeface(null,Typeface.BOLD);
  LinearLayout.LayoutParams info=new LinearLayout.LayoutParams(-1,-2);info.topMargin=dp(a,9);box.addView(name,info);
  TextView detail=label(a,"Клавиатура Евы с офлайн-диктовкой. Голосовые модели можно выбрать в Мешочке Евы.",14,muted);
  detail.setPadding(0,dp(a,5),0,0);box.addView(detail);
  TextView message=label(a,"",15,ink);
  message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  message.setBackground(background(noteSurface,13,a));
  message.setPadding(dp(a,12),dp(a,9),dp(a,12),dp(a,9));message.setVisibility(View.GONE);
  LinearLayout.LayoutParams note=new LinearLayout.LayoutParams(-1,-2);note.topMargin=dp(a,14);box.addView(message,note);
  EasterDeck deck=new EasterDeck();
  portrait.setOnClickListener(v->{
   int i=deck.tap();
   if(i>=0){message.setText(LINES[i]);message.setVisibility(View.VISIBLE);portrait.play(MOOD[i]);}
  });
  d.setContentView(scroll);
  Window w=d.getWindow();
  if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.32f);}
  d.show();
  if(w!=null){
   int width=Math.min(dp(a,370),(anchored?pane.getWidth():bounds.width())-dp(a,26));
   w.setLayout(width,-2);
   if(anchored){
    int[] origin=new int[2];pane.getLocationInWindow(origin);
    WindowManager.LayoutParams attr=w.getAttributes();
    attr.gravity=Gravity.TOP|Gravity.LEFT;
    attr.x=origin[0]+(pane.getWidth()-width)/2;
    attr.y=origin[1]+dp(a,4);
    w.setAttributes(attr);
   }
  }
 }
 private static final class Portrait extends View {
  private static final int W=192,H=208;
  private static final int[] ROW={6,3,4}, COUNT={6,4,5}, MS={155,205,180};
  private final Bitmap art;
  private final Rect rect=new Rect();
  private final RectF dest=new RectF();
  private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  private int mood=1;
  private long since=0;
  Portrait(Context c){
   super(c);art=BitmapFactory.decodeResource(getResources(),R.drawable.eva_about_portrait);
  }
  void play(int emotion){mood=emotion;since=SystemClock.uptimeMillis();invalidate();}
  @Override protected void onDraw(Canvas canvas){
   super.onDraw(canvas);
   if(art==null||art.getWidth()!=W*8||art.getHeight()!=H*7)return;
   long age=SystemClock.uptimeMillis()-since;
   int row=0,frame=0;
   if(since!=0&&ValueAnimator.areAnimatorsEnabled()&&age<COUNT[mood]*MS[mood]){
    row=ROW[mood];frame=(int)(age/MS[mood]);postInvalidateDelayed(Math.max(1,MS[mood]-age%MS[mood]));
   }else since=0;
   rect.set(frame*W,row*H,(frame+1)*W,(row+1)*H);
   float scale=Math.min((getWidth()-dp(getContext(),4))/(float)W,(getHeight()-dp(getContext(),4))/(float)H);
   if(scale<=0)return;
   float x=(getWidth()-W*scale)/2,y=(getHeight()-H*scale)/2;
   dest.set(x,y,x+W*scale,y+H*scale);canvas.drawBitmap(art,rect,dest,paint);
  }
 }
}

